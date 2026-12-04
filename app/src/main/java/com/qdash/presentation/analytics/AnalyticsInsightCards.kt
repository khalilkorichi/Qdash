package com.qdash.presentation.analytics

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.ui.draw.rotate
import com.qdash.ui.designsystem.components.AppBottomSheet
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.EmptyStateView
import com.qdash.core.ui.components.FinTrackTopBar
import com.qdash.core.ui.components.UnifiedScreenHeader
import com.qdash.core.utils.FormatterUtils
import com.qdash.ui.theme.*
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import com.qdash.domain.model.Category
import com.qdash.presentation.transactions.CategoryIconView
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.asAndroidPath
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.geometry.Size
import kotlin.math.asin
import com.qdash.domain.model.CardAiContext
import com.qdash.domain.model.CardAiContextType


@Composable
fun EmergencyFundCard(
    uiState: com.qdash.presentation.analytics.AnalyticsUiState,
    onAiChatClick: (CardAiContext) -> Unit,
    modifier: Modifier = Modifier,
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    if (uiState.isDatabaseEmpty) return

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
            val (statusLabel, statusColor) = when (uiState.emergencyFundStatus) {
                "CRITICAL" -> "حرِج (أقل من شهر)" to ExpenseRed
                "ACCEPTABLE" -> "مقبول (1-3 أشهر)" to SavingsAmber
                "SAFE" -> "آمن (3-6 أشهر)" to IncomeGreen
                else -> "ممتاز (+6 أشهر)" to MaterialTheme.colorScheme.primary
            }

            // Inner Header/Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مؤشر صندوق الطوارئ والأمان المالي",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "قدرتك على الصمود المالي في حال انقطاع الدخل",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                CardAiChatButton(
                    onClick = {
                        val chartDataString = org.json.JSONObject().apply {
                            put("emergencyFundStatus", uiState.emergencyFundStatus)
                            put("currentSavings", uiState.totalSavingsAmount)
                            put("averageExpenses", uiState.averageMonthlyExpense)
                            put("monthsFunded", uiState.emergencyFundRunwayMonths)
                        }.toString()
                        
                        val cardContext = CardAiContext(
                            cardId = "emergency_fund",
                            cardTitle = "مؤشر صندوق الطوارئ والأمان المالي",
                            cardType = CardAiContextType.EmergencyFund,
                            chartData = chartDataString,
                            periodStart = periodStart,
                            periodEnd = periodEnd,
                            tooltipContent = "يقيس هذا المؤشر عدد الأشهر الافتراضية التي يمكنك العيش فيها معتمداً بالكامل على مدخراتك الحالية لتغطية متوسط نفقاتك الشهرية إذا انقطع دخلك فجأة.\n\nالفائدة: يوفر مقياساً حقيقياً لمدى أمانك المالي وصمودك أمام الأزمات المفاجئة (مثل فقدان العمل أو الطوارئ الصحية) دون الحاجة للاقتراض أو الديون."
                        )
                        onAiChatClick(cardContext)
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Large numeric representation
                Column(
                    modifier = Modifier.weight(1.2f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = FormatterUtils.convertNumerals("${String.format(java.util.Locale.US, "%.1f", uiState.emergencyFundRunwayMonths)} أشهر"),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 30.sp
                        ),
                        color = statusColor
                    )
                    Text(
                        text = "مدة تغطية الطوارئ",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(60.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                )

                // Details
                Column(
                    modifier = Modifier.weight(2f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("إجمالي المدخرات:", style = MaterialTheme.typography.labelSmall, color = TextGray)
                        Text(
                            text = FormatterUtils.formatCurrency(uiState.totalSavingsAmount),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("معدل المصاريف الشهري:", style = MaterialTheme.typography.labelSmall, color = TextGray)
                        Text(
                            text = FormatterUtils.formatCurrency(uiState.averageMonthlyExpense),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))

            val explanation = when (uiState.emergencyFundStatus) {
                "CRITICAL" -> "صندوق طوارئك الحالي ضعيف جداً ولا يغطي شهر واحد من المصاريف. ننصحك بتحويل مبالغ إضافية للتوفير في أقرب وقت لتفادي الأزمات المالية المفاجئة."
                "ACCEPTABLE" -> "مدخراتك مقبولة وتغطي جزءاً من احتياجاتك المؤقتة. يُنصح بالعمل على زيادة المدخرات لتصل إلى تغطية 3 أشهر على الأقل لتحقيق أمان أكبر."
                "SAFE" -> "تهانينا! وضعك المالي آمن جداً. تغطي مدخراتك نفقاتك لعدة أشهر في حال الطوارئ، وهو ما يمنحك راحة بال ممتازة للتعامل مع أي طارئ."
                else -> "وضعك المالي استثنائي وممتاز! لديك وفرة مالية وصندوق طوارئ صلب للغاية يغطي أكثر من 6 أشهر من حياتك دون دخل. أنت تسير بخطى ذهبية."
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = statusColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                )
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Right,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun SalaryCycleCard(
    uiState: com.qdash.presentation.analytics.AnalyticsUiState,
    onAiChatClick: (CardAiContext) -> Unit,
    modifier: Modifier = Modifier,
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    if (uiState.selectedPeriod != "MONTH" || uiState.spendingsByCategory.isEmpty()) return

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
            // Inner Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.hasSalarySource) "توقعات الإنفاق ودورة الراتب CCP" else "توقعات الإنفاق للشهر الحالي",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.hasSalarySource) "دورة الراتب: ${uiState.salaryCycleStartLabel} ← ${uiState.salaryCycleEndLabel}" 
                               else "الفترة: 1 إلى نهاية الشهر",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                CardAiChatButton(
                    onClick = {
                        val chartDataString = org.json.JSONObject().apply {
                            put("hasSalarySource", uiState.hasSalarySource)
                            put("salaryCycleStartLabel", uiState.salaryCycleStartLabel)
                            put("salaryCycleEndLabel", uiState.salaryCycleEndLabel)
                            put("projectedSpend", uiState.projectedEndMonthSpending)
                            put("referenceSalary", uiState.salaryAmount)
                            put("referenceBudget", uiState.referenceBudget)
                            put("daysRemaining", uiState.daysRemainingInCycle)
                        }.toString()
                        
                        val cardContext = CardAiContext(
                            cardId = "salary_cycle",
                            cardTitle = "توقعات الإنفاق ودورة الراتب",
                            cardType = CardAiContextType.SalaryCycle,
                            chartData = chartDataString,
                            periodStart = periodStart,
                            periodEnd = periodEnd,
                            tooltipContent = "يقيس هذا المؤشر سرعة وتقدم معدل إنفاقك اليومي الفعلي ومقارنته بالميزانية المحددة أو الراتب المرجعي على مدار أيام دورة الراتب المالي المتبقية.\n\nالفائدة: يتنبأ بإجمالي نفقاتك بنهاية الشهر الجاري ويحذرك مبكراً إذا كنت متجهاً لتجاوز الميزانية لتتمكن من ترشيد نفقاتك وتعديل سلوك الاستهلاك قبل فوات الأوان."
                        )
                        onAiChatClick(cardContext)
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (uiState.isProjectedToExceedBudget) ExpenseRed.copy(alpha = 0.12f) else IncomeGreen.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = if (uiState.isProjectedToExceedBudget) "تنبيه بالصرف" else "إنفاق مستقر",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (uiState.isProjectedToExceedBudget) ExpenseRed else IncomeGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Progress Bar and Info
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "تقدم الدورة الزمنية (${((uiState.salaryCyclePercentageElapsed) * 100).toInt()}% من الشهر)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                    Text(
                        text = "متبقي ${uiState.daysRemainingInCycle} يوم",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { uiState.salaryCyclePercentageElapsed },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))

            // Projections grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الإنفاق المتوقع",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = FormatterUtils.formatCurrency(uiState.projectedEndMonthSpending),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = if (uiState.isProjectedToExceedBudget) ExpenseRed else MaterialTheme.colorScheme.onSurface
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                )
                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.referenceBudget == uiState.salaryAmount) "ميزانية الراتب المرجعية" else "إجمالي الميزانيات المحددة",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (uiState.referenceBudget > 0) FormatterUtils.formatCurrency(uiState.referenceBudget) else "غير محددة",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Exceed Warning Banner
            if (uiState.isProjectedToExceedBudget && uiState.referenceBudget > 0) {
                val exceedAmount = uiState.projectedEndMonthSpending - uiState.referenceBudget
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ExpenseRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(ExpenseRed, CircleShape)
                        )
                        Text(
                            text = "بناءً على سرعة إنفاقك، ستتجاوز الميزانية بـ ${FormatterUtils.formatCurrency(exceedAmount)} بنهاية الشهر. حاول ترشيد نفقاتك الكبيرة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ExpenseRed,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeekendWeekdayCard(
    uiState: com.qdash.presentation.analytics.AnalyticsUiState,
    onAiChatClick: (CardAiContext) -> Unit,
    modifier: Modifier = Modifier,
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    if (!uiState.hasWeekendData || uiState.spendingsByCategory.isEmpty()) return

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
            val weekdayAvg = uiState.weekdayDailyAverage
            val weekendAvg = uiState.weekendDailyAverage
            val weekdayPercent = uiState.weekdayPercentage
            val weekendPercent = uiState.weekendPercentage

            // Inner Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تحليل الإنفاق: أيام العمل مقابل نهاية الأسبوع",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "توزيع النفقات بين أيام الأسبوع والجمعة/السبت بالجزائر",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
                CardAiChatButton(
                    onClick = {
                        val chartDataString = org.json.JSONObject().apply {
                            put("weekdayDailyAverage", weekdayAvg)
                            put("weekendDailyAverage", weekendAvg)
                            put("weekdayPercentage", weekdayPercent)
                            put("weekendPercentage", weekendPercent)
                            put("totalWeekdaySpend", uiState.weekdayExpensesSum)
                            put("totalWeekendSpend", uiState.weekendExpensesSum)
                        }.toString()
                        
                        val cardContext = CardAiContext(
                            cardId = "weekend_weekday",
                            cardTitle = "تحليل الإنفاق: أيام العمل مقابل نهاية الأسبوع",
                            cardType = CardAiContextType.WeekendWeekday,
                            chartData = chartDataString,
                            periodStart = periodStart,
                            periodEnd = periodEnd,
                            tooltipContent = "يقيس هذا التحليل متوسط حجم إنفاقك المالي في أيام الأسبوع العادية (من الأحد إلى الخميس) مقارنة بمتوسط إنفاقك في عطلة نهاية الأسبوع (الجمعة والسبت بالجزائر).\n\nالفائدة: يوضح لك سلوكك الترفيهي أو الاستهلاكي خلال العطلات، مما يساعدك على كبح المصاريف غير الضرورية أو المبالغ فيها خلال عطلة نهاية الأسبوع."
                        )
                        onAiChatClick(cardContext)
                    }
                )
            }

            // Ratio Bar Indicator
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "أيام العمل (${(weekdayPercent * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "عطلة نهاية الأسبوع (${(weekendPercent * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavingsAmber
                    )
                }

                // Dual progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(weekdayPercent.coerceAtLeast(0.01f))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(weekendPercent.coerceAtLeast(0.01f))
                                .background(SavingsAmber)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))

            // Info details row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("متوسط يوم العمل (الأحد - الخميس)", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = FormatterUtils.formatCurrency(weekdayAvg),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                )
                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text("متوسط يوم العطلة (الجمعة والسبت)", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = FormatterUtils.formatCurrency(weekendAvg),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Suggestion banner
            val ratioText = when {
                weekendAvg > weekdayAvg * 1.5 -> "إنفاقك في عطلة نهاية الأسبوع مرتفع جداً مقارنة بالأيام العادية. حاول رصد نفقات الترفيه والتسوق في عطلة نهاية الأسبوع لتقليل الهدر."
                weekendAvg > weekdayAvg -> "إنفاقك في العطلة أعلى بقليل من الأيام العادية. هذا طبيعي للترويح عن النفس، لكن احرص على البقاء ضمن حدود الميزانية."
                else -> "إنفاقك متوازن ومنضبط للغاية خلال العطلة مقارنة بأيام العمل. استمر في هذا الأداء المالي الرائع والمستقر."
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = ratioText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
                        textAlign = TextAlign.Right,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
