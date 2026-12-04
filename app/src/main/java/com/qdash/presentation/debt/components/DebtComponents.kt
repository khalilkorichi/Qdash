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

enum class DebtListFilter {
    ALL, INSTALLMENT, REGULAR, ACTIVE_ONLY, COMPLETED
}

@Composable
fun DebtsMainContent(
    debts: List<Debt>,
    orderedPlanDebts: List<Debt>,
    insights: List<String>,
    strategyResults: List<DebtStrategyResult>,
    selectedStrategy: String,
    selectedDirection: DebtDirection,
    onDirectionChange: (DebtDirection) -> Unit,
    onStrategyChange: (String) -> Unit,
    onSelectDebt: (Debt) -> Unit,
    onPayClick: (Debt) -> Unit,
    onAddPrimaryClick: (DebtListFilter) -> Unit
) {
    val bottomPadding = LocalBottomBarPadding.current
    var selectedFilter by remember(selectedDirection) { mutableStateOf(DebtListFilter.ALL) }

    val owedByMeAll = remember(debts) { debts.filter { it.direction == DebtDirection.OWED_BY_ME } }
    val owedToMeAll = remember(debts) { debts.filter { it.direction == DebtDirection.OWED_TO_ME } }

    val owedByMeActiveCount = remember(owedByMeAll) { owedByMeAll.count { !it.isClosed } }
    val owedToMeActiveCount = remember(owedToMeAll) { owedToMeAll.count { !it.isClosed } }

    // Top priority debt (#1 target from GetDebtPlanUseCase)
    val topPriorityTargetId = remember(orderedPlanDebts) {
        orderedPlanDebts.firstOrNull { !it.isClosed }?.id
    }

    // Build displayed list sorted by strategy (for OWED_BY_ME) or due date (for OWED_TO_ME)
    val displayedDebts = remember(
        owedByMeAll,
        owedToMeAll,
        orderedPlanDebts,
        selectedDirection,
        selectedFilter
    ) {
        if (selectedDirection == DebtDirection.OWED_BY_ME) {
            val activeOrdered = if (orderedPlanDebts.isNotEmpty()) {
                orderedPlanDebts
            } else {
                owedByMeAll.filter { !it.isClosed }
            }
            val closedOrdered = owedByMeAll.filter { it.isClosed }.sortedByDescending { it.createdAt }

            when (selectedFilter) {
                DebtListFilter.ALL -> activeOrdered + closedOrdered
                DebtListFilter.INSTALLMENT -> activeOrdered.filterIsInstance<InstallmentDebt>()
                DebtListFilter.REGULAR -> activeOrdered.filterIsInstance<RegularDebt>()
                DebtListFilter.COMPLETED -> closedOrdered
                DebtListFilter.ACTIVE_ONLY -> activeOrdered
            }
        } else {
            val activeLent = owedToMeAll
                .filter { !it.isClosed }
                .sortedWith(compareBy<Debt> { it.dueDate ?: Long.MAX_VALUE }.thenByDescending { it.remainingAmount })
            val closedLent = owedToMeAll.filter { it.isClosed }.sortedByDescending { it.createdAt }

            when (selectedFilter) {
                DebtListFilter.ALL -> activeLent + closedLent
                DebtListFilter.ACTIVE_ONLY -> activeLent
                DebtListFilter.COMPLETED -> closedLent
                else -> activeLent + closedLent
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 24.dp)
    ) {
        // 1. TOP DIRECTION SWITCHER (2-Pill Segmented Toggle)
        item {
            SegmentedPillToggle(
                option1Label = "التزامات عليّ (${FormatterUtils.convertNumerals(owedByMeActiveCount.toString())})",
                option2Label = "ديون لي عند الغير (${FormatterUtils.convertNumerals(owedToMeActiveCount.toString())})",
                selectedIndex = if (selectedDirection == DebtDirection.OWED_BY_ME) 0 else 1,
                onOptionSelected = { idx ->
                    onDirectionChange(if (idx == 0) DebtDirection.OWED_BY_ME else DebtDirection.OWED_TO_ME)
                }
            )
        }

        // 2. UNIFIED HERO SUMMARY CARD ADAPTING TO SELECTED DIRECTION
        item {
            DebtsHeroSummaryCard(
                directionDebts = if (selectedDirection == DebtDirection.OWED_BY_ME) owedByMeAll else owedToMeAll,
                allDebts = debts,
                selectedDirection = selectedDirection
            )
        }

        // 3. DEDICATED SMART PAYOFF PLAN CARD (Shown for OWED_BY_ME when active debts exist)
        if (selectedDirection == DebtDirection.OWED_BY_ME && owedByMeActiveCount > 0) {
            item {
                SmartPayoffPlanCard(
                    strategyResults = strategyResults,
                    selectedStrategy = selectedStrategy,
                    topTargetDebt = orderedPlanDebts.firstOrNull { !it.isClosed },
                    onStrategyChange = onStrategyChange
                )
            }
        }

        // 4. SUBTLE ACTIONABLE INSIGHT BANNER (if overdue or urgent)
        if (insights.isNotEmpty() && (owedByMeActiveCount > 0 || owedToMeActiveCount > 0)) {
            val primaryInsight = insights.firstOrNull()
            if (!primaryInsight.isNullOrBlank()) {
                item {
                    val accent = if (selectedDirection == DebtDirection.OWED_TO_ME) IncomeGreen else TransferBlue
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = CardVariant.SOLID,
                        shape = ShapeTokens.Md,
                        backgroundColor = accent.copy(alpha = 0.08f),
                        borderStroke = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.TipsAndUpdates,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = FormatterUtils.convertNumerals(primaryInsight),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5. SECTION HEADER + PRIMARY ADD CTA + COMPACT SINGLE-ROW FILTER CHIPS
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedDirection == DebtDirection.OWED_BY_ME) "قائمة الالتزامات" else "قائمة السلفيات المستحقة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    AppButton(
                        onClick = { onAddPrimaryClick(selectedFilter) },
                        variant = ButtonVariant.SOLID,
                        intent = ButtonIntent.PRIMARY,
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    ) {
                        Text(
                            text = if (selectedDirection == DebtDirection.OWED_BY_ME) "إضافة التزام" else "إضافة سلفة",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                val filterOptions = remember(selectedDirection, owedByMeAll, owedToMeAll) {
                    if (selectedDirection == DebtDirection.OWED_BY_ME) {
                        val activeList = owedByMeAll.filter { !it.isClosed }
                        val instCount = activeList.count { it is InstallmentDebt }
                        val regCount = activeList.count { it is RegularDebt }
                        val closedCount = owedByMeAll.count { it.isClosed }
                        listOf(
                            DebtListFilter.ALL to "الكل (${owedByMeAll.size})",
                            DebtListFilter.INSTALLMENT to "أقساط مجدولة ($instCount)",
                            DebtListFilter.REGULAR to "ديون مرنة ($regCount)",
                            DebtListFilter.COMPLETED to "مكتملة ($closedCount)"
                        )
                    } else {
                        val activeCount = owedToMeAll.count { !it.isClosed }
                        val closedCount = owedToMeAll.count { it.isClosed }
                        listOf(
                            DebtListFilter.ALL to "الكل (${owedToMeAll.size})",
                            DebtListFilter.ACTIVE_ONLY to "نشطة ($activeCount)",
                            DebtListFilter.COMPLETED to "مكتملة ($closedCount)"
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterOptions, key = { it.first.name }) { (filter, label) ->
                        val isSelected = selectedFilter == filter
                        Surface(
                            onClick = { selectedFilter = filter },
                            shape = ShapeTokens.Full,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = FormatterUtils.convertNumerals(label),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // 6. DEBT LIST CARDS OR CLEAN EMPTY STATE
        if (displayedDebts.isEmpty()) {
            item {
                val (emptyTitle, emptyDesc) = when {
                    selectedFilter == DebtListFilter.COMPLETED ->
                        "لا توجد سجلات مكتملة بعد" to "ستظهر هنا الديون والسلفيات التي تم سدادها أو تحصيلها بالكامل."
                    selectedDirection == DebtDirection.OWED_TO_ME ->
                        "لا توجد سلفيات عند الغير" to "يمكنك تسجيل أي مبلغ أقرضته للغير وخصمه من محفظتك لمتابعة تحصيله بدقة."
                    selectedFilter == DebtListFilter.INSTALLMENT ->
                        "لا توجد أقساط مجدولة" to "أضف قرضاً أو تقسيطاً شهرياً ليدخل تلقائياً في خطة السداد الذكية."
                    selectedFilter == DebtListFilter.REGULAR ->
                        "لا توجد ديون مرنة" to "لا توجد ديون شخصية أو التزامات مرنة نشطة حالياً."
                    else ->
                        "سجلك خالٍ من الالتزامات" to "لا توجد التزامات مالية قائمة حالياً. اضغط على «إضافة التزام» لتسجيل قرض أو دين جديد."
                }
                EmptyStateView(
                    title = emptyTitle,
                    description = emptyDesc
                )
            }
        } else {
            items(displayedDebts, key = { it.id }) { debt ->
                val isTargetOne = selectedDirection == DebtDirection.OWED_BY_ME &&
                        !debt.isClosed &&
                        debt.id == topPriorityTargetId &&
                        owedByMeActiveCount > 0
                DebtListCard(
                    debt = debt,
                    isTopPriorityTarget = isTargetOne,
                    onSelectDebt = onSelectDebt,
                    onPayClick = onPayClick
                )
            }
        }
    }
}

@Composable
fun DebtsHeroSummaryCard(
    directionDebts: List<Debt>,
    allDebts: List<Debt>,
    selectedDirection: DebtDirection
) {
    val isLent = selectedDirection == DebtDirection.OWED_TO_ME
    val activeDebts = remember(directionDebts) { directionDebts.filter { !it.isClosed } }
    val totalRemaining = remember(activeDebts) { activeDebts.sumOf { it.remainingAmount } }
    val totalOriginal = remember(directionDebts) { directionDebts.sumOf { it.totalAmount } }
    val totalSettled = remember(directionDebts) {
        directionDebts.sumOf { (it.totalAmount - it.remainingAmount).coerceAtLeast(0.0) }
    }
    val progress = remember(totalOriginal, totalSettled, directionDebts) {
        if (directionDebts.isEmpty() || totalOriginal <= 0.0) 0f
        else (totalSettled / totalOriginal).toFloat().coerceIn(0f, 1f)
    }
    val nearestDueDebt = remember(activeDebts) {
        activeDebts.filter { it.dueDate != null }.minByOrNull { it.dueDate!! }
    }

    val totalOwedByMe = remember(allDebts) {
        allDebts.filter { it.direction == DebtDirection.OWED_BY_ME && !it.isClosed }.sumOf { it.remainingAmount }
    }
    val totalOwedToMe = remember(allDebts) {
        allDebts.filter { it.direction == DebtDirection.OWED_TO_ME && !it.isClosed }.sumOf { it.remainingAmount }
    }
    val hasBothDirections = remember(allDebts) {
        allDebts.any { it.direction == DebtDirection.OWED_BY_ME } &&
                allDebts.any { it.direction == DebtDirection.OWED_TO_ME }
    }

    val accentColor = if (isLent) IncomeGreen else MaterialTheme.colorScheme.primary
    val amountColor = when {
        activeDebts.isEmpty() -> MaterialTheme.colorScheme.onSurface
        isLent -> IncomeGreen
        else -> ExpenseRed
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top label + Active Count pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isLent) "إجمالي المستحقات المتبقية للتحصيل" else "إجمالي الالتزامات المتبقية للسداد",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val badgeColor = if (activeDebts.isEmpty()) IncomeGreen else accentColor
                Box(
                    modifier = Modifier
                        .clip(ShapeTokens.Full)
                        .background(badgeColor.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    val countLabel = if (activeDebts.isEmpty()) {
                        "لا توجد التزامات نشطة"
                    } else if (isLent) {
                        "${FormatterUtils.convertNumerals(activeDebts.size.toString())} سلفة نشطة"
                    } else {
                        "${FormatterUtils.convertNumerals(activeDebts.size.toString())} التزام نشط"
                    }
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                }
            }

            // Main Remaining Total
            Text(
                text = FormatterUtils.formatCurrency(totalRemaining),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                ),
                color = amountColor
            )

            // Progress section
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pct = (progress * 100).roundToInt()
                    Text(
                        text = if (isLent) "نسبة التحصيل: ${FormatterUtils.convertNumerals(pct.toString())}%"
                        else "نسبة السداد: ${FormatterUtils.convertNumerals(pct.toString())}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = (if (isLent) "المحصّل: " else "المسدد: ") + FormatterUtils.formatCurrency(totalSettled),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = if (progress >= 1f) IncomeGreen else accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Footer Metadata Row: Nearest Due Date + Total Original / Net Position
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Metric 1: Nearest Due Date
                val isOverdue = nearestDueDebt?.dueDate != null && nearestDueDebt.dueDate!! < System.currentTimeMillis()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(ShapeTokens.Md)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isLent) "أقرب موعد تحصيل" else "أقرب استحقاق قادم",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (nearestDueDebt?.dueDate != null) {
                                FormatterUtils.formatDate(nearestDueDebt.dueDate!!) + if (isOverdue) " (متأخر)" else ""
                            } else {
                                "غير محدد"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isOverdue) ExpenseRed else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Metric 2: Net Position (if user uses both directions) or Original Total
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(ShapeTokens.Md)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (hasBothDirections) {
                            val net = totalOwedToMe - totalOwedByMe
                            Text(
                                text = "صافي مركز الديون",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val prefix = if (net > 0) "+" else if (net < 0) "-" else ""
                            Text(
                                text = "$prefix${FormatterUtils.formatCurrency(kotlin.math.abs(net))}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = if (net >= 0) IncomeGreen else ExpenseRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (isLent) "إجمالي السلفيات المسجلة" else "إجمالي أصل الالتزامات",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatterUtils.formatCurrency(totalOriginal),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
