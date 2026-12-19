package com.qdash.presentation.ai

import androidx.lifecycle.viewModelScope
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.ai.AiVoiceDialectStyle
import com.qdash.domain.ai.AiVoiceRecognitionMode
import com.qdash.domain.model.AiVoiceMode
import com.qdash.domain.model.AiVoiceState
import com.qdash.domain.repository.AiSynthesizedAudio
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

fun AiChatViewModel.startVoiceListening(
    clearExistingText: Boolean = true,
    usingCloudFallback: Boolean = false
) {
    _voiceState.value = AiVoiceState.Listening(
        rmsLevel = 0f,
        usingCloudFallback = usingCloudFallback,
        speechDetected = false
    )
    if (clearExistingText) _voiceText.value = ""
    _uiState.update { it.copy(voiceInfoBanner = null) }
}

fun AiChatViewModel.updateVoiceRms(rmsLevel: Float, speechDetected: Boolean? = null) {
    val current = _voiceState.value
    if (current is AiVoiceState.Listening) {
        _voiceState.value = current.copy(
            rmsLevel = rmsLevel.coerceIn(0f, 1f),
            speechDetected = speechDetected ?: current.speechDetected
        )
    }
}

fun AiChatViewModel.updateVoicePartial(text: String) {
    _voiceText.value = text
    val current = _voiceState.value
    if (text.isNotBlank()) {
        if (current is AiVoiceState.Idle) {
            _voiceState.value = AiVoiceState.Listening(speechDetected = true)
        } else if (current is AiVoiceState.Listening && !current.speechDetected) {
            _voiceState.value = current.copy(speechDetected = true)
        }
    }
}

fun AiChatViewModel.setVoiceTextEditable(text: String) {
    _voiceText.value = text
    val current = _voiceState.value
    if (current is AiVoiceState.Idle || current is AiVoiceState.Transcribed) {
        _voiceState.value = if (text.isBlank()) AiVoiceState.Idle else AiVoiceState.Transcribed(text.trim())
    }
}

fun AiChatViewModel.stopVoiceListening() {
    val text = _voiceText.value.trim()
    _voiceState.value = if (text.isBlank()) AiVoiceState.Idle else AiVoiceState.Transcribed(text)
}

fun AiChatViewModel.setVoiceProcessing() {
    _voiceState.value = AiVoiceState.Processing
}

fun AiChatViewModel.setVoiceThinking(userText: String) {
    _voiceState.value = AiVoiceState.Thinking(userText)
}

fun AiChatViewModel.setVoiceSpeaking(replyText: String, isSynthesizing: Boolean = false) {
    _voiceState.value = AiVoiceState.Speaking(replyText = replyText, isSynthesizing = isSynthesizing)
    _uiState.update { it.copy(lastVoiceReply = replyText) }
}

fun AiChatViewModel.setVoiceIdle() {
    _voiceState.value = AiVoiceState.Idle
}

fun AiChatViewModel.setVoiceError(message: String, canRetry: Boolean = true) {
    _voiceState.value = AiVoiceState.Error(reason = message, canRetry = canRetry)
}

fun AiChatViewModel.setVoiceInfoBanner(message: String?) {
    _uiState.update { it.copy(voiceInfoBanner = message) }
}

fun AiChatViewModel.clearVoiceInput() {
    _voiceText.value = ""
    _voiceState.value = AiVoiceState.Idle
    _uiState.update { it.copy(voiceInfoBanner = null) }
}

fun AiChatViewModel.preFillMessage(text: String) {
    if (text.isNotBlank()) setInputText(text)
}

fun AiChatViewModel.sendVoiceMessage(text: String) {
    val trimmed = text.trim()
    if (trimmed.isBlank()) return
    clearVoiceInput()
    sendMessage(trimmed)
}

fun AiChatViewModel.sendVoiceConversationTurn(
    spokenText: String,
    onPartialReply: ((String) -> Unit)? = null,
    onTurnError: (() -> Unit)? = null,
    onReplyReady: (String) -> Unit
) {
    val trimmed = spokenText.trim()
    if (trimmed.isBlank()) {
        setVoiceIdle()
        return
    }
    _voiceText.value = trimmed
    _voiceState.value = AiVoiceState.Thinking(trimmed)
    _uiState.update { it.copy(voiceInfoBanner = null) }
    sendMessage(
        text = trimmed,
        voiceMode = true,
        onPartialReply = onPartialReply,
        onReplyReady = { reply ->
            _uiState.update { it.copy(lastVoiceReply = reply) }
            onReplyReady(reply)
        },
        onError = { err ->
            onTurnError?.invoke()
            setVoiceError(err.message, canRetry = err.canRetry)
        }
    )
}

fun AiChatViewModel.setVoiceMode(mode: AiVoiceMode) {
    _uiState.update { it.copy(voiceMode = mode, voiceInfoBanner = null) }
}

fun AiChatViewModel.setVoiceAutoContinue(enabled: Boolean) {
    preferencesManager.voiceAutoContinue = enabled
    _uiState.update { it.copy(voiceAutoContinue = enabled) }
}

fun AiChatViewModel.setVoiceName(name: String) {
    preferencesManager.voiceName = name
    _uiState.update { it.copy(voiceName = preferencesManager.voiceName) }
}

fun AiChatViewModel.setVoiceSpeed(speed: Float) {
    preferencesManager.voiceSpeed = speed
    _uiState.update { it.copy(voiceSpeed = preferencesManager.voiceSpeed) }
}

fun AiChatViewModel.setVoicePreferCloudHd(prefer: Boolean) {
    preferencesManager.voicePreferCloudHd = prefer
    _uiState.update { it.copy(voicePreferCloudHd = prefer) }
}

fun AiChatViewModel.setVoicePreferCloudStt(prefer: Boolean) {
    val mode = if (prefer) AiVoiceRecognitionMode.CLOUD_ACCURATE else AiVoiceRecognitionMode.SMART_AUTO
    setVoiceRecognitionMode(mode)
}

fun AiChatViewModel.setVoiceRecognitionMode(mode: AiVoiceRecognitionMode) {
    val preferCloud = mode == AiVoiceRecognitionMode.CLOUD_ACCURATE
    preferencesManager.voiceRecognitionMode = mode.key
    preferencesManager.voicePreferCloudStt = preferCloud
    _uiState.update { it.copy(voiceRecognitionMode = mode, voicePreferCloudStt = preferCloud) }
}

fun AiChatViewModel.setVoiceSmartReader(enabled: Boolean) {
    preferencesManager.voiceSmartReader = enabled
    _uiState.update { it.copy(voiceSmartReader = enabled) }
}

fun AiChatViewModel.setVoiceCurrencyMode(mode: AiSpokenCurrencyMode) {
    preferencesManager.voiceCurrencyMode = mode.key
    _uiState.update { it.copy(voiceCurrencyMode = mode) }
}

fun AiChatViewModel.setVoiceDialectStyle(style: AiVoiceDialectStyle) {
    preferencesManager.voiceDialectStyle = style.key
    _uiState.update { it.copy(voiceDialectStyle = style) }
}

fun AiChatViewModel.toggleVoiceMuted() {
    _uiState.update { it.copy(isVoiceMuted = !it.isVoiceMuted) }
}

fun AiChatViewModel.setSpeakingMessageId(messageId: String?) {
    _uiState.update { it.copy(speakingMessageId = messageId) }
}

fun AiChatViewModel.warmUpVoicePipeline() {
    viewModelScope.launch {
        aiRepository.warmUpVoiceContext()
    }
}

suspend fun AiChatViewModel.transcribeAudioClip(
    audioBase64: String,
    mimeType: String = "audio/mp4"
): Result<String> = transcribeAudioClipStream(audioBase64, mimeType, onPartialTranscript = null)

suspend fun AiChatViewModel.transcribeAudioClipStream(
    audioBase64: String,
    mimeType: String = "audio/mp4",
    onPartialTranscript: ((String) -> Unit)? = null
): Result<String> {
    val hints = _uiState.value.accounts
        .asSequence()
        .filter { !it.isArchived }
        .map { it.name.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .take(6)
        .toList()
    return aiRepository.transcribeAudioStream(
        audioBase64 = audioBase64,
        mimeType = mimeType,
        accountHints = hints,
        onPartialTranscript = onPartialTranscript
    )
}

suspend fun AiChatViewModel.synthesizeVoiceReply(
    text: String,
    voiceName: String = _uiState.value.voiceName
): Result<AiSynthesizedAudio> = aiRepository.synthesizeSpeech(text, voiceName)

suspend fun AiChatViewModel.synthesizeVoiceReplyStream(
    text: String,
    voiceName: String = _uiState.value.voiceName,
    onAudioChunk: suspend (bytes: ByteArray, mimeType: String) -> Unit
): Result<Unit> = aiRepository.synthesizeSpeechStream(text, voiceName, onAudioChunk)

fun AiChatViewModel.renameSession(oldTitle: String, rawNewTitle: String) {
    viewModelScope.launch {
        val existing = runCatching { aiRepository.getAllSessionTitles().first() }
            .getOrDefault(_uiState.value.sessions)
        val normalized = AiSessionTitleFormatter.normalizeRename(
            rawTitle = rawNewTitle,
            currentTitle = oldTitle,
            existingSessions = existing,
            defaultTitle = AiChatViewModel.NEW_SESSION_TITLE
        ) ?: return@launch
        aiRepository.renameSession(oldTitle, normalized)
        if (preferencesManager.lastActiveAiSessionTitle == oldTitle) {
            preferencesManager.lastActiveAiSessionTitle = normalized
        }
        if (_uiState.value.currentSessionTitle == oldTitle) {
            _uiState.update { it.copy(currentSessionTitle = normalized) }
            loadSessionMessages(normalized)
        }
    }
}

fun AiChatViewModel.clearAllSessions() {
    viewModelScope.launch {
        sendMessageJob?.cancel()
        sendMessageJob = null
        aiRepository.deleteAllSessions()
        preferencesManager.lastActiveAiSessionTitle = ""
        createNewSession()
    }
}
