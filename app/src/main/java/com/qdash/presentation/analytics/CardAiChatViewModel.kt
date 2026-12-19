package com.qdash.presentation.analytics

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.core.preferences.PreferencesManager
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.CardSystemPromptBuilder
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.CardAiContext
import com.qdash.domain.model.ChatSender
import com.qdash.domain.repository.AiRepository
import com.qdash.domain.repository.AiSynthesizedAudio
import com.qdash.domain.usecase.ai.CardDbSnapshotUseCase
import com.qdash.presentation.ai.AiErrorState
import com.qdash.presentation.ai.toAiErrorState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CardAiChatState(
    val isSheetOpen: Boolean = false,
    val messages: List<AiChatMessage> = emptyList(),
    val inputText: String = "",
    val isLoading: Boolean = false,
    val isContextReady: Boolean = false,
    val tooltipContent: String = "",
    val cardTitle: String = "",
    val selectedModelName: String = AiModelCatalog.resolveModel(AiModelCatalog.DEFAULT_MODEL_ID).name,
    val thinkingStep: Int = 0, // 0: Loading DB, 1: Analyzing, 2: Formulating, 3: Done
    val error: AiErrorState? = null,
    val lastFailedPrompt: String? = null
)

class CardAiChatViewModel(
    private val cardDbSnapshotUseCase: CardDbSnapshotUseCase,
    private val aiRepository: AiRepository,
    private val preferencesManager: PreferencesManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CardAiChatState(
            selectedModelName = AiModelCatalog.resolveModel(preferencesManager?.selectedAiModel).name
        )
    )
    val uiState: StateFlow<CardAiChatState> = _uiState.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private var currentContext: CardAiContext? = null
    private var systemPrompt: String = ""
    private var activeJob: Job? = null
    private var stepJob: Job? = null

    init {
        preferencesManager?.let { prefs ->
            viewModelScope.launch {
                prefs.selectedAiModelFlow.collectLatest { modelId ->
                    _uiState.update { it.copy(selectedModelName = AiModelCatalog.resolveModel(modelId).name) }
                }
            }
        }
    }

    fun openSheet(cardContext: CardAiContext) {
        cancelRunningJobs()
        aiRepository.warmUp(preferencesManager?.selectedAiModel)
        currentContext = cardContext
        systemPrompt = ""
        _inputText.value = ""
        _streamingText.value = ""
        _uiState.update {
            it.copy(
                isSheetOpen = true,
                cardTitle = cardContext.cardTitle,
                tooltipContent = cardContext.tooltipContent,
                messages = emptyList(),
                isLoading = true,
                isContextReady = false,
                thinkingStep = 0,
                error = null,
                lastFailedPrompt = null
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val snapshot = cardDbSnapshotUseCase(
                    periodStart = cardContext.periodStart,
                    periodEnd = cardContext.periodEnd,
                    cardType = cardContext.cardType
                )
                systemPrompt = CardSystemPromptBuilder.build(cardContext, snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                systemPrompt = "أنت مستشار مالي لبطاقة ${cardContext.cardTitle}."
            }
            if (currentContext?.cardId != cardContext.cardId) return@launch
            _uiState.update { it.copy(isContextReady = true, thinkingStep = 1) }
            runAutoAnalysis(cardContext.cardId)
        }
    }

    private suspend fun runAutoAnalysis(cardId: String) {
        stepJob?.cancel()
        stepJob = viewModelScope.launch {
            delay(550)
            _uiState.update { if (it.thinkingStep == 1) it.copy(thinkingStep = 2) else it }
        }
        var lastEmitMs = 0L
        var revealedStream = false
        try {
            val initialPrompt = "حلل هذه البيانات المالية للبطاقة الحالية واقترح 3 توصيات عملية لترشيد الاستهلاك وتحسين الادخار."
            val replyText = aiRepository.sendCardMessageStream(
                systemPrompt = systemPrompt,
                history = emptyList(),
                userMessage = initialPrompt,
                onPartialText = { partial ->
                    if (currentContext?.cardId != cardId) return@sendCardMessageStream
                    if (!revealedStream && partial.isNotBlank()) {
                        revealedStream = true
                        stepJob?.cancel()
                        _uiState.update { if (it.thinkingStep < 3) it.copy(thinkingStep = 3) else it }
                    }
                    val now = System.currentTimeMillis()
                    if (partial.isEmpty() || lastEmitMs == 0L || now - lastEmitMs >= 50L) {
                        lastEmitMs = if (partial.isEmpty()) 0L else now
                        _streamingText.value = partial
                    }
                }
            )
            stepJob?.cancel()
            _streamingText.value = ""
            if (currentContext?.cardId != cardId) return
            val aiMessage = AiChatMessage(
                id = System.nanoTime(),
                sender = ChatSender.AI,
                message = replyText,
                sessionTitle = cardId
            )
            _uiState.update {
                it.copy(
                    messages = listOf(aiMessage),
                    isLoading = false,
                    thinkingStep = 3,
                    error = null,
                    lastFailedPrompt = null
                )
            }
        } catch (e: CancellationException) {
            stepJob?.cancel()
            _streamingText.value = ""
            throw e
        } catch (e: Exception) {
            stepJob?.cancel()
            _streamingText.value = ""
            if (currentContext?.cardId != cardId) return
            _uiState.update {
                it.copy(
                    isLoading = false,
                    thinkingStep = 3,
                    error = e.toAiErrorState(),
                    lastFailedPrompt = null
                )
            }
        }
    }

    fun closeSheet() {
        cancelRunningJobs()
        _uiState.update { it.copy(isSheetOpen = false, isLoading = false) }
    }

    fun stopGenerating() {
        cancelRunningJobs()
        _uiState.update { it.copy(isLoading = false, thinkingStep = 3) }
    }

    fun updateInput(text: String) {
        _inputText.value = text
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    fun retry() {
        val ctx = currentContext ?: return
        val failedPrompt = _uiState.value.lastFailedPrompt
        if (failedPrompt.isNullOrBlank()) {
            openSheet(ctx)
        } else {
            sendMessage(failedPrompt, appendUserMessage = false)
        }
    }

    fun sendMessage(rawText: String = _inputText.value, appendUserMessage: Boolean = true) {
        val text = rawText.trim()
        val cardId = currentContext?.cardId ?: "card_chat"
        if (text.isEmpty() || _uiState.value.isLoading || !_uiState.value.isContextReady) return

        val historyBeforeSend = _uiState.value.messages
        val updatedMessages = if (appendUserMessage) {
            historyBeforeSend + AiChatMessage(
                id = System.nanoTime(),
                sender = ChatSender.USER,
                message = text,
                sessionTitle = cardId
            )
        } else historyBeforeSend

        _inputText.value = ""
        _uiState.update {
            it.copy(
                messages = updatedMessages,
                isLoading = true,
                error = null,
                lastFailedPrompt = null
            )
        }

        activeJob?.cancel()
        _streamingText.value = ""
        activeJob = viewModelScope.launch {
            var lastEmitMs = 0L
            try {
                val replyText = aiRepository.sendCardMessageStream(
                    systemPrompt = systemPrompt,
                    history = if (appendUserMessage) historyBeforeSend else historyBeforeSend.dropLastWhile { it.sender == ChatSender.USER },
                    userMessage = text,
                    onPartialText = { partial ->
                        if (currentContext?.cardId != cardId) return@sendCardMessageStream
                        val now = System.currentTimeMillis()
                        if (partial.isEmpty() || lastEmitMs == 0L || now - lastEmitMs >= 50L) {
                            lastEmitMs = if (partial.isEmpty()) 0L else now
                            _streamingText.value = partial
                        }
                    }
                )
                _streamingText.value = ""
                if (currentContext?.cardId != cardId) return@launch
                val aiMessage = AiChatMessage(
                    id = System.nanoTime(),
                    sender = ChatSender.AI,
                    message = replyText,
                    sessionTitle = cardId
                )
                _uiState.update {
                    it.copy(messages = it.messages + aiMessage, isLoading = false, error = null)
                }
            } catch (e: CancellationException) {
                _streamingText.value = ""
                _uiState.update { it.copy(isLoading = false) }
                throw e
            } catch (e: Exception) {
                _streamingText.value = ""
                if (currentContext?.cardId != cardId) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.toAiErrorState(),
                        lastFailedPrompt = text
                    )
                }
            }
        }
    }

    val voiceName: String get() = preferencesManager?.voiceName ?: "Kore"
    val voiceSpeed: Float get() = preferencesManager?.voiceSpeed ?: 1.0f
    val voicePreferCloudHd: Boolean get() = preferencesManager?.voicePreferCloudHd ?: true
    val voicePreferCloudStt: Boolean get() = preferencesManager?.voicePreferCloudStt ?: false
    val voiceSmartReader: Boolean get() = preferencesManager?.voiceSmartReader ?: true
    val voiceCurrencyMode: com.qdash.domain.ai.AiSpokenCurrencyMode
        get() = com.qdash.domain.ai.AiSpokenCurrencyMode.fromKey(preferencesManager?.voiceCurrencyMode)

    suspend fun transcribeAudio(audioBase64: String): Result<String> =
        aiRepository.transcribeAudio(audioBase64, "audio/mp4")

    suspend fun transcribeAudioStream(
        audioBase64: String,
        onPartialTranscript: (String) -> Unit
    ): Result<String> = aiRepository.transcribeAudioStream(
        audioBase64 = audioBase64,
        mimeType = "audio/mp4",
        onPartialTranscript = onPartialTranscript
    )

    suspend fun synthesizeSpeech(text: String, voice: String = voiceName): Result<AiSynthesizedAudio> =
        aiRepository.synthesizeSpeech(text, voice)

    suspend fun synthesizeSpeechStream(
        text: String,
        voice: String = voiceName,
        onAudioChunk: suspend (bytes: ByteArray, mimeType: String) -> Unit
    ): Result<Unit> = aiRepository.synthesizeSpeechStream(text, voice, onAudioChunk)

    private fun cancelRunningJobs() {
        activeJob?.cancel()
        activeJob = null
        stepJob?.cancel()
        stepJob = null
        _streamingText.value = ""
    }
}
