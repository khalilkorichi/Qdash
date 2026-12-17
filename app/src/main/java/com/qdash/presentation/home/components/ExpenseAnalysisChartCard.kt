package com.qdash.presentation.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.presentation.home.ChartSkeleton
import com.qdash.presentation.home.ExpenseTrendPoint
import com.qdash.ui.theme.TextGray

private val CHART_PERIODS = listOf(
    "DAY" to "يومي",
    "WEEK" to "أسبوعي",
    "MONTH" to "شهري",
    "YEAR" to "سنوي"
)
private val ChartCardShape = RoundedCornerShape(20.dp)
private val PeriodPillShape = RoundedCornerShape(12.dp)

@Composable
fun ExpenseAnalysisChartCard(
    expenseTrendData: List<ExpenseTrendPoint>,
    chartPeriod: String,
    isLoading: Boolean,
    onPeriodSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        Text(
            text = "تحليل المصروفات",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (isLoading) {
            ChartSkeleton()
        } else {
            val outlineVariant = MaterialTheme.colorScheme.outlineVariant
            val cardBorder = remember(outlineVariant) { BorderStroke(1.dp, outlineVariant.copy(alpha = 0.3f)) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ChartCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                border = cardBorder
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Time Period Selector Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CHART_PERIODS.forEach { (p, label) ->
                            val isSelected = chartPeriod == p
                            val bg = if (isSelected) primary else MaterialTheme.colorScheme.background
                            val tc = if (isSelected) MaterialTheme.colorScheme.onPrimary else TextGray
                            Box(
                                modifier = Modifier
                                    .clip(PeriodPillShape)
                                    .background(bg)
                                    .clickable { onPeriodSelected(p) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tc,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Line Chart (cached paths, brush, stroke, paint)
                    val maxAmountDouble = remember(expenseTrendData) {
                        expenseTrendData.maxOfOrNull { it.amount } ?: 0.0
                    }
                    if (expenseTrendData.isEmpty() || maxAmountDouble <= 0.0) {
                        Box(modifier = Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                            Text("لا توجد مصروفات متاحة في هذه الفترة", color = TextGray, style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        val maxAmount = maxAmountDouble.toFloat().coerceAtLeast(1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .drawWithCache {
                                    val n = expenseTrendData.size
                                    val w = size.width
                                    val h = size.height - 20.dp.toPx()
                                    val stepX = w / (n - 1).coerceAtLeast(1)
                                    val xs = FloatArray(n)
                                    val ys = FloatArray(n)
                                    val path = Path()

                                    for (i in 0 until n) {
                                        val x = i * stepX
                                        val y = h - ((expenseTrendData[i].amount.toFloat() / maxAmount) * h * 0.8f)
                                        xs[i] = x
                                        ys[i] = y
                                        if (i == 0) {
                                            path.moveTo(x, y)
                                        } else {
                                            val midX = xs[i - 1] + (x - xs[i - 1]) / 2f
                                            path.cubicTo(midX, ys[i - 1], midX, y, x, y)
                                        }
                                    }

                                    val fillPath = Path().apply {
                                        addPath(path)
                                        lineTo(w, h)
                                        lineTo(0f, h)
                                        close()
                                    }
                                    val fillBrush = Brush.verticalGradient(
                                        colors = listOf(primary.copy(alpha = 0.2f), Color.Transparent),
                                        startY = 0f,
                                        endY = h
                                    )
                                    val lineStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                    val textPaint = android.graphics.Paint().apply {
                                        color = android.graphics.Color.GRAY
                                        textSize = 10.sp.toPx()
                                        textAlign = android.graphics.Paint.Align.CENTER
                                        isAntiAlias = true
                                    }
                                    val r7 = 7.dp.toPx()
                                    val r5 = 5.dp.toPx()
                                    val r3_5 = 3.5.dp.toPx()
                                    val r2 = 2.dp.toPx()
                                    val labelY = h + 15.dp.toPx()
                                    val labelStep = (n / 7).coerceAtLeast(1)

                                    onDrawBehind {
                                        drawPath(path = fillPath, brush = fillBrush, style = Fill)
                                        drawPath(path = path, color = primary, style = lineStroke)
                                        for (i in 0 until n) {
                                            val pt = expenseTrendData[i]
                                            val center = Offset(xs[i], ys[i])
                                            if (pt.amount == maxAmountDouble && pt.amount > 0.0) {
                                                drawCircle(color = Color.Black, radius = r7, center = center)
                                                drawCircle(color = primary, radius = r5, center = center)
                                                drawCircle(color = Color.White, radius = r2, center = center)
                                            } else {
                                                drawCircle(color = Color.White, radius = r3_5, center = center)
                                                drawCircle(color = primary, radius = r2, center = center)
                                            }
                                            if (n <= 7 || i % labelStep == 0 || i == n - 1) {
                                                drawContext.canvas.nativeCanvas.drawText(pt.label, xs[i], labelY, textPaint)
                                            }
                                        }
                                    }
                                }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
