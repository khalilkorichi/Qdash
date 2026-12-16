package com.qdash.presentation.home.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.LocalIsDarkTheme
import com.qdash.ui.theme.SavingsAmber
import com.qdash.ui.theme.TextGray

/**
 * Redesigned Notion-Sleek Bento bottom sheet for "تفاصيل الادخار الشهري" (Monthly Savings Details).
 * Preserves Qdash's monochrome charcoal hero + hairline border cards + semantic accent identity,
 * full RTL Arabic typography, and strict privacy-mode masking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlySavingsDetailsSheet(
    monthlyIncome: Double,
    monthlyExpense: Double,
    incomeChangePercent: Double,
    expenseChangePercent: Double,
    savingsRatio: Float,
    hasDeficitWithoutIncome: Boolean,
    totalAmana: Double,
    accounts: List<Account>,
    monthlySavingsTransfers: List<Transaction>,
    recentTransactions: List<Transaction>,
    showBalances: Boolean,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val navController = LocalNavController.current
    val netSaved = monthlyIncome - monthlyExpense
    val savingsPercent = (savingsRatio * 100).toInt()

    fun formatProtected(amount: Double): String =
        if (showBalances) FormatterUtils.formatCurrency(amount) else "•••• دج"

    val incomeColor = IncomeGreen
    val expenseColor = ExpenseRed
    val (statusLabel, statusIcon, statusColor) = remember(savingsRatio, hasDeficitWithoutIncome, incomeColor, expenseColor) {
        when {
            !hasDeficitWithoutIncome && savingsRatio >= 0.5f -> Triple(
                "أداء ادخاري ممتاز",
                Icons.Default.AutoAwesome,
                incomeColor
            )
            !hasDeficitWithoutIncome && savingsRatio >= 0.2f -> Triple(
                "أداء جيد ومتوازن",
                Icons.Default.CheckCircle,
                SavingsAmber
            )
            monthlyIncome <= 0.0 && monthlyExpense <= 0.0 -> Triple(
                "بانتظار تسجيل معاملات الشهر",
                Icons.Default.Info,
                ColorTokens.TextSecondaryDark
            )
            else -> Triple(
                "مصاريف مرتفعة مقارنة بالدخل",
                Icons.Default.Info,
                expenseColor
            )
        }
    }

    var animateRing by remember { mutableStateOf(false) }
    val ringTarget = if (animateRing && showBalances) {
        if (hasDeficitWithoutIncome) 1f else kotlin.math.abs(savingsRatio).coerceIn(0f, 1f)
    } else 0f
    val ringProgress by animateFloatAsState(
        targetValue = ringTarget,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "savingsSheetRing"
    )
    LaunchedEffect(Unit) { animateRing = true }

    val savingsAccounts = remember(accounts) {
        accounts.filter { it.isActive && !it.isArchived && it.type == AccountType.SAVINGS }
    }
    val savingsAccIds = remember(savingsAccounts) { savingsAccounts.map { it.id }.toSet() }
    val directSavingTxs = remember(monthlySavingsTransfers, recentTransactions, savingsAccIds) {
        monthlySavingsTransfers.ifEmpty {
            recentTransactions.filter { tx ->
                tx.type == TransactionType.TRANSFER && tx.toAccountId in savingsAccIds
            }
        }
    }
    val currentAvailableBalance = remember(accounts, totalAmana) {
        accounts.filter { it.isActive && !it.isArchived }.sumOf { it.balance } - totalAmana
    }

    val cardBg = MaterialTheme.colorScheme.surface
    val hairlineBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.55f)
    val appearance = com.qdash.ui.theme.LocalAppearanceConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "تفاصيل الادخار الشهري",
        subtitle = "ملخص الفائض، التدفق النقدي، وتحويلات حسابات الادخار هذا الشهر"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // ── 1. Signature Qdash Charcoal Hero Card ──────────────────────────
                val heroGradient = remember(appearance, primaryColor, isDark) {
                    Brush.verticalGradient(
                        colors = com.qdash.ui.theme.deriveHeroGradient(appearance, primaryColor, isDark)
                    )
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(heroGradient)
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Animated savings circular gauge
                                Box(
                                    modifier = Modifier.size(64.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { ringProgress },
                                        modifier = Modifier.fillMaxSize(),
                                        color = if (!showBalances) Color.White.copy(alpha = 0.35f)
                                        else if (netSaved < 0 || hasDeficitWithoutIncome) ExpenseRed
                                        else statusColor,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                        strokeWidth = 5.5.dp,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Text(
                                        text = when {
                                            !showBalances -> "••%"
                                            hasDeficitWithoutIncome -> "-100%"
                                            savingsPercent >= 0 -> "+$savingsPercent%"
                                            else -> "$savingsPercent%"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        ),
                                        color = Color.White
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (netSaved >= 0) "الفائض الشهري الصافي" else "العجز الشهري الصافي",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                    Text(
                                        text = formatProtected(netSaved),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 21.sp,
                                            letterSpacing = (-0.3).sp
                                        ),
                                        color = if (!showBalances) Color.White
                                        else if (netSaved >= 0) IncomeGreen else ExpenseRed,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (showBalances) {
                                        val colloquial = remember(netSaved) {
                                            FormatterUtils.formatColloquialAlgerian(kotlin.math.abs(netSaved))
                                        }
                                        if (colloquial != null && netSaved != 0.0) {
                                            Text(
                                                text = "أي ما يعادل: $colloquial",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.58f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Status pill + income allocation bar
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = statusColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White.copy(alpha = 0.94f)
                                    )
                                }
                            }

                            // Expense vs Saved Allocation Bar
                            if (monthlyIncome > 0.0 || monthlyExpense > 0.0) {
                                val expenseFraction = if (monthlyIncome > 0.0) {
                                    (monthlyExpense / monthlyIncome).toFloat().coerceIn(0f, 1f)
                                } else 1f
                                val spentPct = (expenseFraction * 100).toInt()
                                val savedPctDisplay = (100 - spentPct).coerceAtLeast(0)

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (showBalances) "المستهلك من الدخل: $spentPct%" else "المستهلك: ••%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                        Text(
                                            text = if (showBalances) "المتبقي: $savedPctDisplay%" else "المتبقي: ••%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = IncomeGreen
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(CircleShape)
                                            .background(IncomeGreen.copy(alpha = 0.35f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(if (showBalances) expenseFraction else 0f)
                                                .clip(CircleShape)
                                                .background(
                                                    if (expenseFraction >= 0.85f) ExpenseRed else SavingsAmber
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ── 2. Bento 2-Column Income & Expense KPI Tiles ───────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SavingsKpiTile(
                        title = "إجمالي الدخل",
                        amountText = formatProtected(monthlyIncome),
                        changePercent = incomeChangePercent,
                        positiveIsGood = true,
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accent = IncomeGreen,
                        cardBg = cardBg,
                        borderColor = hairlineBorder,
                        showBalances = showBalances,
                        modifier = Modifier.weight(1f)
                    )
                    SavingsKpiTile(
                        title = "إجمالي المصاريف",
                        amountText = formatProtected(monthlyExpense),
                        changePercent = expenseChangePercent,
                        positiveIsGood = false,
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        accent = ExpenseRed,
                        cardBg = cardBg,
                        borderColor = hairlineBorder,
                        showBalances = showBalances,
                        modifier = Modifier.weight(1f)
                    )
                }

                // ── 3. Net Available Balance & Amana Deduction Card ────────────────
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, hairlineBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الرصيد الصافي المتوفر",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (totalAmana > 0.0) {
                                    "بعد خصم الأمانات (${formatProtected(totalAmana)})"
                                } else {
                                    "مجموع الحسابات النشطة غير المؤرشفة"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatProtected(currentAvailableBalance),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // ── 4. Direct Transfers to Savings Accounts Section ────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "تحويلات حسابات الادخار",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (directSavingTxs.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${directSavingTxs.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (directSavingTxs.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = IncomeGreen.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = formatProtected(directSavingTxs.sumOf { it.amount }),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = IncomeGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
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
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, hairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(IncomeGreen.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Savings,
                                            contentDescription = null,
                                            tint = IncomeGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$accFromName ← $accToName",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = FormatterUtils.formatDate(tx.date),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextGray
                                        )
                                    }
                                    Text(
                                        text = "+${formatProtected(tx.amount)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = IncomeGreen
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Savings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "لا توجد تحويلات مباشرة لحسابات الادخار هذا الشهر",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "الفائض الظاهر أعلاه يمثل الفارق الإيجابي بين مداخيلك ومصاريفك الشهرية.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextGray,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                            if (navController != null) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        navController.navigate(Screen.Transfer.route)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SyncAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "تحويل مبلغ إلى حساب ادخار",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Sticky Footer Action ───────────────────────────────────────────────
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("إغلاق", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SavingsKpiTile(
    title: String,
    amountText: String,
    changePercent: Double,
    positiveIsGood: Boolean,
    icon: ImageVector,
    accent: Color,
    cardBg: Color,
    borderColor: Color,
    showBalances: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (showBalances && changePercent != 0.0) {
                    val pctInt = changePercent.toInt()
                    val isGood = if (positiveIsGood) pctInt >= 0 else pctInt <= 0
                    val pillColor = if (isGood) IncomeGreen else ExpenseRed
                    val sign = if (pctInt > 0) "+" else ""
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = pillColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "$sign$pctInt%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = pillColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
