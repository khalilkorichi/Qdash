package com.qdash.presentation.analytics

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.CardAiContext
import com.qdash.domain.model.CardAiContextType
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.ui.theme.*
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import java.util.Calendar
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.changedToUp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.*


/**
 * 3. MonthComparisonCard - Compare expenses between two months
 */
@Composable
fun MonthComparisonCard(
    transactions: List<Transaction>,
    categories: List<Category>,
    compareMonthA: Int,
    compareYearA: Int,
    compareMonthB: Int,
    compareYearB: Int,
    onMonthAChange: (Int, Int) -> Unit,
    onMonthBChange: (Int, Int) -> Unit,
    onAiChatClick: (CardAiContext) -> Unit,
    modifier: Modifier = Modifier,
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    var showPickerA by remember { mutableStateOf(false) }
    var showPickerB by remember { mutableStateOf(false) }

    // 1. Filter transactions
    val txsA = remember(transactions, compareMonthA, compareYearA) {
        transactions.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.MONTH) == compareMonthA && cal.get(Calendar.YEAR) == compareYearA
        }
    }

    val txsB = remember(transactions, compareMonthB, compareYearB) {
        transactions.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.MONTH) == compareMonthB && cal.get(Calendar.YEAR) == compareYearB
        }
    }

    // 2. Calculations
    val expA = remember(txsA) { txsA.filter { it.type == TransactionType.EXPENSE } }
    val expB = remember(txsB) { txsB.filter { it.type == TransactionType.EXPENSE } }

    val totalExpA = remember(expA) { expA.sumOf { it.amount } }
    val totalExpB = remember(expB) { expB.sumOf { it.amount } }

    val diff = totalExpB - totalExpA
    val pctDiff = if (totalExpA > 0) (diff / totalExpA).toFloat() else 0f

    // 3. Category grouped amounts
    val catAmountsA = remember(expA) { expA.groupBy { it.categoryId }.mapValues { it.value.sumOf { tx -> tx.amount } } }
    val catAmountsB = remember(expB) { expB.groupBy { it.categoryId }.mapValues { it.value.sumOf { tx -> tx.amount } } }

    // All active category IDs in both months
    val allActiveCategoryIds = remember(catAmountsA, catAmountsB) {
        (catAmountsA.keys + catAmountsB.keys).toSet()
    }

    val comparisonList = remember(allActiveCategoryIds, categories, catAmountsA, catAmountsB) {
        allActiveCategoryIds.map { catId ->
            val cat = categories.firstOrNull { it.id == catId }
            val amtA = catAmountsA[catId] ?: 0.0
            val amtB = catAmountsB[catId] ?: 0.0
            val catDiff = amtB - amtA
            val catPct = if (amtA > 0) (catDiff / amtA).toFloat() else 0f
            CategoryComparison(
                categoryId = catId ?: -1L,
                name = cat?.name ?: "أخرى",
                color = cat?.color ?: "#6C63FF",
                amountA = amtA,
                amountB = amtB,
                diff = catDiff,
                pctDiff = catPct
            )
        }.sortedByDescending { max(it.amountA, it.amountB) }
    }

    if (showPickerA) {
        MonthYearPickerDialog(
            initialMonth = compareMonthA,
            initialYear = compareYearA,
            onDismiss = { showPickerA = false },
            onConfirm = { m, y ->
                onMonthAChange(m, y)
                showPickerA = false
            }
        )
    }

    if (showPickerB) {
        MonthYearPickerDialog(
            initialMonth = compareMonthB,
            initialYear = compareYearB,
            onDismiss = { showPickerB = false },
            onConfirm = { m, y ->
                onMonthBChange(m, y)
                showPickerB = false
            }
        )
    }

    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Xxl,
        backgroundColor = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مقارنة المصاريف بين الأشهر",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "تتبع تقلبات إنفاقك وتغير الصرف للفئات",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                CardAiChatButton(
                    onClick = {
                        val chartDataString = org.json.JSONObject().apply {
                            put("compareMonthA", compareMonthA + 1)
                            put("compareYearA", compareYearA)
                            put("compareMonthB", compareMonthB + 1)
                            put("compareYearB", compareYearB)
                            put("totalExpensesA", totalExpA)
                            put("totalExpensesB", totalExpB)
                            put("difference", diff)
                            put("percentageDifference", pctDiff)
                            
                            put("categoryComparisons", org.json.JSONArray().apply {
                                comparisonList.forEach {
                                    put(org.json.JSONObject().apply {
                                        put("category", it.name)
                                        put("amountA", it.amountA)
                                        put("amountB", it.amountB)
                                        put("difference", it.diff)
                                        put("percentageDifference", it.pctDiff)
                                    })
                                }
                            })
                        }.toString()
                        
                        val cardContext = CardAiContext(
                            cardId = "month_comparison",
                            cardTitle = "مقارنة المصاريف بين الأشهر",
                            cardType = CardAiContextType.MonthComparison,
                            chartData = chartDataString,
                            periodStart = periodStart,
                            periodEnd = periodEnd,
                            tooltipContent = "تسمح لك هذه الميزة باختيار أي شهرين ومقارنة حجم ومجالات الصرف بينهما.\n\nالفائدة: توضح لك بدقة الفئات التي ارتفع فيها الصرف فجأة لكي تبحث عن الأسباب وتحاول معالجتها في الفترات القادمة."
                        )
                        onAiChatClick(cardContext)
                    }
                )
            }

            // Selectors side-by-side with matched height & unclipped padding
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Selector Month A (Base Month)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showPickerA = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${arabicMonths[compareMonthA]} $compareYearA",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Centered "VS" badge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                    modifier = Modifier.height(34.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "مقابل",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Selector Month B (Comparison Month)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showPickerB = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, tint = SavingsAmber, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${arabicMonths[compareMonthB]} $compareYearB",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Symmetrical Compare Summary Boxes (2 equal period boxes + full-width net difference box)
            val isIncrease = diff > 0
            val resColor = when {
                diff > 0 -> ExpenseRed
                diff < 0 -> IncomeGreen
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val pctBadgeText = when {
                totalExpA <= 0.0 && totalExpB <= 0.0 -> "0%"
                totalExpA <= 0.0 && totalExpB > 0.0 -> "جديد"
                else -> (if (diff > 0) "+" else "") + "${(pctDiff * 100).toInt()}%"
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(7.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                                Text(
                                    text = "مجموع الصرف الأول",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatterUtils.formatCurrency(totalExpA),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(7.dp).background(SavingsAmber, CircleShape))
                                Text(
                                    text = "مجموع الصرف الثاني",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatterUtils.formatCurrency(totalExpB),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, resColor.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الفارق الكلي بين الشهرين",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = (if (diff > 0) "+" else "") + FormatterUtils.formatCurrency(diff),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = resColor
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = resColor.copy(alpha = 0.12f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isIncrease -> Icons.Default.TrendingUp
                                            diff < 0 -> Icons.Default.TrendingDown
                                            else -> Icons.Default.TrendingFlat
                                        },
                                        contentDescription = null,
                                        tint = resColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = pctBadgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                        color = resColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (comparisonList.isEmpty()) {
                Text(
                    text = "لا توجد مصاريف مسجلة للمقارنة في كلا الشهرين",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                )
            } else {
                // Grouped Bar Chart Section (tight 8.dp title-to-chart spacing)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "مخطط المقارنة بالفئات (أزرق: الشهر الأول | برتقالي: الشهر الثاني)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    GroupedBarChart(
                        comparisonList = comparisonList,
                        labelA = "${arabicMonths[compareMonthA]}",
                        labelB = "${arabicMonths[compareMonthB]}"
                    )
                }

                // Category Breakdown Section (tight 10.dp title-to-list & uniform card spacing)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "تفصيل مقارنة النفقات بالفئات",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    comparisonList.forEach { item ->
                        val itemColor = try { Color(android.graphics.Color.parseColor(item.color)) } catch (e: Exception) { MaterialTheme.colorScheme.primary }
                        val itemIncrease = item.diff > 0
                        val itemResColor = when {
                            item.diff > 0 -> ExpenseRed
                            item.diff < 0 -> IncomeGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val itemPctLabel = when {
                            item.amountA <= 0.0 && item.amountB <= 0.0 -> "0%"
                            item.amountA <= 0.0 && item.amountB > 0.0 -> "جديد"
                            else -> (if (item.diff > 0) "+" else "") + "${(item.pctDiff * 100).toInt()}%"
                        }

                        AppCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                    shape = ShapeTokens.Lg
                                ),
                            variant = CardVariant.SOLID,
                            shape = ShapeTokens.Lg,
                            backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(itemColor))
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = itemResColor.copy(alpha = 0.1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    itemIncrease -> Icons.Default.TrendingUp
                                                    item.diff < 0 -> Icons.Default.TrendingDown
                                                    else -> Icons.Default.TrendingFlat
                                                },
                                                contentDescription = null,
                                                tint = itemResColor,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = itemPctLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = itemResColor
                                            )
                                        }
                                    }
                                }

                                // Equal-width 3-column metrics strip
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("الشهر الأول", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = FormatterUtils.formatCurrency(item.amountA),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("الشهر الثاني", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = FormatterUtils.formatCurrency(item.amountB),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text("التغير الفعلي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = (if (itemIncrease) "+" else "") + FormatterUtils.formatCurrency(item.diff),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = itemResColor,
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
            }
        }
    }
}

data class CategoryComparison(
    val categoryId: Long,
    val name: String,
    val color: String,
    val amountA: Double,
    val amountB: Double,
    val diff: Double,
    val pctDiff: Float
)

