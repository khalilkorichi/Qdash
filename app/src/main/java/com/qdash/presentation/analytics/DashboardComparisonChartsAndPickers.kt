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
 * GroupedBarChart - Custom Canvas for month to month comparative bar chart (Scrollable)
 */
@Composable
fun GroupedBarChart(
    comparisonList: List<CategoryComparison>,
    labelA: String,
    labelB: String,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    
    val blueColor = MaterialTheme.colorScheme.primary
    val orangeColor = SavingsAmber

    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    
    val textPaint = remember(axisLabelColor, density) {
        android.graphics.Paint().apply {
            color = axisLabelColor.toArgb()
            textSize = with(density) { 9.sp.toPx() }
            textAlign = android.graphics.Paint.Align.RIGHT
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
    }

    val xTextPaint = remember(axisLabelColor, density) {
        android.graphics.Paint().apply {
            color = axisLabelColor.toArgb()
            textSize = with(density) { 9.sp.toPx() }
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
    }

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    val maxVal = comparisonList.maxOfOrNull { max(it.amountA, it.amountB) }?.takeIf { it > 0 } ?: 10000.0
    val yMax = maxVal * 1.15

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.3f))
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Fixed Y-Axis Container
            Canvas(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp)
            ) {
                val topPadding = 8.dp.toPx()
                val bottomPadding = 20.dp.toPx()
                val chartHeight = size.height - topPadding - bottomPadding
                val gridLines = 4
                
                val decimalFormat = java.text.DecimalFormat(
                    "#,##0",
                    java.text.DecimalFormatSymbols(java.util.Locale.US)
                )

                for (i in 0 until gridLines) {
                    val fraction = i.toFloat() / (gridLines - 1)
                    val amount = yMax * fraction
                    val y = size.height - bottomPadding - (fraction * chartHeight)
                    
                    val labelText = FormatterUtils.convertNumerals("${decimalFormat.format(amount)}")
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(
                            labelText,
                            size.width - 6.dp.toPx(),
                            y + 3.dp.toPx(),
                            textPaint
                        )
                    }
                }
            }

            // Scrollable bars container
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(scrollState)
            ) {
                val itemWidthDp = 75.dp
                val contentWidth = itemWidthDp * comparisonList.size.coerceAtLeast(4)

                Canvas(
                    modifier = Modifier
                        .width(contentWidth)
                        .fillMaxHeight()
                        .padding(vertical = 12.dp)
                ) {
                    val topPadding = 8.dp.toPx()
                    val bottomPadding = 20.dp.toPx()
                    val chartHeight = size.height - topPadding - bottomPadding
                    val chartWidth = size.width

                    // 1. Draw Gridlines
                    val gridLines = 4
                    for (i in 0 until gridLines) {
                        val fraction = i.toFloat() / (gridLines - 1)
                        val y = size.height - bottomPadding - (fraction * chartHeight)

                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, y),
                            end = Offset(chartWidth, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i > 0) PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f) else null
                        )
                    }

                    // 2. Draw Grouped Bars
                    val numGroups = comparisonList.size
                    val groupWidth = chartWidth / numGroups
                    val barWidth = 12.dp.toPx()
                    val barSpacing = 2.dp.toPx()
                    val cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                    comparisonList.forEachIndexed { idx, item ->
                        val centerX = (idx + 0.5f) * groupWidth

                        // Bar Heights
                        val heightA = ((item.amountA / yMax) * chartHeight).toFloat()
                        val heightB = ((item.amountB / yMax) * chartHeight).toFloat()

                        // Draw Bar A (Blue/Primary)
                        if (heightA > 0f) {
                            drawRoundRect(
                                color = blueColor,
                                topLeft = Offset(centerX - barWidth - barSpacing / 2, size.height - bottomPadding - heightA),
                                size = Size(barWidth, heightA),
                                cornerRadius = cornerRadius
                            )
                        }

                        // Draw Bar B (Orange/Amber)
                        if (heightB > 0f) {
                            drawRoundRect(
                                color = orangeColor,
                                topLeft = Offset(centerX + barSpacing / 2, size.height - bottomPadding - heightB),
                                size = Size(barWidth, heightB),
                                cornerRadius = cornerRadius
                            )
                        }

                        // Draw X-Axis category name label
                        drawIntoCanvas { canvas ->
                            val label = if (item.name.length > 7) item.name.take(6) + ".." else item.name
                            canvas.nativeCanvas.drawText(
                                label,
                                centerX,
                                size.height - bottomPadding + 14.dp.toPx(),
                                xTextPaint
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * MonthYearPickerDialog - A custom picker dialog to select month & year for comparison
 */
@Composable
fun MonthYearPickerDialog(
    initialMonth: Int,
    initialYear: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var selectedMonth by remember { mutableStateOf(initialMonth) }
    var selectedYear by remember { mutableStateOf(initialYear) }
    
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val years = remember { (currentYear - 4..currentYear).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onConfirm(selectedMonth, selectedYear) }) {
                Text("تأكيد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
        title = {
            Text(
                text = "اختر الشهر والسنة",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Year selection row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("السنة:", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        years.forEach { y ->
                            val isSelected = selectedYear == y
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedYear = y },
                                label = { Text("$y") }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                // Month Grid (4x3 layout)
                Text("الشهر:", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val m = row * 3 + col
                                val isSelected = selectedMonth == m
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary 
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                        )
                                        .clickable { selectedMonth = m }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = arabicMonths[m],
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

/**
 * YearPickerDialog - A custom picker dialog to select year for comparison/dashboard
 */
@Composable
fun YearPickerDialog(
    initialYear: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var selectedYear by remember { mutableStateOf(initialYear) }
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val years = remember { (currentYear - 4..currentYear).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onConfirm(selectedYear) }) {
                Text("تأكيد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
        title = {
            Text(
                text = "اختر السنة",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                years.forEach { y ->
                    val isSelected = selectedYear == y
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedYear = y },
                        label = { Text("$y") }
                    )
                }
            }
        }
    )
}
