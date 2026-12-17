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


private const val DONUT_SMALL_SLICE_PERCENTAGE = 0.04f

@androidx.compose.runtime.Immutable
data class HierarchicalCategoryShare(
    val rootCategory: Category?,
    val rootShare: CategoryShare,
    val subcategoryShares: List<CategoryShare>,
    val directShare: CategoryShare?,
    val isExpandable: Boolean = subcategoryShares.isNotEmpty()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveDonutCard(
    shares: List<CategoryShare>,
    selectedCategory: CategoryShare?,
    onSelectedCategoryChange: (CategoryShare?) -> Unit,
    onAiChatClick: (CardAiContext) -> Unit,
    onCategoryLongClick: (CategoryShare) -> Unit,
    categories: List<Category> = emptyList(),
    periodStart: Long = 0L,
    periodEnd: Long = Long.MAX_VALUE
) {
    val Primary = MaterialTheme.colorScheme.primary
    var viewMode by remember { mutableStateOf(ChartViewMode.DONUT) }
    var showOtherBottomSheet by remember { mutableStateOf(false) }
    var isLegendExpanded by remember { mutableStateOf(false) }
    var expandedCategoryIds by remember { mutableStateOf(setOf<Long>()) }

    // Cache total amount
    val totalAmount = remember(shares) { shares.sumOf { it.amount } }

    // Group categories hierarchically into root categories and their subcategories
    val hierarchicalShares = remember(shares, categories, totalAmount) {
        if (shares.isEmpty()) return@remember emptyList<HierarchicalCategoryShare>()

        val rootCategories = categories.filter { it.parentId == null }
        val categoryMap = categories.associateBy { it.id }

        val rootGroups = mutableMapOf<Long, MutableList<CategoryShare>>()
        val directShares = mutableMapOf<Long, CategoryShare>()
        val unmappedShares = mutableListOf<CategoryShare>()

        shares.forEach { share ->
            val cat = categoryMap[share.categoryId]
            if (cat != null) {
                if (cat.parentId == null) {
                    directShares[cat.id] = share
                    if (!rootGroups.containsKey(cat.id)) {
                        rootGroups[cat.id] = mutableListOf()
                    }
                } else {
                    val parentId = cat.parentId
                    val parentCat = categoryMap[parentId]
                    if (parentCat != null) {
                        rootGroups.getOrPut(parentId) { mutableListOf() }.add(share)
                    } else {
                        unmappedShares.add(share)
                    }
                }
            } else {
                unmappedShares.add(share)
            }
        }

        val result = mutableListOf<HierarchicalCategoryShare>()

        rootCategories.forEach { rootCat ->
            val subShares = (rootGroups[rootCat.id] ?: emptyList()).sortedByDescending { it.amount }
            val direct = directShares[rootCat.id]
            val totalRootAmount = (direct?.amount ?: 0.0) + subShares.sumOf { it.amount }

            if (totalRootAmount > 0.0) {
                val totalPct = if (totalAmount > 0.0) (totalRootAmount / totalAmount).toFloat() else 0f
                val totalRootTxCount = (direct?.transactionCount ?: 0) + subShares.sumOf { it.transactionCount }
                val rootShare = CategoryShare(
                    categoryId = rootCat.id,
                    categoryName = rootCat.name,
                    amount = totalRootAmount,
                    percentage = totalPct,
                    color = rootCat.color,
                    transactionCount = totalRootTxCount
                )
                val directSpendingShare = if (subShares.isNotEmpty() && direct != null && direct.amount > 0.0) {
                    CategoryShare(
                        categoryId = rootCat.id,
                        categoryName = "${rootCat.name} (عام)",
                        amount = direct.amount,
                        percentage = direct.percentage,
                        color = rootCat.color,
                        transactionCount = direct.transactionCount,
                        directOnly = true
                    )
                } else null

                result.add(
                    HierarchicalCategoryShare(
                        rootCategory = rootCat,
                        rootShare = rootShare,
                        subcategoryShares = subShares,
                        directShare = directSpendingShare,
                        isExpandable = subShares.isNotEmpty()
                    )
                )
            }
        }

        unmappedShares.forEach { orphanShare ->
            val cat = categoryMap[orphanShare.categoryId]
            result.add(
                HierarchicalCategoryShare(
                    rootCategory = cat,
                    rootShare = orphanShare,
                    subcategoryShares = emptyList(),
                    directShare = null,
                    isExpandable = false
                )
            )
        }

        result.sortedByDescending { it.rootShare.amount }
    }

    val rootShares = remember(hierarchicalShares) {
        hierarchicalShares.map { it.rootShare }
    }

    val smallShares = remember(rootShares) { rootShares.filter { it.percentage < DONUT_SMALL_SLICE_PERCENTAGE } }
    val largeShares = remember(rootShares) { rootShares.filter { it.percentage >= DONUT_SMALL_SLICE_PERCENTAGE } }

    val chartShares = remember(rootShares, smallShares, largeShares) {
        if (smallShares.size > 1) {
            val totalSmallAmount = smallShares.sumOf { it.amount }
            val totalSmallPercentage = smallShares.sumOf { it.percentage.toDouble() }.toFloat()
            val otherShare = CategoryShare(
                categoryId = -99L,
                categoryName = "فئات أخرى",
                amount = totalSmallAmount,
                percentage = totalSmallPercentage,
                color = "#9CA3AF"
            )
            largeShares + otherShare
        } else {
            rootShares
        }
    }

    // Bouncy animated progresses mapped to each category share (keyed to keep Compose slot table stable)
    val animatedProgresses = chartShares.associate { share ->
        val isSelected = selectedCategory?.categoryName == share.categoryName ||
                selectedCategory?.categoryId == share.categoryId ||
                (share.categoryId == -99L && selectedCategory != null && smallShares.any { it.categoryId == selectedCategory.categoryId }) ||
                hierarchicalShares.any { h -> h.rootShare.categoryId == share.categoryId && h.subcategoryShares.any { it.categoryId == selectedCategory?.categoryId } }
        val animatedVal = key(share.categoryId, share.categoryName) {
            animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "anim_${share.categoryName}"
            ).value
        }
        share.categoryName to animatedVal
    }
    // Cache all share parsed colors once including synthetic and small shares and subcategories
    val parsedShareColors = remember(shares, rootShares, chartShares, categories) {
        val allShares = shares + rootShares + chartShares
        val map = allShares.associate { share ->
            share.categoryName to (try { Color(android.graphics.Color.parseColor(share.color)) } catch (e: Exception) { null })
        }.toMutableMap()
        categories.forEach { cat ->
            if (!map.containsKey(cat.name)) {
                map[cat.name] = try { Color(android.graphics.Color.parseColor(cat.color)) } catch (e: Exception) { null }
            }
        }
        map
    }
    // Cache bar chart gradients per root share
    val parsedBarBrushes = remember(rootShares) {
        rootShares.associate { share ->
            val c = try { Color(android.graphics.Color.parseColor(share.color)) } catch (e: Exception) { Color.Gray }
            share.categoryName to Brush.verticalGradient(colors = listOf(c, c.copy(alpha = 0.5f)))
        }
    }

    AppCard(
        modifier = Modifier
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "توزيع المصاريف حسب الفئة",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "تحليل وتوزيع النفقات تفصيلياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextGray
                        )
                    }
                    CardAiChatButton(
                        onClick = {
                            val chartDataString = org.json.JSONArray().apply {
                                shares.forEach {
                                    put(org.json.JSONObject().apply {
                                        put("category", it.categoryName)
                                        put("amount", it.amount)
                                        put("percentage", it.percentage)
                                    })
                                }
                            }.toString()
                            
                            val cardContext = CardAiContext(
                                cardId = "donut_chart",
                                cardTitle = "توزيع المصاريف حسب الفئة",
                                cardType = CardAiContextType.DonutChart,
                                chartData = chartDataString,
                                periodStart = periodStart,
                                periodEnd = periodEnd,
                                tooltipContent = "يقيس هذا المخطط النسبة المئوية لإجمالي نفقاتك الموزعة على مختلف الفئات المالية (كالأغذية، النقل، الفواتير، إلخ) خلال الفترة الزمنية المحددة.\n\nالفائدة: يساعدك على رصد الفئات الرئيسية الأكثر استهلاكاً لسيولتك النقدية لتتمكن من اتخاذ قرارات واعية بكبح الصرف في الجوانب الترفيهية وزيادة مدخراتك."
                            )
                            onAiChatClick(cardContext)
                        }
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                
                // Premium Segmented Control Switcher
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Bar chart button
                        val barBg by animateColorAsState(
                            targetValue = if (viewMode == ChartViewMode.BAR) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(220),
                            label = "barBg"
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

                        // Divider
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        )

                        // Donut chart button
                        val donutBg by animateColorAsState(
                            targetValue = if (viewMode == ChartViewMode.DONUT) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(220),
                            label = "donutBg"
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

            if (viewMode == ChartViewMode.DONUT) {
                val adjustedSweeps = remember(chartShares) {
                    val rawSweeps = chartShares.map { it.percentage * 360f }
                    val n = rawSweeps.size
                    if (n <= 1) return@remember rawSweeps
                    
                    val sweeps = rawSweeps.toFloatArray()
                    val minSweep = 25f // minimum sweep angle in degrees
                    
                    val isSmall = BooleanArray(n)
                    var smallCount = 0
                    var smallSum = 0f
                    for (i in 0 until n) {
                        if (sweeps[i] < minSweep) {
                            isSmall[i] = true
                            smallCount++
                            smallSum += sweeps[i]
                            sweeps[i] = minSweep
                        }
                    }
                    
                    if (smallCount > 0) {
                        val extraNeeded = (smallCount * minSweep) - smallSum
                        var largeSlicesSumBefore = 0f
                        for (i in 0 until n) {
                            if (!isSmall[i]) {
                                largeSlicesSumBefore += sweeps[i]
                            }
                        }
                        
                        if (largeSlicesSumBefore > 0f) {
                            for (i in 0 until n) {
                                if (!isSmall[i]) {
                                    val ratio = sweeps[i] / largeSlicesSumBefore
                                    sweeps[i] = (sweeps[i] - extraNeeded * ratio).coerceAtLeast(minSweep)
                                }
                            }
                        }
                    }
                    
                    val sum = sweeps.sum()
                    if (sum > 0f) {
                        for (i in 0 until n) {
                            sweeps[i] = (sweeps[i] / sum) * 360f
                        }
                    }
                    sweeps.toList()
                }

                // Donut Canvas — 240dp with premium visual layout and floating badge
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .pointerInput(chartShares, adjustedSweeps) {
                            // Custom gesture handler: tap fires IMMEDIATELY on UP (no 500ms delay),
                            // long press fires after 400ms. This avoids detectTapGestures' built-in
                            // delay that blocks onTap when onLongPress is also registered.
                            val longPressTimeoutMs = 400L
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downTime = System.currentTimeMillis()
                                val downOffset = down.position
                                var longPressTriggered = false

                                // Wait for UP or timeout
                                do {
                                    val elapsed = System.currentTimeMillis() - downTime
                                    if (!longPressTriggered && elapsed >= longPressTimeoutMs) {
                                        longPressTriggered = true
                                        // --- LONG PRESS LOGIC ---
                                        val centerX = size.width / 2f
                                        val centerY = size.height / 2f
                                        val dx = downOffset.x - centerX
                                        val dy = downOffset.y - centerY
                                        val distance = sqrt(dx * dx + dy * dy)
                                        val outerRadius = centerX
                                        val innerRadius = outerRadius - 44.dp.toPx()
                                        if (distance in innerRadius..outerRadius) {
                                            val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                            var chartAngle = (degrees + 90f + 360f) % 360f
                                            val minTouchDegrees = 18f
                                            var currentAngle = 0f
                                            var bestMatch: CategoryShare? = null
                                            var bestDistance = Float.MAX_VALUE
                                            chartShares.forEachIndexed { idx, share ->
                                                val sweep = adjustedSweeps[idx]
                                                val center = currentAngle + sweep / 2f
                                                if (chartAngle >= currentAngle && chartAngle < currentAngle + sweep) {
                                                    bestMatch = share
                                                }
                                                if (sweep < minTouchDegrees) {
                                                    val diff = kotlin.math.abs(chartAngle - center) % 360f
                                                    val dist = if (diff > 180f) 360f - diff else diff
                                                    if (dist <= minTouchDegrees / 2f && dist < bestDistance) {
                                                        bestMatch = share; bestDistance = dist
                                                    }
                                                }
                                                currentAngle += sweep
                                            }
                                            if (bestMatch != null) {
                                                if (bestMatch.categoryId == -99L) {
                                                    showOtherBottomSheet = true
                                                } else {
                                                    onCategoryLongClick(bestMatch)
                                                }
                                            }
                                        }
                                    }
                                    val event = withTimeoutOrNull(16) {
                                        awaitPointerEvent()
                                    } ?: continue
                                    val upPointer = event.changes.firstOrNull { it.changedToUp() }
                                    if (upPointer != null) {
                                        upPointer.consume()
                                        if (!longPressTriggered) {
                                            // --- TAP LOGIC (fires immediately) ---
                                            val centerX = size.width / 2f
                                            val centerY = size.height / 2f
                                            val dx = downOffset.x - centerX
                                            val dy = downOffset.y - centerY
                                            val distance = sqrt(dx * dx + dy * dy)
                                            val outerRadius = centerX
                                            val innerRadius = outerRadius - 44.dp.toPx()
                                            if (distance in innerRadius..outerRadius) {
                                                val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                                var chartAngle = (degrees + 90f + 360f) % 360f
                                                val minTouchDegrees = 18f
                                                var currentAngle = 0f
                                                var bestMatch: CategoryShare? = null
                                                var bestDistance = Float.MAX_VALUE
                                                chartShares.forEachIndexed { idx, share ->
                                                    val sweep = adjustedSweeps[idx]
                                                    val center = currentAngle + sweep / 2f
                                                    if (chartAngle >= currentAngle && chartAngle < currentAngle + sweep) {
                                                        bestMatch = share
                                                    }
                                                    if (sweep < minTouchDegrees) {
                                                        val diff = kotlin.math.abs(chartAngle - center) % 360f
                                                        val dist = if (diff > 180f) 360f - diff else diff
                                                        if (dist <= minTouchDegrees / 2f && dist < bestDistance) {
                                                            bestMatch = share; bestDistance = dist
                                                        }
                                                    }
                                                    currentAngle += sweep
                                                }
                                                if (bestMatch?.categoryId == -99L) {
                                                    showOtherBottomSheet = true
                                                } else if (bestMatch != null) {
                                                    // Toggle: tap selected -> deselect, tap other -> select & expand
                                                    val isAlreadySelected = selectedCategory?.categoryName == bestMatch.categoryName || selectedCategory?.categoryId == bestMatch.categoryId
                                                    val newSelection = if (isAlreadySelected) null else bestMatch
                                                    onSelectedCategoryChange(newSelection)
                                                    if (newSelection != null && hierarchicalShares.any { it.rootShare.categoryId == bestMatch.categoryId && it.isExpandable }) {
                                                        expandedCategoryIds = expandedCategoryIds + bestMatch.categoryId
                                                    }
                                                } else {
                                                    onSelectedCategoryChange(null)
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
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val themePrimaryColor = MaterialTheme.colorScheme.primary
                    
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val outerRadius = centerX - 12.dp.toPx() // leave padding for pop-out

                        var currentAngle = -90f
                        chartShares.forEachIndexed { index, share ->
                            val sweep = adjustedSweeps[index]
                            
                            val parseColor = parsedShareColors[share.categoryName] ?: themePrimaryColor
                            
                            val isSelected = selectedCategory?.categoryName == share.categoryName ||
                                    (share.categoryId == -99L && selectedCategory != null && smallShares.any { it.categoryId == selectedCategory.categoryId })
                            val isActive = selectedCategory == null || isSelected
                            
                            val progress = animatedProgresses[share.categoryName] ?: 0f
                            
                            val colorAlpha = if (isActive) 1f else 0.25f
                            // Smoothly animate stroke width from 32.dp to 40.dp
                            val strokeWidthVal = with(density) { (32.dp + (8.dp * progress)).toPx() }
                            
                            val shiftX = if (progress > 0f) {
                                val midAngle = currentAngle + sweep / 2f
                                val rad = Math.toRadians(midAngle.toDouble())
                                val popOutDist = with(density) { (6.dp * progress).toPx() }
                                (popOutDist * cos(rad)).toFloat()
                            } else 0f
                            
                            val shiftY = if (progress > 0f) {
                                val midAngle = currentAngle + sweep / 2f
                                val rad = Math.toRadians(midAngle.toDouble())
                                val popOutDist = with(density) { (6.dp * progress).toPx() }
                                (popOutDist * sin(rad)).toFloat()
                            } else 0f
                            
                            // The mid-radius of the arc
                            val r_outer = outerRadius
                            val r_mid = r_outer - strokeWidthVal / 2f
                            
                            // Calculate the cap angle in degrees
                            val capRadius = strokeWidthVal / 2f
                            val capAngle = if (r_mid > 0f) {
                                Math.toDegrees(asin((capRadius / r_mid).coerceIn(-1f, 1f).toDouble())).toFloat()
                            } else 0f
                            
                            val gap = if (chartShares.size > 1) 1.5f else 0f
                            val adjustedSweep = (sweep - gap).coerceAtLeast(0.5f)
                            
                            val maxCapAngle = adjustedSweep / 2f
                            val localCapAngle = capAngle.coerceAtMost(maxCapAngle)
                            
                            val drawStartAngle = currentAngle + gap / 2f + localCapAngle
                            val drawSweepAngle = (adjustedSweep - 2 * localCapAngle).coerceAtLeast(2f)
                            
                            val arcSize = Size(r_mid * 2, r_mid * 2)
                            val topLeftOffset = Offset(
                                centerX + shiftX - r_mid,
                                centerY + shiftY - r_mid
                            )
                            
                            drawArc(
                                color = parseColor.copy(alpha = colorAlpha),
                                startAngle = drawStartAngle,
                                sweepAngle = drawSweepAngle,
                                useCenter = false,
                                topLeft = topLeftOffset,
                                size = arcSize,
                                style = Stroke(width = strokeWidthVal, cap = StrokeCap.Round)
                            )
                            currentAngle += sweep
                        }
                    }

                    // Sleek Center Info Badge
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectedCategoryChange(null) }
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (selectedCategory != null) {
                            val cat = selectedCategory
                            
                            Text(
                                text = cat.categoryName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextGray,
                                    fontSize = 9.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(cat.amount),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                "إجمالي المصاريف",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextGray,
                                    fontSize = 9.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(totalAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    
                    // Category percentage labels drawn directly on top of the selected segment
                    var accumulatedAngle = 0f
                    chartShares.forEachIndexed { idx, share ->
                        val sweep = adjustedSweeps[idx]
                        val isSelected = selectedCategory?.categoryName == share.categoryName ||
                                (share.categoryId == -99L && selectedCategory != null && smallShares.any { it.categoryId == selectedCategory.categoryId })
                        
                        if (isSelected) {
                            val midAngle = -90f + accumulatedAngle + sweep / 2f
                            val rad = Math.toRadians(midAngle.toDouble())
                            
                            val progress = animatedProgresses[share.categoryName] ?: 0f
                            
                            val strokeWidthDp = 32.dp + 8.dp * progress
                            val radiusDp = 120.dp - 12.dp - strokeWidthDp / 2f
                            val popOutDistDp = 6.dp * progress
                            val finalRadiusDp = radiusDp + popOutDistDp
                            
                            val badgeOffsetX = (finalRadiusDp.value * cos(rad)).toFloat().dp
                            val badgeOffsetY = (finalRadiusDp.value * sin(rad)).toFloat().dp
                            
                            val parseColor = if (share.categoryId == -99L && selectedCategory != null) {
                                parsedShareColors[selectedCategory.categoryName] ?: Primary
                            } else {
                                parsedShareColors[share.categoryName] ?: Primary
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .absoluteOffset(x = badgeOffsetX, y = badgeOffsetY),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                    border = BorderStroke(1.5.dp, parseColor),
                                    shape = RoundedCornerShape(20.dp),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier.scale(0.95f + 0.05f * progress)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(parseColor, CircleShape)
                                        )
                                        Text(
                                            text = if (share.categoryId == -99L && selectedCategory != null) {
                                                "${selectedCategory.categoryName} \u2022 ${(selectedCategory.percentage * 100).toInt()}%"
                                            } else {
                                                "${share.categoryName} \u2022 ${(share.percentage * 100).toInt()}%"
                                            },
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        accumulatedAngle += sweep
                    }
                }
            } else {
                // Interactive Column Chart view mode
                DonutBarChartModeView(
                    rootShares = rootShares,
                    parsedShareColors = parsedShareColors,
                    parsedBarBrushes = parsedBarBrushes,
                    selectedCategory = selectedCategory,
                    onSelectedCategoryChange = onSelectedCategoryChange
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Hierarchical Accordion Category Legend (Long-press parent -> all transactions; Tap subcategory -> subcategory transactions)
            val legendHierarchicalShares = if (isLegendExpanded) hierarchicalShares else hierarchicalShares.take(5)
            com.qdash.presentation.analytics.components.ExpenseCategoryBreakdownList(
                hierarchicalShares = legendHierarchicalShares,
                categories = categories,
                parsedShareColors = parsedShareColors,
                selectedCategory = selectedCategory,
                expandedCategoryIds = expandedCategoryIds,
                onToggleExpand = { catId ->
                    expandedCategoryIds = if (expandedCategoryIds.contains(catId)) {
                        expandedCategoryIds - catId
                    } else {
                        expandedCategoryIds + catId
                    }
                },
                onSelectedCategoryChange = onSelectedCategoryChange,
                onOpenCategoryTransactions = onCategoryLongClick
            )
            
            if (hierarchicalShares.size > 5) {
                Spacer(modifier = Modifier.height(12.dp))
                AppButton(
                    onClick = { isLegendExpanded = !isLegendExpanded },
                    variant = ButtonVariant.BORDERED,
                    intent = ButtonIntent.PRIMARY,
                    shape = ShapeTokens.Lg,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        Icon(
                            imageVector = if (isLegendExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                ) {
                    Text(
                        text = if (isLegendExpanded) "عرض أقل" else "عرض المزيد (+${hierarchicalShares.size - 5} فئات رئيسية)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (showOtherBottomSheet && smallShares.isNotEmpty()) {
                OtherSmallCategoriesBottomSheet(
                    smallShares = smallShares,
                    parsedShareColors = parsedShareColors,
                    onDismiss = { showOtherBottomSheet = false },
                    onSelectAndInspect = { share ->
                        onSelectedCategoryChange(share)
                        showOtherBottomSheet = false
                        onCategoryLongClick(share)
                    }
                )
            }
        }
    }
}
