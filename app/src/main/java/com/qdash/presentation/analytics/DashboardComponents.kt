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


internal val arabicMonths: Array<String> get() = FormatterUtils.getMonthNames()

/**
 * 1. DashboardOverviewCard - Consumption of Income summary
 */
@Composable
fun DashboardOverviewCard(
    totalIncome: Double,
    totalExpenses: Double,
    onAiChatClick: (CardAiContext) -> Unit,
    modifier: Modifier = Modifier,
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    val savings = (totalIncome - totalExpenses).coerceAtLeast(0.0)
    val spentRatio = if (totalIncome > 0) (totalExpenses / totalIncome).toFloat() else 0f
    
    val animatedRatio by animateFloatAsState(
        targetValue = spentRatio.coerceIn(0f, 1.2f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "spentRatio"
    )

    // Color based on spent ratio
    val indicatorColor = when {
        spentRatio <= 0.70f -> IncomeGreen
        spentRatio <= 0.90f -> SavingsAmber
        else -> ExpenseRed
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
                        text = "ملخص الدخل والاستهلاك",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "تحليل كفاءة الإنفاق مقارنة بالدخل الكلي",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                CardAiChatButton(
                    onClick = {
                        val chartDataString = org.json.JSONObject().apply {
                            put("totalIncome", totalIncome)
                            put("totalExpenses", totalExpenses)
                            put("savings", savings)
                            put("spentRatio", spentRatio)
                        }.toString()
                        
                        val cardContext = CardAiContext(
                            cardId = "dashboard_overview",
                            cardTitle = "ملخص الدخل والاستهلاك",
                            cardType = CardAiContextType.DashboardOverview,
                            chartData = chartDataString,
                            periodStart = periodStart,
                            periodEnd = periodEnd,
                            tooltipContent = "يقيس هذا الكارت نسبة ما تستهلكه مصاريفك الإجمالية من دخلك المالي الكلي.\n\nالهدف المالي: يفضل إبقاء هذه النسبة دون الـ 80% دائماً لضمان توفير 20% على الأقل كمدخرات للطوارئ والمستقبل."
                        )
                        onAiChatClick(cardContext)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Circular Ring Chart
                Box(
                    modifier = Modifier.size(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = with(density) { 10.dp.toPx() }
                        val sizeMin = size.minDimension
                        val radius = (sizeMin - strokeWidth) / 2
                        val arcSize = Size(radius * 2, radius * 2)
                        val topLeft = Offset((size.width - radius * 2) / 2, (size.height - radius * 2) / 2)

                        // Draw background track
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth)
                        )

                        // Draw progress arc
                        drawArc(
                            color = indicatorColor,
                            startAngle = -90f,
                            sweepAngle = animatedRatio * 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(spentRatio * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = if (spentRatio > 1f) ExpenseRed else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "مستهلك",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = TextGray
                        )
                    }
                }

                // Summary details list in structured inner boxes
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).background(IncomeGreen, CircleShape))
                                Text("إجمالي الدخل", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(totalIncome),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = IncomeGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).background(ExpenseRed, CircleShape))
                                Text("إجمالي المصاريف", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(totalExpenses),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = ExpenseRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                                Text("صافي التوفير", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(savings),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (savings > 0) IncomeGreen else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Exceed Warning
            if (totalExpenses > totalIncome && totalIncome > 0) {
                val deficit = totalExpenses - totalIncome
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ExpenseRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(16.dp))
                        Text(
                            text = "تحذير: نفقاتك تتجاوز دخلك بـ ${FormatterUtils.formatCurrency(deficit)}. يرجى كبح الصرف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ExpenseRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

