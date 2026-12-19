package com.qdash.presentation.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.domain.ai.AiVoiceOption
import com.qdash.domain.ai.AiVoiceRecognitionMode
import com.qdash.domain.model.AiVoiceMode
import com.qdash.domain.model.AiVoiceState
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.components.SegmentedPillToggle
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun AiVoiceInputScreen(
    viewModel: AiChatViewModel,
    onNavigateToChat: (String) -> Unit,
    onClose: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceText by viewModel.voiceText.collectAsStateWithLifecycle()
    val controller = rememberAiVoiceSessionController(viewModel)
    val haptics = LocalHapticFeedback.current
    var showSettings by remember { mutableStateOf(false) }

    val selectedVoice = remember(uiState.voiceName) { AiVoiceOption.fromApiName(uiState.voiceName) }
    val engineBadge = remember(
        selectedVoice,
        uiState.voicePreferCloudHd,
        uiState.voiceRecognitionMode,
        uiState.voiceCurrencyMode,
        controller.isDeviceSttAvailable
    ) {
        val voiceLabel = if (uiState.voicePreferCloudHd) "صوت ${selectedVoice.displayNameAr}" else "صوت الجهاز"
        val sttLabel = if (!controller.isDeviceSttAvailable) {
            "دقة سحابية"
        } else {
            when (uiState.voiceRecognitionMode) {
                AiVoiceRecognitionMode.SMART_AUTO -> "فهم ذكي وسريع"
                AiVoiceRecognitionMode.FAST_DEVICE -> "استماع فوري"
                AiVoiceRecognitionMode.CLOUD_ACCURATE -> "دقة سحابية قصوى"
            }
        }
        "$voiceLabel · $sttLabel · ${uiState.voiceCurrencyMode.labelAr}"
    }
    val onPrimaryActionWithHaptics: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        controller.onPrimaryAction()
    }

    val handleClose: () -> Unit = {
        controller.stopAll()
        viewModel.setVoiceIdle()
        viewModel.setVoiceInfoBanner(null)
        onClose()
    }

    val handleSwitchToChat: () -> Unit = {
        controller.stopAll()
        val carryText = if (uiState.voiceMode == AiVoiceMode.DICTATION) voiceText.trim() else ""
        viewModel.clearVoiceInput()
        onNavigateToChat(carryText)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppCircleIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "إغلاق المساعد الصوتي",
                            onClick = handleClose,
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                            containerColor = MaterialTheme.colorScheme.surface,
                            borderColor = MaterialTheme.colorScheme.outline
                        )
                        if (uiState.messages.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(40.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "المساعد الصوتي",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sessionSubtitle = uiState.currentSessionTitle
                            .takeIf { it != AiChatViewModel.NEW_SESSION_TITLE }
                            ?: "محادثة جديدة"
                        Text(
                            text = sessionSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (uiState.messages.isNotEmpty()) {
                            AppCircleIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "محادثة جديدة",
                                onClick = controller::onNewConversation,
                                size = 40.dp,
                                iconSize = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurface,
                                containerColor = MaterialTheme.colorScheme.surface,
                                borderColor = MaterialTheme.colorScheme.outline
                            )
                        }
                        AppCircleIconButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "إعدادات الصوت",
                            onClick = { showSettings = true },
                            size = 40.dp,
                            iconSize = 19.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                            containerColor = MaterialTheme.colorScheme.surface,
                            borderColor = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                // Mode toggle
                SegmentedPillToggle(
                    option1Label = "محادثة صوتية",
                    option2Label = "إملاء نصي",
                    option1Icon = Icons.Rounded.GraphicEq,
                    option2Icon = Icons.Rounded.MicNone,
                    selectedIndex = if (uiState.voiceMode == AiVoiceMode.CONVERSATION) 0 else 1,
                    onOptionSelected = { idx ->
                        controller.onSwitchMode(if (idx == 0) AiVoiceMode.CONVERSATION else AiVoiceMode.DICTATION)
                    },
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Engine pill
                Surface(
                    onClick = { showSettings = true },
                    shape = ShapeTokens.Full,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = engineBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Reactive minimalist QDash orb
                AnimatedVoiceOrb(
                    state = voiceState,
                    onClick = onPrimaryActionWithHaptics
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = voiceStatusLabel(voiceState, uiState.voiceMode),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (voiceState is AiVoiceState.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onBackground
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = voiceStatusSubtitle(voiceState, uiState.voiceMode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                AnimatedVisibility(
                    visible = !uiState.voiceInfoBanner.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        onClick = { viewModel.setVoiceInfoBanner(null) },
                        shape = ShapeTokens.Full,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.padding(top = 8.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = uiState.voiceInfoBanner.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Conversation transcript / Dictation editor
                VoiceTranscriptPanel(
                    mode = uiState.voiceMode,
                    state = voiceState,
                    messages = uiState.messages,
                    voiceText = voiceText,
                    lastVoiceReply = uiState.lastVoiceReply,
                    streamingTextFlow = viewModel.streamingText,
                    onVoiceTextChange = viewModel::setVoiceTextEditable,
                    onQuickPromptClick = controller::onSendQuickPrompt,
                    onReplayLastReply = controller::onReplayLastReply,
                    modifier = Modifier.weight(1f)
                )

                // Centered bottom controls
                VoiceBottomControls(
                    mode = uiState.voiceMode,
                    state = voiceState,
                    isMuted = uiState.isVoiceMuted,
                    hasDictationText = voiceText.isNotBlank(),
                    onPrimaryClick = onPrimaryActionWithHaptics,
                    onSwitchToChat = handleSwitchToChat,
                    onToggleMute = controller::onToggleMute,
                    onClearDictation = viewModel::clearVoiceInput,
                    onSendDictation = {
                        val text = voiceText.trim()
                        if (text.isNotBlank()) {
                            controller.stopAll()
                            viewModel.sendVoiceMessage(text)
                            onNavigateToChat("")
                        }
                    }
                )
            }
        }

        if (showSettings) {
            VoiceSettingsSheet(
                selectedVoiceName = uiState.voiceName,
                selectedSpeed = uiState.voiceSpeed,
                autoContinue = uiState.voiceAutoContinue,
                preferCloudHd = uiState.voicePreferCloudHd,
                preferCloudStt = uiState.voicePreferCloudStt,
                recognitionMode = uiState.voiceRecognitionMode,
                smartReader = uiState.voiceSmartReader,
                currencyMode = uiState.voiceCurrencyMode,
                dialectStyle = uiState.voiceDialectStyle,
                onSelectVoice = viewModel::setVoiceName,
                onSelectSpeed = viewModel::setVoiceSpeed,
                onSelectCurrencyMode = viewModel::setVoiceCurrencyMode,
                onSelectDialectStyle = viewModel::setVoiceDialectStyle,
                onSelectRecognitionMode = viewModel::setVoiceRecognitionMode,
                onToggleAutoContinue = viewModel::setVoiceAutoContinue,
                onTogglePreferCloudHd = viewModel::setVoicePreferCloudHd,
                onTogglePreferCloudStt = viewModel::setVoicePreferCloudStt,
                onToggleSmartReader = viewModel::setVoiceSmartReader,
                onDismiss = { showSettings = false }
            )
        }
    }
}
