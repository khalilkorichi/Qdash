package com.qdash.presentation.analytics.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import com.qdash.ui.theme.*
import com.qdash.presentation.analytics.CashFlowTrend
import com.qdash.presentation.analytics.HelpIconButton

private val CashFlowGridDashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
private val CashFlowSelectedDashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

/**
 * Cash-flow line chart card (income vs expense over time).
 * Extracted from AnalyticsScreen to keep it under the SIZE-002 line limit.
 */
@Composable
fun AnalyticsCashFlowChart(
    trendData: List<CashFlowTrend>,
    onHelpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val textPaint = remember(labelColor, density) {
        android.graphics.Paint().apply {
            color = labelColor.toArgb()
            textSize = with(density) { 9.sp.toPx() }
            textAlign = android.graphics.Paint.Align.RIGHT
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
    }
    val xTextPaint = remember(labelColor, density) {
        android.graphics.Paint().apply {
            color = labelColor.toArgb()
            textSize = with(density) { 10.sp.toPx() }
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
    }
    var selectedTrendIndex by remember { mutableStateOf<Int?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val incomeColor = IncomeGreen
    val expenseColor = ExpenseRed

    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Xl,
        backgroundColor = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "التدفق النقدي التاريخي (الدخل vs المصروف)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                HelpIconButton(onClick = onHelpClick)
            }
            Spacer(modifier = Modifier.height(20.dp))

            val gridLineColor = MaterialTheme.colorScheme.outlineVariant
            val useWestern = FormatterUtils.useWesternNumerals

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .pointerInput(trendData) {
                        detectTapGestures { offset ->
                            val leftPadding = 56.dp.toPx()
                            val rightPadding = 8.dp.toPx()
                            val chartWidth = size.width - leftPadding - rightPadding
                            if (trendData.size > 1) {
                                val stepX = chartWidth / (trendData.size - 1)
                                val clickedIndex = ((offset.x - leftPadding + stepX / 2f) / stepX)
                                    .toInt().coerceIn(0, trendData.size - 1)
                                selectedTrendIndex = if (selectedTrendIndex == clickedIndex) null else clickedIndex
                            } else if (trendData.isNotEmpty()) {
                                selectedTrendIndex = 0
                            }
                        }
                    }
                    .drawWithCache {
                        val n = trendData.size
                        if (n == 0) {
                            return@drawWithCache onDrawBehind {}
                        }
                        val leftPadding = 56.dp.toPx()
                        val rightPadding = 8.dp.toPx()
                        val topPadding = 12.dp.toPx()
                        val bottomPadding = 24.dp.toPx()
                        val chartWidth = size.width - leftPadding - rightPadding
                        val chartHeight = size.height - topPadding - bottomPadding
                        val baseY = size.height - bottomPadding

                        val maxAmount = trendData.maxOfOrNull { maxOf(it.income, it.expense) }?.takeIf { it > 0 } ?: 10000.0
                        val yAxisMax = maxAmount * 1.15

                        val gridLines = 4
                        val gridYs = FloatArray(gridLines)
                        val yLabels = Array(gridLines) { i ->
                            val fraction = i.toFloat() / (gridLines - 1)
                            gridYs[i] = baseY - (fraction * chartHeight)
                            FormatterUtils.convertNumerals("${FormatterUtils.formatGroupedInteger(yAxisMax * fraction)} دج", useWestern)
                        }

                        val stepX = chartWidth / (n - 1).coerceAtLeast(1)
                        val xs = FloatArray(n)
                        val yIncomes = FloatArray(n)
                        val yExpenses = FloatArray(n)
                        val incomePath = Path()
                        val expensePath = Path()

                        for (i in 0 until n) {
                            val trend = trendData[i]
                            val x = leftPadding + i * stepX
                            val yIncome = baseY - ((trend.income / yAxisMax) * chartHeight).toFloat().coerceIn(0f, chartHeight)
                            val yExpense = baseY - ((trend.expense / yAxisMax) * chartHeight).toFloat().coerceIn(0f, chartHeight)
                            xs[i] = x
                            yIncomes[i] = yIncome
                            yExpenses[i] = yExpense
                            if (i == 0) {
                                incomePath.moveTo(x, yIncome)
                                expensePath.moveTo(x, yExpense)
                            } else {
                                val midX = xs[i - 1] + (x - xs[i - 1]) / 2f
                                incomePath.cubicTo(midX, yIncomes[i - 1], midX, yIncome, x, yIncome)
                                expensePath.cubicTo(midX, yExpenses[i - 1], midX, yExpense, x, yExpense)
                            }
                        }

                        val incomeFillPath = if (n > 1) Path().apply {
                            addPath(incomePath)
                            lineTo(leftPadding + chartWidth, baseY)
                            lineTo(leftPadding, baseY)
                            close()
                        } else null
                        val expenseFillPath = if (n > 1) Path().apply {
                            addPath(expensePath)
                            lineTo(leftPadding + chartWidth, baseY)
                            lineTo(leftPadding, baseY)
                            close()
                        } else null
                        val incomeBrush = Brush.verticalGradient(
                            colors = listOf(incomeColor.copy(alpha = 0.18f), Color.Transparent),
                            startY = topPadding,
                            endY = baseY
                        )
                        val expenseBrush = Brush.verticalGradient(
                            colors = listOf(expenseColor.copy(alpha = 0.12f), Color.Transparent),
                            startY = topPadding,
                            endY = baseY
                        )
                        val lineStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        val baseGridColor = gridLineColor.copy(alpha = 0.8f)
                        val minorGridColor = gridLineColor.copy(alpha = 0.25f)
                        val selectedGuideColor = primaryColor.copy(alpha = 0.18f)
                        val baseGridStroke = 1.5.dp.toPx()
                        val minorGridStroke = 1.dp.toPx()
                        val yLabelX = leftPadding - 8.dp.toPx()
                        val yLabelOffset = 4.dp.toPx()
                        val xLabelY = baseY + 18.dp.toPx()
                        val r7 = 7.dp.toPx()
                        val r5 = 5.dp.toPx()
                        val r4 = 4.dp.toPx()
                        val r2 = 2.dp.toPx()
                        val rightX = size.width - rightPadding

                        onDrawBehind {
                            for (i in 0 until gridLines) {
                                val y = gridYs[i]
                                drawLine(
                                    color = if (i == 0) baseGridColor else minorGridColor,
                                    start = Offset(leftPadding, y),
                                    end = Offset(rightX, y),
                                    strokeWidth = if (i == 0) baseGridStroke else minorGridStroke,
                                    pathEffect = if (i > 0) CashFlowGridDashEffect else null
                                )
                                drawIntoCanvas { canvas ->
                                    canvas.nativeCanvas.drawText(yLabels[i], yLabelX, y + yLabelOffset, textPaint)
                                }
                            }

                            if (incomeFillPath != null && expenseFillPath != null) {
                                drawPath(path = incomeFillPath, brush = incomeBrush, style = Fill)
                                drawPath(path = expenseFillPath, brush = expenseBrush, style = Fill)
                            }

                            drawPath(path = incomePath, color = incomeColor, style = lineStroke)
                            drawPath(path = expensePath, color = expenseColor, style = lineStroke)

                            val selected = selectedTrendIndex
                            for (i in 0 until n) {
                                val x = xs[i]
                                val yIncome = yIncomes[i]
                                val yExpense = yExpenses[i]
                                if (selected == i) {
                                    drawLine(color = selectedGuideColor, start = Offset(x, topPadding), end = Offset(x, baseY), strokeWidth = baseGridStroke, pathEffect = CashFlowSelectedDashEffect)
                                    drawCircle(color = Color.Black, radius = r7, center = Offset(x, yIncome))
                                    drawCircle(color = incomeColor, radius = r5, center = Offset(x, yIncome))
                                    drawCircle(color = Color.White, radius = r2, center = Offset(x, yIncome))
                                    drawCircle(color = Color.Black, radius = r7, center = Offset(x, yExpense))
                                    drawCircle(color = expenseColor, radius = r5, center = Offset(x, yExpense))
                                    drawCircle(color = Color.White, radius = r2, center = Offset(x, yExpense))
                                } else {
                                    drawCircle(color = Color.White, radius = r4, center = Offset(x, yIncome))
                                    drawCircle(color = incomeColor, radius = r2, center = Offset(x, yIncome))
                                    drawCircle(color = Color.White, radius = r4, center = Offset(x, yExpense))
                                    drawCircle(color = expenseColor, radius = r2, center = Offset(x, yExpense))
                                }
                                drawIntoCanvas { canvas ->
                                    canvas.nativeCanvas.drawText(trendData[i].periodLabel, x, xLabelY, xTextPaint)
                                }
                            }
                        }
                    }
            )

            // Selected point detail card
            selectedTrendIndex?.let { index ->
                val trend = trendData.getOrNull(index)
                if (trend != null) {
                    AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        AppCard(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            variant = CardVariant.SOLID,
                            shape = ShapeTokens.Lg,
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "تفاصيل التدفق: ${trend.periodLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AppCircleIconButton(
                                        icon = Icons.Default.Close,
                                        contentDescription = "إغلاق التفاصيل",
                                        tint = TextGray,
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                        size = 28.dp,
                                        iconSize = 14.dp,
                                        onClick = { selectedTrendIndex = null }
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("الدخل", style = MaterialTheme.typography.labelSmall, color = TextGray)
                                        Text(FormatterUtils.formatCurrency(trend.income), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = IncomeGreen)
                                    }
                                    Column {
                                        Text("المصاريف", style = MaterialTheme.typography.labelSmall, color = TextGray)
                                        Text(FormatterUtils.formatCurrency(trend.expense), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = ExpenseRed)
                                    }
                                    val diff = trend.income - trend.expense
                                    Column {
                                        Text("الصافي", style = MaterialTheme.typography.labelSmall, color = TextGray)
                                        Text(
                                            text = (if (diff >= 0) "+" else "") + FormatterUtils.formatCurrency(diff),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (diff >= 0) IncomeGreen else ExpenseRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Legend
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).background(IncomeGreen, CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("الدخل الكلي", style = MaterialTheme.typography.labelSmall, color = TextGray)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).background(ExpenseRed, CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("المصاريف", style = MaterialTheme.typography.labelSmall, color = TextGray)
                }
            }
        }
    }
}
