package com.qdash.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.domain.model.BudgetGoal
import com.qdash.domain.model.BudgetType
import com.qdash.domain.model.BudgetStatus
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.SavingsAmber
import com.qdash.ui.theme.TextGray
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BudgetGoalCard(
    budget: BudgetGoal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val progress = budget.usagePercent.toFloat().coerceIn(0.0f, 1.0f)
    val progressColor = when (budget.status) {
        BudgetStatus.SAFE -> IncomeGreen
        BudgetStatus.WARNING -> SavingsAmber
        BudgetStatus.CRITICAL -> ExpenseRed
        BudgetStatus.EXCEEDED -> ExpenseRed
    }

    val dzdAmountLimit = com.qdash.core.utils.FormatterUtils.formatCurrency(budget.amountLimit)
    val dzdAmountSpent = com.qdash.core.utils.FormatterUtils.formatCurrency(budget.spentAmount)
    val dzdRemaining = com.qdash.core.utils.FormatterUtils.formatCurrency(budget.remainingAmount.coerceAtLeast(0.0))

    val now = System.currentTimeMillis()
    val totalDuration = budget.endDate - now
    val daysLeft = if (totalDuration <= 0) {
        "انتهت المدة"
    } else {
        val days = TimeUnit.MILLISECONDS.toDays(totalDuration)
        if (days == 0L) "ينتهي اليوم" else com.qdash.core.utils.FormatterUtils.convertNumerals("متبقي $days يوم")
    }

    val typeLabel = when (budget.budgetType) {
        BudgetType.CATEGORY -> "ميزانية فئة"
        BudgetType.CUSTOM -> "ميزانية مخصصة"
        BudgetType.GLOBAL -> "ميزانية عامة"
    }

    val customColor = try {
        Color(android.graphics.Color.parseColor(budget.color))
    } catch (e: Exception) {
        MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            customColor.copy(alpha = 0.25f) // Color-coded premium border matching the budget's custom category color!
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(customColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = getIconByName(budget.icon),
                            contentDescription = null,
                            tint = customColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = budget.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$typeLabel • $daysLeft",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray
                        )
                    }
                }

                BudgetStatusChip(status = budget.status)
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "المنفق: $dzdAmountSpent",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "الحد: $dzdAmountLimit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextGray
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val periodSpan = (budget.endDate - budget.startDate).coerceAtLeast(1L)
            val timeElapsedFraction = ((now - budget.startDate).toFloat() / periodSpan.toFloat()).coerceIn(0.02f, 0.98f)
            val isFastPace = budget.usagePercent > timeElapsedFraction + 0.12 && budget.remainingAmount >= 0

            // Premium Custom double box indicator with burn-rate time pace marker
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(progressColor, progressColor.copy(alpha = 0.7f))
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * timeElapsedFraction - 1.5.dp)
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (budget.remainingAmount < 0) "المبلغ المتجاوز: ${com.qdash.core.utils.FormatterUtils.formatCurrency(-budget.remainingAmount)}" else "المتبقي: $dzdRemaining",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (budget.remainingAmount < 0) ExpenseRed else IncomeGreen
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isFastPace) {
                        Text(
                            text = "وتيرة سريعة • انقضى ${(timeElapsedFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SavingsAmber
                        )
                    }
                    Text(
                        text = com.qdash.core.utils.FormatterUtils.convertNumerals("${(budget.usagePercent * 100).toInt()}%"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = progressColor
                    )
                }
            }
        }
    }
}
