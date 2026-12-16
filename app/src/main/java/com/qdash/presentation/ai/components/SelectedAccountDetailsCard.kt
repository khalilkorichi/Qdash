package com.qdash.presentation.ai.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.SelectedAccountDetailsState
import com.qdash.domain.model.TransactionType
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun SelectedAccountDetailsCard(
    state: SelectedAccountDetailsState,
    modifier: Modifier = Modifier
) {
    val accColorHex = state.account.color.let { if (it.startsWith("#")) it else "#$it" }
    val parsedColor = remember(state.account.color) {
        try { Color(android.graphics.Color.parseColor(accColorHex)) } catch (_: Exception) { ColorTokens.Info }
    }
    val accountCurrency = state.account.currency.ifBlank { "DZD" }
    val formattedBalance = FormatterUtils.formatCurrency(state.account.balance, currencyCode = accountCurrency)

    AiSmartCardShell(
        title = state.account.name,
        subtitle = "الرصيد الحالي: $formattedBalance",
        icon = accountIconVector(state.account.icon, state.account.type),
        accentColor = parsedColor,
        badgeText = state.account.currency.ifBlank { "DZD" },
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.recentTransactions.isNotEmpty()) {
                Text(
                    text = "آخر العمليات على الحساب",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextGray
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.recentTransactions.forEach { tx ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tx.note?.takeIf { it.isNotBlank() } ?: "عملية مالية",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val isOutflow = when (tx.type) {
                                TransactionType.EXPENSE -> true
                                TransactionType.INCOME -> false
                                TransactionType.TRANSFER -> tx.isDebit
                            }
                            Text(
                                text = "${if (isOutflow) "-" else "+"}${FormatterUtils.formatCurrency(tx.amount, currencyCode = accountCurrency)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isOutflow) com.qdash.ui.theme.ExpenseRed else com.qdash.ui.theme.IncomeGreen,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (state.activeGoals.isNotEmpty()) {
                if (state.recentTransactions.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                Text(
                    text = "الأهداف الادخارية المرتبطة",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextGray
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.activeGoals.forEach { goal ->
                        val progress = if (goal.targetAmount > 0.0) {
                            (goal.currentAmount / goal.targetAmount).toFloat().coerceIn(0f, 1f)
                        } else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = goal.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${FormatterUtils.formatCurrency(goal.currentAmount)} / ${FormatterUtils.formatCurrency(goal.targetAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextGray,
                                    maxLines = 1
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                color = parsedColor,
                                trackColor = parsedColor.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }

            if (state.recentTransactions.isEmpty() && state.activeGoals.isEmpty()) {
                Text(
                    text = "لا توجد عمليات حديثة أو أهداف مرتبطة بهذا الحساب.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )
            }
        }
    }
}

private fun accountIconVector(icon: String, type: AccountType): ImageVector = when (type) {
    AccountType.BANK -> Icons.Default.AccountBalance
    AccountType.CCP -> Icons.Default.CreditCard
    AccountType.BARIDIMOB -> Icons.Default.PhoneAndroid
    AccountType.CASH -> Icons.Default.Payments
    AccountType.SAVINGS -> Icons.Default.Savings
    AccountType.WALLET -> Icons.Default.AccountBalanceWallet
    AccountType.OTHER -> Icons.Default.AccountBalanceWallet
}
