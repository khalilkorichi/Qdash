package com.qdash.presentation.ai.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.DraftField
import com.qdash.ui.designsystem.components.AppCircleIconButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified, Notion-sleek chat bubble & embedded smart card renderer used across
 * both full-screen AiChatScreen and MiniChatOverlay.
 *
 * Guarantees:
 * - Consistent RTL alignment & comfortable responsive width (no cramped 300dp overlaps)
 * - Clean assistant header (avatar + title + time + 1-tap copy)
 * - Strictly single primary smart card rendered underneath without duplication or overlap
 */
@Composable
fun ChatBubbleItem(
    message: AiChatMessage,
    accounts: List<Account> = emptyList(),
    categories: List<Category> = emptyList(),
    onConfirmDraft: () -> Unit,
    onCancelDraft: () -> Unit,
    onUpdateDraftField: ((DraftField, Any) -> Unit)? = null,
    onConfirmTransfer: (() -> Unit)? = null,
    onCancelTransfer: (() -> Unit)? = null,
    onSaveLowBalanceLimit: ((Double) -> Unit)? = null,
    onUpdateLowBalanceLimitField: ((Double) -> Unit)? = null,
    onDuplicateTransaction: ((Transaction) -> Unit)? = null,
    onStartEditingTransaction: ((String, Transaction) -> Unit)? = null,
    isSpeaking: Boolean = false,
    onToggleSpeak: (() -> Unit)? = null,
    isCompact: Boolean = false
) {
    val formattedTime = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(message.timestamp))
    }

    if (message.isUser) {
        // User bubble: Right-aligned in RTL (Alignment.Start)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 4.dp,
                    bottomEnd = 18.dp
                ),
                modifier = Modifier.widthIn(max = if (isCompact) 260.dp else 300.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        return
    }

    // AI Response: Full comfortable width with clean header, rich Markdown, and single smart card slot
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val bubbleBg = MaterialTheme.colorScheme.surface
    val cardWidthFraction = if (isCompact) 1f else 0.96f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.End
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(cardWidthFraction),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── AI Text & Analysis Card ──
            Surface(
                color = bubbleBg,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 6.dp
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Header row: Avatar + Assistant label + Time + Copy
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "قداشّ الذكي",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = "قداشّ الذكي",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "• $formattedTime",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onToggleSpeak != null && message.text.isNotBlank()) {
                                AppCircleIconButton(
                                    icon = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isSpeaking) "إيقاف القراءة" else "استمع للرد",
                                    onClick = onToggleSpeak,
                                    size = 30.dp,
                                    iconSize = 15.dp,
                                    tint = if (isSpeaking) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    containerColor = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    borderColor = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            }
                            AppCircleIconButton(
                                icon = Icons.Rounded.ContentCopy,
                                contentDescription = "نسخ الرد",
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.text))
                                    Toast.makeText(context, "تم نسخ الرد", Toast.LENGTH_SHORT).show()
                                },
                                size = 30.dp,
                                iconSize = 14.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                borderColor = MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    SelectionContainer {
                        MarkdownMessageText(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // ── Strict Single Primary Smart Card Slot (Zero Stacking/Duplication) ──
            when {
                message.transferDraftState != null -> {
                    TransferDraftCard(
                        draft = message.transferDraftState,
                        message = message,
                        accounts = accounts,
                        onUpdateField = { field, value -> onUpdateDraftField?.invoke(field, value) },
                        onConfirm = { onConfirmTransfer?.invoke() },
                        onCancel = { onCancelTransfer?.invoke() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                message.draftTransaction != null -> {
                    TransactionDraftCard(
                        draft = message.draftTransaction,
                        message = message,
                        accounts = accounts,
                        categories = categories,
                        onUpdateDraftField = onUpdateDraftField,
                        onConfirmDraft = onConfirmDraft,
                        onCancelDraft = onCancelDraft,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Only show Quick Impact Preview if it actually has non-empty impact metrics
                    val impact = message.quickImpactPreviewState
                    if (impact != null && !message.isConfirmed && !message.isCancelled &&
                        (impact.budgetLimit != null || impact.goalName != null || impact.debtName != null)
                    ) {
                        QuickImpactPreviewCard(
                            state = impact,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                message.selectedAccountDetailsState != null -> {
                    SelectedAccountDetailsCard(
                        state = message.selectedAccountDetailsState,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                message.recentActivitySummary != null -> {
                    RecentActivitySummaryCard(
                        summary = message.recentActivitySummary,
                        messageId = message.id,
                        onDuplicateClick = onDuplicateTransaction,
                        onEditClick = onStartEditingTransaction,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                message.walletDistributionSuggestion != null -> {
                    WalletDistributionSuggestionCard(
                        suggestion = message.walletDistributionSuggestion,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                message.lowBalanceAlertState != null -> {
                    LowBalanceAlertCard(
                        state = message.lowBalanceAlertState,
                        messageId = message.id,
                        editedLimit = message.editedLowBalanceLimit,
                        onLimitFieldChange = { _, limit -> onUpdateLowBalanceLimitField?.invoke(limit) },
                        onSaveLimitClick = { _, limit -> onSaveLowBalanceLimit?.invoke(limit) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                message.walletSnapshot != null -> {
                    WalletAccountsBalanceCard(
                        snapshot = message.walletSnapshot,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
