package com.qdash.presentation.ai.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.RecentActivitySummary
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun RecentActivitySummaryCard(
    summary: RecentActivitySummary,
    messageId: String,
    onDuplicateClick: ((Transaction) -> Unit)?,
    onEditClick: ((String, Transaction) -> Unit)?,
    modifier: Modifier = Modifier
) {
    AiSmartCardShell(
        title = "آخر الحركات المالية",
        subtitle = if (summary.transactions.isEmpty()) "لا توجد عمليات مسجلة" else "${summary.transactions.size} عمليات أخيرة",
        icon = Icons.Default.History,
        accentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier
    ) {
        if (summary.transactions.isEmpty()) {
            Text(
                text = "لا توجد حركات مالية مسجلة مؤخراً.",
                style = MaterialTheme.typography.bodySmall,
                color = TextGray
            )
        } else {
            summary.transactions.forEachIndexed { index, tx ->
                val accent = when (tx.type) {
                    TransactionType.EXPENSE -> com.qdash.ui.theme.ExpenseRed
                    TransactionType.INCOME -> com.qdash.ui.theme.IncomeGreen
                    TransactionType.TRANSFER -> com.qdash.ui.theme.TransferBlue
                }
                val prefix = when (tx.type) {
                    TransactionType.EXPENSE -> "-"
                    TransactionType.INCOME -> "+"
                    TransactionType.TRANSFER -> "⇄ "
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tx.note?.takeIf { it.isNotBlank() } ?: "عملية مالية",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$prefix${FormatterUtils.formatCurrency(tx.amount)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppCircleIconButton(
                            icon = Icons.Default.Edit,
                            contentDescription = "تعديل",
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            size = 32.dp,
                            iconSize = 15.dp,
                            onClick = { onEditClick?.invoke(messageId, tx) }
                        )
                        AppCircleIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "تكرار",
                            tint = ColorTokens.Success,
                            containerColor = ColorTokens.Success.copy(alpha = 0.12f),
                            size = 32.dp,
                            iconSize = 15.dp,
                            onClick = { onDuplicateClick?.invoke(tx) }
                        )
                    }
                }
                if (index < summary.transactions.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }
}
