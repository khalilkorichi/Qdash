package com.qdash.presentation.analytics

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.ChatSender
import com.qdash.presentation.ai.BotAvatar
import com.qdash.presentation.ai.ChatInputBar
import com.qdash.presentation.ai.StreamingAiBubble
import com.qdash.presentation.ai.components.AppErrorBanner
import com.qdash.presentation.ai.components.MarkdownMessageText
import com.qdash.presentation.ai.components.rememberAiMessageSpeaker
import com.qdash.presentation.ai.components.rememberInlineDictationState
import com.qdash.presentation.analytics.components.CardAiThinkingPanel
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.LocalIsDarkTheme

@Composable
private fun CardAiChatComposerBar(
    inputTextFlow: kotlinx.coroutines.flow.StateFlow<String>,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isLoading: Boolean,
    onStop: () -> Unit,
    dictation: com.qdash.presentation.ai.components.InlineDictationState,
    containerColor: Color,
    sendEnabled: Boolean
) {
    val inputText by inputTextFlow.collectAsStateWithLifecycle()
    ChatInputBar(
        text = inputText,
        onTextChange = onTextChange,
        onSend = onSend,
        onMicClick = dictation.toggle,
        isLoading = isLoading,
        onStop = onStop,
        isDictating = dictation.isDictating,
        isTranscribing = dictation.isTranscribing,
        dictationRms = dictation.rmsLevel,
        dictationSpeechDetected = dictation.speechDetected,
        onCancelDictation = dictation.cancel,
        placeholder = "اسألني عن هذه البطاقة...",
        showTopDivider = true,
        containerColor = containerColor,
        sendEnabled = sendEnabled
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardAiChatSheet(
    viewModel: CardAiChatViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (!uiState.isSheetOpen) return

    var showHelpDialog by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }

    val cleanCardTitle = remember(uiState.cardTitle) {
        uiState.cardTitle.replace("**", "").replace("*", "").trim()
    }
    val cleanTooltip = remember(uiState.tooltipContent) {
        uiState.tooltipContent.replace("**", "").trim()
    }

    val speaker = rememberAiMessageSpeaker(
        voiceName = viewModel.voiceName,
        voiceSpeed = viewModel.voiceSpeed,
        preferCloudHd = viewModel.voicePreferCloudHd,
        speakingMessageId = speakingMessageId,
        onSpeakingIdChange = { speakingMessageId = it },
        onSynthesize = { spoken, voice -> viewModel.synthesizeSpeech(spoken, voice) },
        onSynthesizeStream = viewModel::synthesizeSpeechStream,
        readingMode = if (viewModel.voiceSmartReader) AiSpeechReadingMode.FOCUSED else AiSpeechReadingMode.FULL,
        currencyMode = viewModel.voiceCurrencyMode
    )
    val dictation = rememberInlineDictationState(
        currentTextProvider = { viewModel.inputText.value },
        preferCloudStt = viewModel.voicePreferCloudStt,
        onTranscribeAudio = { b64 -> viewModel.transcribeAudio(b64) },
        onTranscribeAudioStream = { b64, onPartial -> viewModel.transcribeAudioStream(b64, onPartial) },
        onTextUpdated = viewModel::updateInput,
        onBeforeStart = speaker.stop
    )

    val handleClose: () -> Unit = {
        dictation.cancel()
        speaker.stop()
        viewModel.closeSheet()
        onDismiss()
    }

    if (showHelpDialog) {
        AppDialog(
            onDismissRequest = { showHelpDialog = false },
            title = cleanCardTitle,
            text = cleanTooltip.ifBlank { "مساعد ذكي مخصّص لشرح مؤشرات وأرقام هذه البطاقة." },
            confirmButtonText = "حسناً",
            onConfirm = { showHelpDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    val quickQuestions = remember {
        listOf(
            "كيفاش ننقص المصاريف هاد الشهر؟",
            "واش هي الفئة لي راهي تستهلك بزاف؟",
            "أعطيني خطة توفير عملية",
            "لخّص وضعيتي المالية في 3 نقاط"
        )
    }

    AppBottomSheet(
        onDismissRequest = handleClose,
        sheetState = sheetState,
        contentPadding = PaddingValues(bottom = 8.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .background(sheetBg)
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BotAvatar(size = 36.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مساعد بطاقة: $cleanCardTitle",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )
                    Text(
                        text = "${uiState.selectedModelName} · بالدارجة والعربية",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppCircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = "حول البطاقة",
                        tint = MaterialTheme.colorScheme.onSurface,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        borderColor = MaterialTheme.colorScheme.outline,
                        size = 34.dp,
                        iconSize = 18.dp,
                        onClick = { showHelpDialog = true }
                    )
                    AppCircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        borderColor = MaterialTheme.colorScheme.outline,
                        size = 34.dp,
                        iconSize = 18.dp,
                        onClick = handleClose
                    )
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

            AnimatedVisibility(visible = uiState.error != null, enter = fadeIn(), exit = fadeOut()) {
                uiState.error?.let { err ->
                    AppErrorBanner(
                        errorState = err,
                        onRetryClick = viewModel::retry,
                        onDismissClick = viewModel::dismissError
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp)
            ) {
                if (uiState.thinkingStep < 3) {
                    CardAiThinkingPanel(
                        thinkingStep = uiState.thinkingStep,
                        modelTierLabel = uiState.selectedModelName,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (uiState.messages.isEmpty() && !uiState.isLoading) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BotAvatar(size = 56.dp)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "مرحباً بك!",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "أنا مساعدك الذكي الخاص ببطاقة «$cleanCardTitle».\nاسألني أي سؤال بالدارجة أو العربية حول هذه الأرقام والرسومات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val listState = rememberLazyListState()
                    val totalItems = uiState.messages.size + if (uiState.isLoading) 1 else 0

                    LaunchedEffect(totalItems) {
                        if (totalItems > 0) listState.animateScrollToItem(totalItems - 1)
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.messages,
                            key = { index, msg -> "${msg.id}_$index" }
                        ) { index, message ->
                            val key = "${message.id}_$index"
                            CardChatMessageBubble(
                                message = message,
                                isSpeaking = speakingMessageId == key,
                                onToggleSpeak = if (message.sender != ChatSender.USER) {
                                    { speaker.toggle(key, message.message) }
                                } else {
                                    null
                                }
                            )
                        }

                        if (uiState.isLoading) {
                            item(key = "card_loading") {
                                StreamingAiBubble(
                                    streamingTextFlow = viewModel.streamingText,
                                    listState = listState,
                                    isCompact = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isContextReady && !uiState.isLoading && uiState.thinkingStep >= 3) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(quickQuestions, key = { it }) { promptChip ->
                        Surface(
                            onClick = {
                                dictation.cancel()
                                speaker.stop()
                                viewModel.updateInput(promptChip)
                                viewModel.sendMessage()
                            },
                            shape = ShapeTokens.Full,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = promptChip,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            CardAiChatComposerBar(
                inputTextFlow = viewModel.inputText,
                onTextChange = viewModel::updateInput,
                onSend = {
                    dictation.cancel()
                    speaker.stop()
                    viewModel.sendMessage()
                },
                isLoading = uiState.isLoading,
                onStop = viewModel::stopGenerating,
                dictation = dictation,
                containerColor = sheetBg,
                sendEnabled = uiState.isContextReady
            )
        }
    }
}

@Composable
fun CardChatMessageBubble(
    message: AiChatMessage,
    isSpeaking: Boolean = false,
    onToggleSpeak: (() -> Unit)? = null
) {
    val isUser = message.sender == ChatSender.USER
    val alignment = if (isUser) Alignment.Start else Alignment.End
    val bgColor = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val shape = if (isUser) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp)
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        Surface(
            color = bgColor,
            shape = shape,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = if (isUser) Modifier.widthIn(max = 290.dp) else Modifier.fillMaxWidth(0.96f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isUser) {
                    val clipboard = LocalClipboardManager.current
                    val context = LocalContext.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = "قداشّ الذكي",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onToggleSpeak != null && message.message.isNotBlank()) {
                                AppCircleIconButton(
                                    icon = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isSpeaking) "إيقاف القراءة" else "استمع للرد",
                                    onClick = onToggleSpeak,
                                    size = 28.dp,
                                    iconSize = 14.dp,
                                    tint = if (isSpeaking) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    containerColor = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    borderColor = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            }
                            AppCircleIconButton(
                                icon = Icons.Rounded.ContentCopy,
                                contentDescription = "نسخ الرد",
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.message))
                                    Toast.makeText(context, "تم نسخ الرد", Toast.LENGTH_SHORT).show()
                                },
                                size = 28.dp,
                                iconSize = 13.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                borderColor = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    SelectionContainer {
                        MarkdownMessageText(
                            text = message.message,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = textColor
                        )
                    }
                } else {
                    MarkdownMessageText(
                        text = message.message,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun CardChatLoadingBubble() {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "جارٍ التفكير...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
