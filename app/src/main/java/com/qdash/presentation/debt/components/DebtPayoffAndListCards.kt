package com.qdash.presentation.debt.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.EmptyStateView
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.*
import com.qdash.presentation.components.UnifiedCategoryIcon
import com.qdash.presentation.components.safeParseColor
import com.qdash.presentation.navigation.LocalBottomBarPadding
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.designsystem.tokens.SpacingTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.SavingsAmber
import com.qdash.ui.theme.TransferBlue
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun SmartPayoffPlanCard(
    strategyResults: List<DebtStrategyResult>,
    selectedStrategy: String,
    topTargetDebt: Debt?,
    onStrategyChange: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    val snowballRes = remember(strategyResults) {
        strategyResults.find { it.strategyName.contains("كرة الثلج") }
    }
    val avalancheRes = remember(strategyResults) {
        strategyResults.find { it.strategyName.contains("الانهيار") }
    }
    val activeResult = when (selectedStrategy) {
        "avalanche" -> avalancheRes ?: snowballRes
        else -> snowballRes ?: avalancheRes
    }
    val interestSavedByAvalanche = remember(snowballRes, avalancheRes) {
        if (snowballRes != null && avalancheRes != null) {
            (snowballRes.totalInterestCharged - avalancheRes.totalInterestCharged).coerceAtLeast(0.0)
        } else 0.0
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Xl,
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoGraph,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "خطة السداد الذكية",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "اختر الاستراتيجية لترتيب أولويات السداد تلقائياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3-Option Strategy Selector
            val strategies = listOf(
                Triple("snowball", "كرة الثلج", "الأصغر أولاً"),
                Triple("avalanche", "الانهيار الجليدي", "الأعلى فائدة"),
                Triple("priority", "حسب الأولوية", "الأهم والأقرب")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                strategies.forEach { (id, title, subtitle) ->
                    val isSelected = selectedStrategy == id
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ShapeTokens.Md)
                            .background(
                                if (isSelected) primary.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape = ShapeTokens.Md
                            )
                            .clickable { onStrategyChange(id) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (isSelected) primary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Simulation Metrics Grid
            if (activeResult != null) {
                val monthsInt = ceil(activeResult.durationInMonths).toInt().coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlanMetricTile(
                        label = "مدة التصفية المقدّرة",
                        value = "${FormatterUtils.convertNumerals(monthsInt.toString())} شهر",
                        valueColor = primary,
                        modifier = Modifier.weight(1f)
                    )
                    PlanMetricTile(
                        label = "التخصيص الشهري الموصى به",
                        value = FormatterUtils.formatCurrency(activeResult.monthlyPaymentNeeded),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlanMetricTile(
                        label = "تاريخ التحرر المتوقع",
                        value = FormatterUtils.formatDate(activeResult.estimatedDebtFreeDate),
                        valueColor = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    val interestText = when {
                        selectedStrategy == "avalanche" && interestSavedByAvalanche >= 10.0 ->
                            "توفير ${FormatterUtils.formatCurrency(interestSavedByAvalanche)}"
                        activeResult.totalInterestCharged > 1.0 ->
                            FormatterUtils.formatCurrency(activeResult.totalInterestCharged)
                        else -> "${com.qdash.core.utils.FormatterUtils.formatCurrency(0.0)} (بدون فوائد)"
                    }
                    val interestColor = when {
                        selectedStrategy == "avalanche" && interestSavedByAvalanche >= 10.0 -> IncomeGreen
                        activeResult.totalInterestCharged > 1.0 -> SavingsAmber
                        else -> IncomeGreen
                    }
                    PlanMetricTile(
                        label = if (selectedStrategy == "avalanche" && interestSavedByAvalanche >= 10.0) "الوفر في الفوائد" else "إجمالي تكلفة الفوائد",
                        value = interestText,
                        valueColor = interestColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Target #1 summary pill
                if (topTargetDebt != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeTokens.Md)
                            .background(primary.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrackChanges,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "الهدف الأول الآن: ${topTargetDebt.title}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = FormatterUtils.formatCurrency(topTargetDebt.remainingAmount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ShapeTokens.Md)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DebtListCard(
    debt: Debt,
    isTopPriorityTarget: Boolean = false,
    onSelectDebt: (Debt) -> Unit,
    onPayClick: (Debt) -> Unit
) {
    val paidAmount = (debt.totalAmount - debt.remainingAmount).coerceAtLeast(0.0)
    val progress = if (debt.totalAmount > 0.0) (paidAmount / debt.totalAmount).toFloat().coerceIn(0f, 1f) else 1f
    val isLent = debt.direction == DebtDirection.OWED_TO_ME
    val isClosed = debt.isClosed
    val isPastDue = debt.dueDate != null && debt.dueDate!! < System.currentTimeMillis() && !isClosed
    val isUrgent = !isLent && debt is InstallmentDebt && debt.priority == 1 && !isClosed

    val primary = MaterialTheme.colorScheme.primary
    val customAccent = safeParseColor(
        debt.color,
        if (isLent) IncomeGreen else if (debt is InstallmentDebt) ExpenseRed else SavingsAmber
    )
    val cardBorder = when {
        isTopPriorityTarget -> BorderStroke(1.5.dp, primary)
        isPastDue -> BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Xl,
        onClick = { onSelectDebt(debt) },
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderStroke = cardBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Target #1 Priority Banner
            if (isTopPriorityTarget) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(primary.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الهدف الأول للسداد الآن 🎯",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = primary
                    )
                    Text(
                        text = "أولوية الخطة #١",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primary
                    )
                }
            }

            // Header: Icon + Title + Creditor/Debtor + Status/Type Badge + Chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val iconTint = if (isClosed) IncomeGreen else customAccent
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(iconTint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isClosed) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = IncomeGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            UnifiedCategoryIcon(
                                iconKey = debt.icon.ifBlank { if (isLent) "payments" else "credit_card" },
                                tint = iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = debt.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val partyPrefix = if (isLent) "المدين: " else "الدائن: "
                        Text(
                            text = partyPrefix + debt.creditorName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val (badgeLabel, badgeColor) = when {
                        isClosed -> (if (isLent) "مستردة" else "مكتمل") to IncomeGreen
                        isPastDue -> "متأخر" to ExpenseRed
                        isUrgent -> "أولوية قصوى" to ExpenseRed
                        isLent -> "سلفة للغير" to IncomeGreen
                        debt is InstallmentDebt -> "أقساط" to TransferBlue
                        else -> "دين مرن" to SavingsAmber
                    }
                    Box(
                        modifier = Modifier
                            .clip(ShapeTokens.Full)
                            .background(badgeColor.copy(alpha = 0.12f))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "عرض التفاصيل",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Progress Bar + Paid vs Remaining amounts
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "المتبقي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormatterUtils.formatCurrency(debt.remainingAmount),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = when {
                                isClosed -> IncomeGreen
                                isLent -> IncomeGreen
                                else -> ExpenseRed
                            }
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isLent) "المحصّل من ${FormatterUtils.formatCurrency(debt.totalAmount)}"
                            else "المدفوع من ${FormatterUtils.formatCurrency(debt.totalAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${FormatterUtils.formatCurrency(paidAmount)} (${FormatterUtils.convertNumerals((progress * 100).roundToInt().toString())}%)",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape),
                    color = if (isClosed || isLent) IncomeGreen else primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Footer: Due date / Installment metadata + ONE Clean Primary Action Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val metaText = when {
                        debt.dueDate != null -> {
                            val prefix = if (isLent) "الاسترداد: " else "الاستحقاق: "
                            prefix + FormatterUtils.formatDate(debt.dueDate!!)
                        }
                        debt is InstallmentDebt -> {
                            val rateSuffix = if (debt.interestRate > 0.0) " • فائدة ${debt.interestRate}%" else ""
                            "القسط الشهري: ${FormatterUtils.formatCurrency(debt.minimumPayment)}$rateSuffix"
                        }
                        else -> if (isLent) "سلفة مرنة بدون تاريخ محدد" else "سداد مرن على دفعات"
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPastDue) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isPastDue) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isClosed) {
                    Spacer(modifier = Modifier.width(10.dp))
                    val actionText = if (isLent) "تحصيل دفعة" else "تسديد دفعة"
                    AppButton(
                        onClick = { onPayClick(debt) },
                        variant = ButtonVariant.SOLID,
                        intent = if (isLent) ButtonIntent.SUCCESS else ButtonIntent.PRIMARY,
                        shape = ShapeTokens.Md
                    ) {
                        Text(
                            text = actionText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
