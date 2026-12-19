package com.qdash.presentation.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.model.AiVoiceMode
import com.qdash.presentation.ai.components.AiChatDialogs
import com.qdash.presentation.ai.components.AiModelPickerChip
import com.qdash.presentation.ai.components.AiModelPickerSheet
import com.qdash.presentation.ai.components.AppErrorBanner
import com.qdash.presentation.ai.components.ChatHistoryDrawer
import com.qdash.presentation.ai.components.rememberAiMessageSpeaker
import com.qdash.presentation.ai.components.InlineDictationState
import com.qdash.presentation.ai.components.rememberInlineDictationState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
private fun AiChatComposerBar(
    inputTextFlow: StateFlow<String>,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isLoading: Boolean,
    onStop: () -> Unit,
    dictation: InlineDictationState,
    onVoiceAssistantClick: () -> Unit,
    modifier: Modifier = Modifier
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
        onVoiceAssistantClick = onVoiceAssistantClick,
        modifier = modifier
    )
}

@Composable
private fun AiChatDialogsHost(
    showClearChat: Boolean,
    showClearAll: Boolean,
    sessionToDelete: String?,
    sessionToRename: String?,
    onDismissClearChat: () -> Unit,
    onConfirmClearChat: () -> Unit,
    onDismissClearAll: () -> Unit,
    onConfirmClearAll: () -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (String) -> Unit,
    onDismissRename: () -> Unit,
    onConfirmRename: (String, String) -> Unit
) {
    var renameDraft by remember(sessionToRename) { mutableStateOf(sessionToRename.orEmpty()) }
    AiChatDialogs(
        showClearChat = showClearChat,
        showClearAll = showClearAll,
        sessionToDelete = sessionToDelete,
        sessionToRename = sessionToRename,
        renameDraft = renameDraft,
        onRenameDraftChange = { renameDraft = it },
        onDismissClearChat = onDismissClearChat,
        onConfirmClearChat = onConfirmClearChat,
        onDismissClearAll = onDismissClearAll,
        onConfirmClearAll = onConfirmClearAll,
        onDismissDelete = onDismissDelete,
        onConfirmDelete = onConfirmDelete,
        onDismissRename = onDismissRename,
        onConfirmRename = { old -> onConfirmRename(old, renameDraft) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    viewModel: AiChatViewModel,
    onBack: () -> Unit,
    onVoiceInput: () -> Unit,
    onNavigateToTransactions: () -> Unit = {},
    initialMessage: String? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backgroundColor = MaterialTheme.colorScheme.background

    var showModelPicker by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var sessionToDelete by remember { mutableStateOf<String?>(null) }
    var sessionToRename by remember { mutableStateOf<String?>(null) }

    val speaker = rememberAiMessageSpeaker(
        voiceName = uiState.voiceName,
        voiceSpeed = uiState.voiceSpeed,
        preferCloudHd = uiState.voicePreferCloudHd,
        speakingMessageId = uiState.speakingMessageId,
        onSpeakingIdChange = viewModel::setSpeakingMessageId,
        onSynthesize = { spoken, voice -> viewModel.synthesizeVoiceReply(spoken, voice) },
        onSynthesizeStream = viewModel::synthesizeVoiceReplyStream,
        readingMode = if (uiState.voiceSmartReader) AiSpeechReadingMode.FOCUSED else AiSpeechReadingMode.FULL,
        currencyMode = uiState.voiceCurrencyMode
    )
    val dictation = rememberInlineDictationState(
        currentTextProvider = { viewModel.inputText.value },
        preferCloudStt = uiState.voicePreferCloudStt,
        onTranscribeAudio = { b64 -> viewModel.transcribeAudioClip(b64) },
        onTranscribeAudioStream = { b64, onPartial -> viewModel.transcribeAudioClipStream(b64, onPartialTranscript = onPartial) },
        onTextUpdated = viewModel::setInputText,
        onBeforeStart = speaker.stop
    )

    LaunchedEffect(Unit) { viewModel.warmUpAi() }

    LaunchedEffect(initialMessage) {
        if (!initialMessage.isNullOrBlank()) viewModel.preFillMessage(initialMessage)
    }

    LaunchedEffect(uiState.messages.size, uiState.isAiTyping) {
        val targetIndex = uiState.messages.size + if (uiState.isAiTyping) 1 else 0
        if (targetIndex > 0) listState.animateScrollToItem(targetIndex - 1)
    }

    val openVoiceAssistant: () -> Unit = {
        dictation.cancel()
        speaker.stop()
        viewModel.setVoiceMode(AiVoiceMode.CONVERSATION)
        onVoiceInput()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ChatHistoryDrawer(
                    sessions = uiState.sessionSummaries,
                    currentSession = uiState.currentSessionTitle,
                    onNewSession = {
                        speaker.stop()
                        viewModel.createNewSession()
                        scope.launch { drawerState.close() }
                    },
                    onSelectSession = { session ->
                        speaker.stop()
                        viewModel.selectSession(session)
                        scope.launch { drawerState.close() }
                    },
                    onRequestRenameSession = { session ->
                        sessionToRename = session
                    },
                    onRequestDeleteSession = { session -> sessionToDelete = session },
                    onRequestClearAll = { showClearAllDialog = true },
                    onClose = { scope.launch { drawerState.close() } }
                )
            }
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = backgroundColor,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    AiChatTopBar(
                        isTyping = uiState.isAiTyping,
                        isOffline = uiState.error?.type == AiErrorType.NETWORK_ERROR,
                        isSpeaking = uiState.speakingMessageId != null,
                        hasMessages = uiState.messages.isNotEmpty(),
                        subtitle = uiState.currentSessionTitle.takeIf { it != AiChatViewModel.NEW_SESSION_TITLE },
                        onBack = {
                            speaker.stop()
                            dictation.cancel()
                            onBack()
                        },
                        onNewChat = {
                            speaker.stop()
                            viewModel.createNewSession()
                        },
                        onOpenHistory = { scope.launch { drawerState.open() } },
                        onClearChat = { showClearChatDialog = true },
                        onOpenVoiceAssistant = openVoiceAssistant
                    )
                }
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                        .padding(paddingValues)
                ) {
                    Surface(color = backgroundColor, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "نموذج الذكاء الاصطناعي",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                AiModelPickerChip(
                                    selectedModelId = uiState.selectedModelId,
                                    models = uiState.models,
                                    onClick = { showModelPicker = true },
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                        }
                    }

                    AnimatedVisibility(visible = uiState.error != null, enter = fadeIn(), exit = fadeOut()) {
                        uiState.error?.let { errorState ->
                            AppErrorBanner(
                                errorState = errorState,
                                onRetryClick = viewModel::retryLastMessage,
                                onDismissClick = viewModel::dismissError
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (uiState.messages.isEmpty()) {
                            if (uiState.isAiTyping) {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(16.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    StreamingAiBubble(
                                        streamingTextFlow = viewModel.streamingText,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                AiChatEmptyState(
                                    onQuickActionClick = viewModel::preFillMessage,
                                    proactiveInsights = uiState.proactiveInsights,
                                    onStartVoiceAssistant = openVoiceAssistant,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            MessagesLazyColumn(
                                messages = uiState.messages,
                                accounts = uiState.accounts,
                                categories = uiState.categories,
                                isAiTyping = uiState.isAiTyping,
                                listState = listState,
                                streamingTextFlow = viewModel.streamingText,
                                speakingMessageId = uiState.speakingMessageId,
                                onToggleSpeak = { msg -> speaker.toggle(msg.id, msg.text) },
                                onConfirmDraft = viewModel::confirmDraft,
                                onCancelDraft = viewModel::cancelDraft,
                                onUpdateDraftField = viewModel::updateDraftField,
                                onConfirmTransfer = viewModel::confirmTransfer,
                                onCancelTransfer = viewModel::cancelTransfer,
                                onSaveLowBalanceLimit = viewModel::saveLowBalanceLimit,
                                onUpdateLowBalanceLimitField = viewModel::updateLowBalanceLimitField,
                                onDuplicateTransaction = viewModel::duplicateTransaction,
                                onStartEditingTransaction = viewModel::startEditingTransaction
                            )
                        }
                    }

                    AiChatComposerBar(
                        inputTextFlow = viewModel.inputText,
                        onTextChange = viewModel::setInputText,
                        onSend = {
                            dictation.cancel()
                            speaker.stop()
                            viewModel.sendMessage()
                        },
                        isLoading = uiState.isAiTyping,
                        onStop = viewModel::stopGenerating,
                        dictation = dictation,
                        onVoiceAssistantClick = openVoiceAssistant,
                        modifier = Modifier.navigationBarsPadding().imePadding()
                    )
                }
            }
        }

        if (showModelPicker) {
            AiModelPickerSheet(
                selectedModelId = uiState.selectedModelId,
                models = uiState.models,
                onModelSelected = { modelId ->
                    viewModel.selectModel(modelId)
                    showModelPicker = false
                },
                onDismiss = { showModelPicker = false },
                availability = uiState.modelAvailability,
                latencyMs = uiState.modelLatencyMs,
                providerStatuses = uiState.providerStatuses,
                providerKeySources = uiState.providerKeySources,
                isRefreshing = uiState.isRefreshingModels,
                onRefreshCatalog = viewModel::checkModelAvailability,
                onTestModel = viewModel::testSingleModel
            )
        }

        AiChatDialogsHost(
            showClearChat = showClearChatDialog,
            showClearAll = showClearAllDialog,
            sessionToDelete = sessionToDelete,
            sessionToRename = sessionToRename,
            onDismissClearChat = { showClearChatDialog = false },
            onConfirmClearChat = {
                showClearChatDialog = false
                speaker.stop()
                viewModel.clearChat()
            },
            onDismissClearAll = { showClearAllDialog = false },
            onConfirmClearAll = {
                showClearAllDialog = false
                speaker.stop()
                viewModel.clearAllSessions()
            },
            onDismissDelete = { sessionToDelete = null },
            onConfirmDelete = { target ->
                sessionToDelete = null
                if (uiState.currentSessionTitle == target) speaker.stop()
                viewModel.deleteSession(target)
            },
            onDismissRename = { sessionToRename = null },
            onConfirmRename = { old, draft ->
                viewModel.renameSession(old, draft)
                sessionToRename = null
            }
        )
    }
}

internal fun AiChatMessage.hasSmartAiContent(): Boolean =
    !isUser && (
        draftTransaction != null || walletSnapshot != null || recentActivitySummary != null ||
            walletDistributionSuggestion != null || lowBalanceAlertState != null ||
            transferDraftState != null || selectedAccountDetailsState != null ||
            quickImpactPreviewState != null
        )
