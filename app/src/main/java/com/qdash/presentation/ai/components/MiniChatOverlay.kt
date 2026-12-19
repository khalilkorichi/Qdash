package com.qdash.presentation.ai.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.domain.repository.AiSynthesizedAudio
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.AiErrorState
import com.qdash.presentation.ai.AiModelAvailability
import com.qdash.presentation.ai.AiModelInfo
import com.qdash.presentation.ai.BotAvatar
import com.qdash.presentation.ai.ChatInputBar
import com.qdash.presentation.ai.DraftField
import com.qdash.presentation.ai.StreamingAiBubble
import com.qdash.presentation.ai.TypingIndicator
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ShapeTokens
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.flow.StateFlow

private val MiniChatCardShape = RoundedCornerShape(24.dp)

@Composable
private fun MiniChatComposerBar(
    inputTextFlow: StateFlow<String>,
    onInputTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isLoading: Boolean,
    onStop: () -> Unit,
    dictation: InlineDictationState,
    onVoiceAssistantClick: (() -> Unit)?,
    containerColor: Color
) {
    val inputText by inputTextFlow.collectAsStateWithLifecycle()
    ChatInputBar(
        text = inputText,
        onTextChange = onInputTextChange,
        onSend = onSend,
        onMicClick = dictation.toggle,
        isLoading = isLoading,
        onStop = onStop,
        isDictating = dictation.isDictating,
        isTranscribing = dictation.isTranscribing,
        dictationRms = dictation.rmsLevel,
        dictationSpeechDetected = dictation.speechDetected,
        onCancelDictation = dictation.cancel,
        onVoiceAssistantClick = onVoiceAssistantClick,
        placeholder = "اكتب رسالتك هنا...",
        showTopDivider = true,
        containerColor = containerColor
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniChatOverlay(
    messages: List<AiChatMessage>,
    suggestions: List<String>,
    isLoading: Boolean,
    inputTextFlow: StateFlow<String>,
    onInputTextChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onConfirmDraft: (String) -> Unit,
    onCancelDraft: (String) -> Unit,
    onUpdateDraftField: ((String, DraftField, Any) -> Unit)? = null,
    onConfirmTransfer: ((String) -> Unit)? = null,
    onCancelTransfer: ((String) -> Unit)? = null,
    onSaveLowBalanceLimit: ((String, Double) -> Unit)? = null,
    onUpdateLowBalanceLimitField: ((String, Double) -> Unit)? = null,
    onDuplicateTransaction: ((Transaction) -> Unit)? = null,
    onStartEditingTransaction: ((String, Transaction) -> Unit)? = null,
    onFullScreenClick: () -> Unit,
    onCloseClick: () -> Unit,
    selectedModelId: String,
    models: List<AiModelInfo>,
    onModelSelected: (String) -> Unit,
    accounts: List<Account> = emptyList(),
    categories: List<Category> = emptyList(),
    error: AiErrorState? = null,
    onRetryClick: () -> Unit = {},
    onDismissErrorClick: () -> Unit = {},
    availability: Map<String, AiModelAvailability> = emptyMap(),
    latencyMs: Map<String, Long> = emptyMap(),
    providerStatuses: Map<AiProviderType, AiProviderStatus> = emptyMap(),
    providerKeySources: Map<AiProviderType, AiKeySource> = emptyMap(),
    isRefreshingModels: Boolean = false,
    onRefreshModels: (() -> Unit)? = null,
    onTestModel: ((String) -> Unit)? = null,
    onStopGenerating: (() -> Unit)? = null,
    onNewChatClick: (() -> Unit)? = null,
    onVoiceAssistantClick: (() -> Unit)? = null,
    onTranscribeAudio: (suspend (String) -> Result<String>)? = null,
    onTranscribeAudioStream: (suspend (String, (String) -> Unit) -> Result<String>)? = null,
    onSynthesizeSpeech: (suspend (String, String) -> Result<AiSynthesizedAudio>)? = null,
    onSynthesizeSpeechStream: CloudTtsStreamer? = null,
    streamingTextFlow: StateFlow<String>? = null,
    preferCloudStt: Boolean = false,
    voiceName: String = "Kore",
    voiceSpeed: Float = 1.0f,
    preferCloudHdTts: Boolean = true,
    readingMode: AiSpeechReadingMode = AiSpeechReadingMode.FOCUSED,
    currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
    currentSessionTitle: String? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var showModelPicker by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }

    val isDark = LocalIsDarkTheme.current
    val cardSurface = if (isDark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    val cardShape = MiniChatCardShape

    val speaker = rememberAiMessageSpeaker(
        voiceName = voiceName,
        voiceSpeed = voiceSpeed,
        preferCloudHd = preferCloudHdTts,
        speakingMessageId = speakingMessageId,
        onSpeakingIdChange = { speakingMessageId = it },
        onSynthesize = onSynthesizeSpeech,
        onSynthesizeStream = onSynthesizeSpeechStream,
        readingMode = readingMode,
        currencyMode = currencyMode
    )
    val dictation = rememberInlineDictationState(
        currentTextProvider = { inputTextFlow.value },
        preferCloudStt = preferCloudStt,
        onTranscribeAudio = onTranscribeAudio,
        onTranscribeAudioStream = onTranscribeAudioStream,
        onTextUpdated = onInputTextChange,
        onBeforeStart = speaker.stop
    )

    LaunchedEffect(messages.size, isLoading) {
        val targetCount = messages.size + if (isLoading) 1 else 0
        if (targetCount > 0) listState.animateScrollToItem(targetCount - 1)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp, max = 520.dp)
            .shadow(18.dp, shape = cardShape, clip = false),
        shape = cardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = cardSurface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sleek QDash surface header (matches Home & AiChat monochrome identity)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardSurface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BotAvatar(size = 32.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مساعد قداشّ",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )
                    Text(
                        text = when {
                            isLoading -> "جارٍ التفكير..."
                            !currentSessionTitle.isNullOrBlank() -> currentSessionTitle
                            else -> "متصل ومستعد لمساعدتك"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onNewChatClick != null) {
                        AppCircleIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "محادثة جديدة",
                            onClick = {
                                speaker.stop()
                                dictation.cancel()
                                onNewChatClick()
                            },
                            size = 34.dp,
                            iconSize = 18.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            borderColor = MaterialTheme.colorScheme.outline
                        )
                    }
                    if (onVoiceAssistantClick != null) {
                        AppCircleIconButton(
                            icon = Icons.Rounded.GraphicEq,
                            contentDescription = "المساعد الصوتي",
                            onClick = {
                                speaker.stop()
                                dictation.cancel()
                                onVoiceAssistantClick()
                            },
                            size = 34.dp,
                            iconSize = 17.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            borderColor = MaterialTheme.colorScheme.outline
                        )
                    }
                    AppCircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "ملء الشاشة",
                        onClick = {
                            speaker.stop()
                            dictation.cancel()
                            onFullScreenClick()
                        },
                        size = 34.dp,
                        iconSize = 16.dp,
                        tint = MaterialTheme.colorScheme.onSurface,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                    AppCircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        onClick = {
                            speaker.stop()
                            dictation.cancel()
                            onCloseClick()
                        },
                        size = 34.dp,
                        iconSize = 17.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

            if (models.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "النموذج النشط",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AiModelPickerChip(
                        selectedModelId = selectedModelId,
                        models = models,
                        onClick = { showModelPicker = true },
                        compact = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp)
            ) {
                if (messages.isEmpty() && !isLoading) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BotAvatar(size = 48.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "كيف يمكنني مساعدتك الآن؟",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "أضف معاملة بسرعة، اسأل عن رصيدك وميزانيتك، أو تحدّث معي صوتياً.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (onVoiceAssistantClick != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                onClick = {
                                    speaker.stop()
                                    dictation.cancel()
                                    onVoiceAssistantClick()
                                },
                                shape = ShapeTokens.Full,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "تحدّث صوتياً",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = messages, key = { it.id }) { message ->
                            ChatBubbleItem(
                                message = message,
                                accounts = accounts,
                                categories = categories,
                                onConfirmDraft = { onConfirmDraft(message.id) },
                                onCancelDraft = { onCancelDraft(message.id) },
                                onUpdateDraftField = { field, value -> onUpdateDraftField?.invoke(message.id, field, value) },
                                onConfirmTransfer = { onConfirmTransfer?.invoke(message.id) },
                                onCancelTransfer = { onCancelTransfer?.invoke(message.id) },
                                onSaveLowBalanceLimit = { limit -> onSaveLowBalanceLimit?.invoke(message.id, limit) },
                                onUpdateLowBalanceLimitField = { limit -> onUpdateLowBalanceLimitField?.invoke(message.id, limit) },
                                onDuplicateTransaction = onDuplicateTransaction,
                                onStartEditingTransaction = onStartEditingTransaction,
                                isSpeaking = speakingMessageId == message.id,
                                onToggleSpeak = if (!message.isUser) {
                                    { speaker.toggle(message.id, message.text) }
                                } else {
                                    null
                                },
                                isCompact = true
                            )
                        }

                        if (isLoading) {
                            item(key = "mini_loading") {
                                if (streamingTextFlow != null) {
                                    StreamingAiBubble(
                                        streamingTextFlow = streamingTextFlow,
                                        listState = listState,
                                        isCompact = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    TypingIndicator(visible = true, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }

            if (suggestions.isNotEmpty() && !isLoading) {
                val distinctSuggestions = remember(suggestions) { suggestions.distinct() }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    items(distinctSuggestions, key = { it }) { suggestion ->
                        Surface(
                            shape = ShapeTokens.Full,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.clickable { onSuggestionClick(suggestion) }
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (error != null) {
                AppErrorBanner(
                    errorState = error,
                    onRetryClick = onRetryClick,
                    onDismissClick = onDismissErrorClick
                )
            }

            MiniChatComposerBar(
                inputTextFlow = inputTextFlow,
                onInputTextChange = onInputTextChange,
                onSend = {
                    dictation.cancel()
                    speaker.stop()
                    onSendMessage()
                },
                isLoading = isLoading,
                onStop = { onStopGenerating?.invoke() },
                dictation = dictation,
                onVoiceAssistantClick = onVoiceAssistantClick?.let { open ->
                    {
                        dictation.cancel()
                        speaker.stop()
                        open()
                    }
                },
                containerColor = cardSurface
            )
        }
    }

    if (showModelPicker) {
        AiModelPickerSheet(
            selectedModelId = selectedModelId,
            models = models,
            onModelSelected = { modelId ->
                onModelSelected(modelId)
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false },
            availability = availability,
            latencyMs = latencyMs,
            providerStatuses = providerStatuses,
            providerKeySources = providerKeySources,
            isRefreshing = isRefreshingModels,
            onRefreshCatalog = onRefreshModels,
            onTestModel = onTestModel
        )
    }
}
