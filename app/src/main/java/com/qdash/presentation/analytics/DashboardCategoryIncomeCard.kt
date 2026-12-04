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
 * 2. CategoryVsIncomeChartCard - Pie Chart or Bar Chart showing expenses as % of income
 */
@Composable
fun CategoryVsIncomeChartCard(
    transactions: List<Transaction>,
    categories: List<Category>,
    totalIncome: Double,
    selectedCategory: CategoryShare?,
    onSelectedCategoryChange: (CategoryShare?) -> Unit,
    onHelpClick: (String, String) -> Unit,
    onCategoryLongClick: (CategoryShare) -> Unit,
    modifier: Modifier = Modifier
) {
    val Primary = MaterialTheme.colorScheme.primary
    var viewMode by remember { mutableStateOf(ChartViewMode.DONUT) }

    // 1. Group expenses and calculate amounts
    val expensesOnly = remember(transactions) { transactions.filter { it.type == TransactionType.EXPENSE } }
    val totalExpenses = remember(expensesOnly) { expensesOnly.sumOf { it.amount } }

    // 2. Prepare Category Shares list
    val shares = remember(expensesOnly, categories, totalIncome, totalExpenses) {
        expensesOnly.groupBy { it.categoryId }.map { (catId, txList) ->
            val cat = categories.firstOrNull { it.id == catId }
            val sum = txList.sumOf { it.amount }
            // Percentage of income (or fallback to percentage of total expenses if income is 0)
            val pct = if (totalIncome > 0) (sum / totalIncome).toFloat() else if (totalExpenses > 0) (sum / totalExpenses).toFloat() else 0f
            CategoryShare(
                categoryId = catId ?: 0L,
                categoryName = cat?.name ?: "أخرى",
                amount = sum,
                percentage = pct,
                color = cat?.color ?: "#6C63FF"
            )
        }.sortedByDescending { it.amount }
    }

    // 3. For Donut Chart: We need slices that sum up to exactly 100% (or 1.0f) of the circle.
    // If totalExpenses <= totalIncome, we can represent totalIncome as the 100% circle:
    // Slices: categories + "Savings" slice.
    // If totalExpenses > totalIncome or totalIncome == 0, we represent totalExpenses as 100% of the circle, and just show details relative to income in the legend.
    val useIncomeAsBase = totalIncome > 0 && totalExpenses <= totalIncome
    val donutSlices = remember(shares, totalIncome, totalExpenses, useIncomeAsBase) {
        if (useIncomeAsBase) {
            val list = shares.map { share ->
                donutSliceData(
                    name = share.categoryName,
                    pctOfCircle = share.percentage,
                    color = share.color,
                    isSavings = false,
                    originalShare = share
                )
            }.toMutableList()
            // Add savings slice
            val savingsAmt = totalIncome - totalExpenses
            val savingsPct = (savingsAmt / totalIncome).toFloat()
            if (savingsPct > 0.01f) {
                list.add(
                    donutSliceData(
                        name = "الادخار / المتبقي",
                        pctOfCircle = savingsPct,
                        color = "#22C55E", // Green
                        isSavings = true,
                        originalShare = CategoryShare(0L, "الادخار / المتبقي", savingsAmt, savingsPct, "#22C55E")
                    )
                )
            }
            list
        } else {
            // Slices sum to 100% of expenses
            shares.map { share ->
                val pctOfExp = if (totalExpenses > 0) (share.amount / totalExpenses).toFloat() else 0f
                donutSliceData(
                    name = share.categoryName,
                    pctOfCircle = pctOfExp,
                    color = share.color,
                    isSavings = false,
                    originalShare = share
                )
            }
        }
    }

    val animatedProgresses = donutSlices.associate { slice ->
        val isSelected = selectedCategory?.categoryName == slice.name
        slice.name to animateFloatAsState(
            targetValue = if (isSelected) 1f else 0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            label = "anim_${slice.name}"
        ).value
    }

    val parsedShareColors = remember(donutSlices) {
        donutSlices.associate { slice ->
            slice.name to (try { Color(android.graphics.Color.parseColor(slice.color)) } catch (e: Exception) { null })
        }
    }

    val parsedBarBrushes = remember(shares) {
        shares.associate { share ->
            val c = try { Color(android.graphics.Color.parseColor(share.color)) } catch (e: Exception) { Color.Gray }
            share.categoryName to Brush.verticalGradient(colors = listOf(c, c.copy(alpha = 0.5f)))
        }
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
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header with Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "نسبة المصاريف من الدخل",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (useIncomeAsBase) "توزيع الدخل الكلي بين النفقات والادخار" else "توزيع المصاريف مقارنة بالدخل المتاح",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Bar button
                        val barBg by animateColorAsState(
                            targetValue = if (viewMode == ChartViewMode.BAR) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(220), label = "barBg"
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(barBg)
                                .clickable { viewMode = ChartViewMode.BAR }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = "أعمدة",
                                tint = if (viewMode == ChartViewMode.BAR) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Donut button
                        val donutBg by animateColorAsState(
                            targetValue = if (viewMode == ChartViewMode.DONUT) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(220), label = "donutBg"
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(donutBg)
                                .clickable { viewMode = ChartViewMode.DONUT }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PieChart,
                                contentDescription = "دائرة",
                                tint = if (viewMode == ChartViewMode.DONUT) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            if (shares.isEmpty()) {
                Text(
                    text = "لا توجد مصاريف مسجلة لعرضها",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextGray,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else if (viewMode == ChartViewMode.DONUT) {
                // Donut Canvas
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .pointerInput(donutSlices) {
                            val longPressTimeoutMs = 400L
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downTime = System.currentTimeMillis()
                                val downOffset = down.position
                                var longPressTriggered = false

                                do {
                                    val elapsed = System.currentTimeMillis() - downTime
                                    if (!longPressTriggered && elapsed >= longPressTimeoutMs) {
                                        longPressTriggered = true
                                        val centerX = size.width / 2f
                                        val centerY = size.height / 2f
                                        val dx = downOffset.x - centerX
                                        val dy = downOffset.y - centerY
                                        val distance = sqrt(dx * dx + dy * dy)
                                        val outerRadius = centerX
                                        val innerRadius = outerRadius - 38.dp.toPx()
                                        if (distance in innerRadius..outerRadius) {
                                            val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                            val chartAngle = (degrees + 90f + 360f) % 360f
                                            var currentAngle = 0f
                                            var bestMatch: donutSliceData? = null
                                            for (slice in donutSlices) {
                                                val sweep = slice.pctOfCircle * 360f
                                                if (chartAngle >= currentAngle && chartAngle < currentAngle + sweep) {
                                                    bestMatch = slice; break
                                                }
                                                currentAngle += sweep
                                            }
                                            if (bestMatch != null && !bestMatch.isSavings) {
                                                onCategoryLongClick(bestMatch.originalShare)
                                            }
                                        }
                                    }
                                    val event = withTimeoutOrNull(16) { awaitPointerEvent() } ?: continue
                                    val upPointer = event.changes.firstOrNull { it.changedToUp() }
                                    if (upPointer != null) {
                                        upPointer.consume()
                                        if (!longPressTriggered) {
                                            val centerX = size.width / 2f
                                            val centerY = size.height / 2f
                                            val dx = downOffset.x - centerX
                                            val dy = downOffset.y - centerY
                                            val distance = sqrt(dx * dx + dy * dy)
                                            val outerRadius = centerX
                                            val innerRadius = outerRadius - 38.dp.toPx()
                                            if (distance in innerRadius..outerRadius) {
                                                val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                                val chartAngle = (degrees + 90f + 360f) % 360f
                                                var currentAngle = 0f
                                                var bestMatch: donutSliceData? = null
                                                for (slice in donutSlices) {
                                                    val sweep = slice.pctOfCircle * 360f
                                                    if (chartAngle >= currentAngle && chartAngle < currentAngle + sweep) {
                                                        bestMatch = slice; break
                                                    }
                                                    currentAngle += sweep
                                                }
                                                if (bestMatch != null) {
                                                    onSelectedCategoryChange(
                                                        if (selectedCategory?.categoryName == bestMatch.name) null
                                                        else bestMatch.originalShare
                                                    )
                                                }
                                            } else {
                                                onSelectedCategoryChange(null)
                                            }
                                        }
                                        break
                                    }
                                } while (true)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val themePrimaryColor = MaterialTheme.colorScheme.primary

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val outerRadius = centerX - 10.dp.toPx()

                        var currentAngle = -90f
                        donutSlices.forEach { slice ->
                            val sweep = slice.pctOfCircle * 360f
                            val parseColor = parsedShareColors[slice.name] ?: themePrimaryColor
                            val isSelected = selectedCategory?.categoryName == slice.name
                            val isActive = selectedCategory == null || isSelected
                            val progress = animatedProgresses[slice.name] ?: 0f

                            val strokeWidthVal = with(density) { (28.dp + (6.dp * progress)).toPx() }
                            val shiftX = if (progress > 0f) {
                                val midAngle = currentAngle + sweep / 2f
                                val rad = Math.toRadians(midAngle.toDouble())
                                val popOutDist = with(density) { (5.dp * progress).toPx() }
                                (popOutDist * cos(rad)).toFloat()
                            } else 0f
                            
                            val shiftY = if (progress > 0f) {
                                val midAngle = currentAngle + sweep / 2f
                                val rad = Math.toRadians(midAngle.toDouble())
                                val popOutDist = with(density) { (5.dp * progress).toPx() }
                                (popOutDist * sin(rad)).toFloat()
                            } else 0f

                            val r_mid = outerRadius - strokeWidthVal / 2f
                            val gap = if (donutSlices.size > 1) 2f else 0f
                            val adjustedSweep = (sweep - gap).coerceAtLeast(0f)

                            val topLeftOffset = Offset(centerX + shiftX - r_mid, centerY + shiftY - r_mid)
                            val arcSize = Size(r_mid * 2, r_mid * 2)

                            drawArc(
                                color = parseColor.copy(alpha = if (isActive) 1f else 0.25f),
                                startAngle = currentAngle + gap / 2f,
                                sweepAngle = adjustedSweep,
                                useCenter = false,
                                topLeft = topLeftOffset,
                                size = arcSize,
                                style = Stroke(width = strokeWidthVal, cap = StrokeCap.Round)
                            )
                            currentAngle += sweep
                        }
                    }

                    // Center label
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectedCategoryChange(null) }
                            .padding(16.dp)
                    ) {
                        if (selectedCategory != null) {
                            Text(
                                text = selectedCategory.categoryName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextGray
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(selectedCategory.amount),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Text(
                                text = if (useIncomeAsBase) "إجمالي الدخل" else "إجمالي المصاريف",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                                color = TextGray
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(if (useIncomeAsBase) totalIncome else totalExpenses),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, fontSize = 15.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Float labels
                    var accumulatedAngle = 0f
                    donutSlices.forEach { slice ->
                        val sweep = slice.pctOfCircle * 360f
                        val isSelected = selectedCategory?.categoryName == slice.name
                        if (isSelected) {
                            val midAngle = -90f + accumulatedAngle + sweep / 2f
                            val rad = Math.toRadians(midAngle.toDouble())
                            val progress = animatedProgresses[slice.name] ?: 0f
                            
                            val strokeWidthDp = 28.dp + 6.dp * progress
                            val radiusDp = 110.dp - 10.dp - strokeWidthDp / 2f
                            val finalRadiusDp = radiusDp + 5.dp * progress
                            
                            val badgeOffsetX = (finalRadiusDp.value * cos(rad)).toFloat().dp
                            val badgeOffsetY = (finalRadiusDp.value * sin(rad)).toFloat().dp
                            val parseColor = parsedShareColors[slice.name] ?: Primary

                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .absoluteOffset(x = badgeOffsetX, y = badgeOffsetY)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                    border = BorderStroke(1.5.dp, parseColor),
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = 6.dp
                                ) {
                                    Text(
                                        text = "${slice.name} • ${(slice.pctOfCircle * 100).toInt()}%",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        accumulatedAngle += sweep
                    }
                }
            } else {
                // Bar Chart relative to income
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        shares.take(6).forEach { share ->
                            val parseColor = try { Color(android.graphics.Color.parseColor(share.color)) } catch (e: Exception) { Primary }
                            val isSelected = selectedCategory?.categoryName == share.categoryName
                            val isActive = selectedCategory == null || isSelected

                            val displayPct = if (totalIncome > 0) (share.amount / totalIncome).toFloat() else share.percentage

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectedCategoryChange(if (isSelected) null else share) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.5f)
                                        .height(130.dp * displayPct.coerceIn(0.05f, 1f))
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(
                                            parsedBarBrushes[share.categoryName] ?: Brush.verticalGradient(
                                                colors = listOf(parseColor, parseColor.copy(alpha = 0.5f))
                                            ),
                                            alpha = if (isActive) 1f else 0.3f
                                        )
                                        .border(
                                            width = if (isSelected) 2.dp else 0.dp,
                                            color = if (isSelected) parseColor else Color.Transparent,
                                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                        )
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = share.categoryName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold, fontSize = 9.sp),
                                    color = if (isSelected) parseColor else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${(displayPct * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.sp),
                                    color = TextGray
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Income / Expense Warnings
            if (totalIncome == 0.0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "ملاحظة: لم يتم تسجيل أي دخل لهذه الفترة. تم حساب النسب المئوية مقارنة بإجمالي المصاريف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Legend / Breakdown List
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shares.forEach { share ->
                    val parseColor = try { Color(android.graphics.Color.parseColor(share.color)) } catch (e: Exception) { Primary }
                    val isSelected = selectedCategory?.categoryName == share.categoryName
                    val pctOfIncome = if (totalIncome > 0) (share.amount / totalIncome) else 0.0
                    val pctOfExp = if (totalExpenses > 0) (share.amount / totalExpenses) else 0.0

                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth(),
                        variant = CardVariant.SOLID,
                        shape = ShapeTokens.Lg,
                        backgroundColor = if (isSelected) parseColor.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        onClick = { onSelectedCategoryChange(if (isSelected) null else share) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(parseColor))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(share.categoryName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(FormatterUtils.formatCurrency(share.amount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold))
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (totalIncome > 0) "نسبة من الدخل: ${(pctOfIncome * 100).toInt()}%" 
                                               else "نسبة من المصاريف: ${(pctOfExp * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextGray
                                    )
                                    if (totalIncome > 0) {
                                        Text(
                                            text = "من النفقات: ${(pctOfExp * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextGray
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

private data class donutSliceData(
    val name: String,
    val pctOfCircle: Float,
    val color: String,
    val isSavings: Boolean,
    val originalShare: CategoryShare
)

