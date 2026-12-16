package com.qdash.presentation.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.presentation.ai.components.ChatBubbleItem
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.components.AppDropdownMenu
import com.qdash.ui.designsystem.components.AppDropdownMenuItem
import com.qdash.ui.designsystem.tokens.ColorTokens

@Composable
internal fun AiChatTopBar(
    isTyping: Boolean,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onOpenHistory: () -> Unit,
    onClearChat: () -> Unit,
    onOpenVoiceAssistant: () -> Unit = {},
    isOffline: Boolean = false,
    isSpeaking: Boolean = false,
    hasMessages: Boolean = false,
    subtitle: String? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val statusColor = when {
        isOffline -> MaterialTheme.colorScheme.error
        isSpeaking -> ColorTokens.Info
        isTyping -> MaterialTheme.colorScheme.primary
        else -> ColorTokens.Success
    }
    val statusLabel = when {
        isTyping -> "يفكر..."
        isSpeaking -> "يتحدث..."
        isOffline -> "غير متصل"
        else -> "جاهز"
    }
    val btnBg = MaterialTheme.colorScheme.surface
    val btnBorder = MaterialTheme.colorScheme.outline

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "رجوع",
                onClick = onBack,
                size = 40.dp,
                iconSize = 20.dp,
                tint = MaterialTheme.colorScheme.onSurface,
                containerColor = btnBg,
                borderColor = btnBorder
            )

            AppCircleIconButton(
                icon = Icons.Rounded.History,
                contentDescription = "سجل المحادثات",
                onClick = onOpenHistory,
                size = 40.dp,
                iconSize = 20.dp,
                tint = MaterialTheme.colorScheme.onSurface,
                containerColor = btnBg,
                borderColor = btnBorder
            )

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = subtitle ?: "مساعد قداشّ",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .background(statusColor, CircleShape)
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOffline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AppCircleIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "محادثة جديدة",
                onClick = onNewChat,
                enabled = hasMessages || subtitle != null,
                size = 40.dp,
                iconSize = 20.dp,
                tint = MaterialTheme.colorScheme.onSurface,
                containerColor = btnBg,
                borderColor = btnBorder
            )

            Box {
                AppCircleIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "خيارات",
                    onClick = { menuExpanded = true },
                    size = 40.dp,
                    iconSize = 20.dp,
                    tint = MaterialTheme.colorScheme.onSurface,
                    containerColor = btnBg,
                    borderColor = btnBorder
                )
                AppDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    AppDropdownMenuItem(
                        text = "المساعد الصوتي المباشر",
                        icon = Icons.Rounded.GraphicEq,
                        onClick = {
                            menuExpanded = false
                            onOpenVoiceAssistant()
                        }
                    )
                    AppDropdownMenuItem(
                        text = "محادثة جديدة",
                        icon = Icons.Rounded.Add,
                        enabled = hasMessages || subtitle != null,
                        onClick = {
                            menuExpanded = false
                            onNewChat()
                        }
                    )
                    AppDropdownMenuItem(
                        text = "مسح المحادثة الحالية",
                        icon = Icons.Rounded.DeleteSweep,
                        isDestructive = true,
                        enabled = hasMessages,
                        onClick = {
                            menuExpanded = false
                            onClearChat()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun MessagesLazyColumn(
    messages: List<AiChatMessage>,
    accounts: List<Account>,
    categories: List<Category>,
    isAiTyping: Boolean,
    listState: LazyListState,
    speakingMessageId: String? = null,
    onToggleSpeak: ((AiChatMessage) -> Unit)? = null,
    onConfirmDraft: (String) -> Unit,
    onCancelDraft: (String) -> Unit,
    onUpdateDraftField: (String, DraftField, Any) -> Unit,
    onConfirmTransfer: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onSaveLowBalanceLimit: (String, Double) -> Unit,
    onUpdateLowBalanceLimitField: (String, Double) -> Unit,
    onDuplicateTransaction: (Transaction) -> Unit,
    onStartEditingTransaction: (String, Transaction) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items = messages, key = { it.id }) { message ->
            ChatBubbleItem(
                message = message,
                accounts = accounts,
                categories = categories,
                onConfirmDraft = { onConfirmDraft(message.id) },
                onCancelDraft = { onCancelDraft(message.id) },
                onUpdateDraftField = { field, value -> onUpdateDraftField(message.id, field, value) },
                onConfirmTransfer = { onConfirmTransfer(message.id) },
                onCancelTransfer = { onCancelTransfer(message.id) },
                onSaveLowBalanceLimit = { limit -> onSaveLowBalanceLimit(message.id, limit) },
                onUpdateLowBalanceLimitField = { limit -> onUpdateLowBalanceLimitField(message.id, limit) },
                onDuplicateTransaction = onDuplicateTransaction,
                onStartEditingTransaction = onStartEditingTransaction,
                isSpeaking = speakingMessageId == message.id,
                onToggleSpeak = if (!message.isUser && onToggleSpeak != null) ({ onToggleSpeak(message) }) else null,
                isCompact = false
            )
        }

        if (isAiTyping) {
            item(key = "typing_indicator") {
                TypingIndicator(
                    visible = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
