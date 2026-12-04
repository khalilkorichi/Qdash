package com.qdash.presentation.home

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.*
import androidx.compose.ui.res.painterResource
import com.qdash.R
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Account
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.TransactionType
import com.qdash.ui.theme.*
import com.qdash.presentation.components.radialmenu.AddActionFabContainer
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.lifecycle.compose.collectAsStateWithLifecycle


// â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
//  IncomeExpenseSplitCards â€” savings bar and split cards
// â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeExpenseSplitCards(
    monthlyIncome: Double,
    monthlyExpense: Double,
    incomeChangePercent: Double = 0.0,
    expenseChangePercent: Double = 0.0,
    totalAmana: Double = 0.0,
    accounts: List<Account> = emptyList(),
    recentTransactions: List<Transaction> = emptyList(),
    monthlySavingsTransfers: List<Transaction> = emptyList(),
    onIncomeShowAllClick: () -> Unit,
    onExpenseShowAllClick: () -> Unit,
    showBalances: Boolean,
    modifier: Modifier = Modifier
) {
    val Primary = MaterialTheme.colorScheme.primary
    var showSavingsDetailDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Savings rate card
        val hasDeficitWithoutIncome = monthlyIncome <= 0.0 && monthlyExpense > 0.0
        val savingsRatio = when {
            monthlyIncome > 0.0 -> ((monthlyIncome - monthlyExpense) / monthlyIncome).toFloat()
            hasDeficitWithoutIncome -> -1f
            else -> 0f
        }
        var animationTriggered by remember { mutableStateOf(false) }
        val animatedProgress by animateFloatAsState(
            targetValue = if (animationTriggered && showBalances) savingsRatio.coerceIn(0f, 1f) else 0f,
            animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            label = "SavingsProgressAnimation"
        )
        LaunchedEffect(savingsRatio, showBalances) {
            animationTriggered = true
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showSavingsDetailDialog = true },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Circle percent progress
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(54.dp)
                ) {
                    val savingsPercent = (savingsRatio * 100).toInt()
                    val indicatorColor = when {
                        !showBalances -> MaterialTheme.colorScheme.outline
                        hasDeficitWithoutIncome || savingsPercent < 0 -> ExpenseRed
                        else -> IncomeGreen
                    }
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = indicatorColor,
                        strokeWidth = 5.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    Text(
                        text = when {
                            !showBalances -> "••%"
                            hasDeficitWithoutIncome -> "-100%"
                            savingsPercent >= 0 -> "+$savingsPercent%"
                            else -> "$savingsPercent%"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "معدل الادخار الشهري",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val (statusText, statusIcon, iconColor) = when {
                            savingsRatio >= 0.5f -> Triple(
                                "أداء ممتاز! تبني مستقبلاً مالياً آمناً",
                                Icons.Default.AutoAwesome,
                                IncomeGreen
                            )
                            savingsRatio >= 0.2f -> Triple(
                                "أداء جيد، حاول زيادة مدخراتك قليلاً",
                                Icons.Default.CheckCircle,
                                SavingsAmber
                            )
                            else -> Triple(
                                "مصاريفك مرتفعة بالنسبة لدخلك هذا الشهر",
                                Icons.Default.Info,
                                ExpenseRed
                            )
                        }

                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(16.dp)
                        )
                        
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray,
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "عرض التفاصيل",
                    tint = TextGray,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Savings details bottom sheet (scrollable, full monthly savings transfers)
        if (showSavingsDetailDialog) {
            fun formatProtected(amount: Double): String =
                if (showBalances) FormatterUtils.formatCurrency(amount) else "•••• دج"

            AppBottomSheet(
                onDismissRequest = { showSavingsDetailDialog = false },
                title = "تفاصيل الادخار الشهري",
                subtitle = "ملخص الدخل والمصاريف وتحويلات حسابات الادخار هذا الشهر"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Summary breakdown card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("إجمالي الدخل الشهري:", style = MaterialTheme.typography.bodyMedium, color = TextGray)
                                Text(
                                    text = formatProtected(monthlyIncome),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = IncomeGreen
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("إجمالي المصاريف الشهرية:", style = MaterialTheme.typography.bodyMedium, color = TextGray)
                                Text(
                                    text = formatProtected(monthlyExpense),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ExpenseRed
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("معدل الادخار الشهري:", style = MaterialTheme.typography.bodyMedium, color = TextGray)
                                val savingsPercent = (savingsRatio * 100).toInt()
                                val rateText = if (savingsPercent >= 0) "+$savingsPercent%" else "$savingsPercent%"
                                Text(
                                    text = rateText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (savingsPercent >= 0) IncomeGreen else ExpenseRed
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("الفائض/العجز الشهري:", style = MaterialTheme.typography.bodyMedium, color = TextGray)
                                val netSaved = monthlyIncome - monthlyExpense
                                Text(
                                    text = formatProtected(netSaved),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (netSaved >= 0) IncomeGreen else ExpenseRed
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("الرصيد الصافي المتوفر:", style = MaterialTheme.typography.bodyMedium, color = TextGray)
                                val currentAvailableBalance = accounts
                                    .filter { it.isActive && !it.isArchived }
                                    .sumOf { it.balance } - totalAmana
                                Text(
                                    text = formatProtected(currentAvailableBalance),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Direct transfers to active savings accounts (full month list)
                    val savingsAccounts = accounts.filter { it.isActive && !it.isArchived && it.type == AccountType.SAVINGS }
                    val savingsAccIds = savingsAccounts.map { it.id }.toSet()
                    val directSavingTxs = monthlySavingsTransfers.ifEmpty {
                        recentTransactions.filter { tx ->
                            tx.type == TransactionType.TRANSFER && tx.toAccountId in savingsAccIds
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "تحويلات حسابات الادخار هذا الشهر",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (directSavingTxs.isNotEmpty()) {
                            Text(
                                text = formatProtected(directSavingTxs.sumOf { it.amount }),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = IncomeGreen
                            )
                        }
                    }

                    if (directSavingTxs.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            directSavingTxs.forEach { tx ->
                                val accFromName = accounts.find { it.id == tx.accountId }?.name ?: "حساب"
                                val accToName = savingsAccounts.find { it.id == tx.toAccountId }?.name ?: "ادخار"
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "تحويل: $accFromName ➔ $accToName",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = FormatterUtils.formatDate(tx.date),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextGray
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatProtected(tx.amount),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "لا توجد تحويلات مباشرة لحسابات الادخار هذا الشهر. الفائض يمثل الفارق الإيجابي بين مداخيلك ومصاريفك.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { showSavingsDetailDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("إغلاق", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Two split cards at the bottom
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Income Card (Right in Arabic RTL)
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IncomeGreen.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = "دخل",
                                tint = IncomeGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "الدخل",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextGray
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            // Income change percent badge
                            val isIncomeZero = kotlin.math.abs(incomeChangePercent) < 0.05
                            val incomeBadgeBg = when {
                                isIncomeZero -> TextGray.copy(alpha = 0.1f)
                                incomeChangePercent > 0 -> IncomeGreen.copy(alpha = 0.1f)
                                else -> ExpenseRed.copy(alpha = 0.1f)
                            }
                            val incomeBadgeContentColor = when {
                                isIncomeZero -> TextGray
                                incomeChangePercent > 0 -> IncomeGreen
                                else -> ExpenseRed
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(incomeBadgeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                if (!isIncomeZero) {
                                    Icon(
                                        imageVector = if (incomeChangePercent > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = incomeBadgeContentColor,
                                        modifier = Modifier.size(8.dp)
                                    )
                                }
                                Text(
                                    text = FormatterUtils.convertNumerals(String.format(java.util.Locale.US, "%.1f%%", kotlin.math.abs(incomeChangePercent))),
                                    fontSize = 8.sp,
                                    color = incomeBadgeContentColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (showBalances) FormatterUtils.formatCurrency(monthlyIncome) else "•••• دج",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onIncomeShowAllClick() }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "إظهار الكل",
                            style = MaterialTheme.typography.labelSmall,
                            color = Primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Expense Card
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ExpenseRed.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingDown,
                                contentDescription = "مصروفات",
                                tint = ExpenseRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "المصاريف",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextGray
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            // Expense change percent badge (decrease is green/good, increase is red/bad)
                            val isExpenseZero = kotlin.math.abs(expenseChangePercent) < 0.05
                            val expenseBadgeBg = when {
                                isExpenseZero -> TextGray.copy(alpha = 0.1f)
                                expenseChangePercent < 0 -> IncomeGreen.copy(alpha = 0.1f) // Decreased = Green (Good)
                                else -> ExpenseRed.copy(alpha = 0.1f) // Increased = Red (Bad)
                            }
                            val expenseBadgeContentColor = when {
                                isExpenseZero -> TextGray
                                expenseChangePercent < 0 -> IncomeGreen
                                else -> ExpenseRed
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(expenseBadgeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                if (!isExpenseZero) {
                                    Icon(
                                        imageVector = if (expenseChangePercent > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = expenseBadgeContentColor,
                                        modifier = Modifier.size(8.dp)
                                    )
                                }
                                Text(
                                    text = FormatterUtils.convertNumerals(String.format(java.util.Locale.US, "%.1f%%", kotlin.math.abs(expenseChangePercent))),
                                    fontSize = 8.sp,
                                    color = expenseBadgeContentColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (showBalances) FormatterUtils.formatCurrency(monthlyExpense) else "•••• دج",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onExpenseShowAllClick() }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "إظهار الكل",
                            style = MaterialTheme.typography.labelSmall,
                            color = Primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}





// â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

