package com.qdash.presentation.home

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.*
import androidx.compose.ui.res.painterResource
import com.qdash.R
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Account
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.TransactionType
import com.qdash.ui.theme.*
import com.qdash.presentation.components.radialmenu.AddActionFabContainer
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.lifecycle.compose.collectAsStateWithLifecycle


// â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
//  PremiumTopBalanceCard â€” Edge-to-edge top wallet card
// â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

@Composable
fun PremiumTopBalanceCard(
    totalBalance: Double,
    monthlyIncome: Double,
    monthlyExpense: Double,
    unreadCount: Int,
    onNotificationClick: () -> Unit,
    onSearchClick: () -> Unit,
    onAddTransactionClick: () -> Unit,
    onTransferClick: () -> Unit,
    onAddIncomeClick: () -> Unit,
    onCardClick: () -> Unit,
    showBalances: Boolean,
    onToggleShowBalances: () -> Unit,
    modifier: Modifier = Modifier,
    safeToSpendInfo: HomeDashboardCalculator.SafeToSpendInfo? = null
) {
    val Primary = MaterialTheme.colorScheme.primary
    val appearance = com.qdash.ui.theme.LocalAppearanceConfig.current
    val isDark = com.qdash.ui.theme.LocalIsDarkTheme.current
    val navController = com.qdash.presentation.navigation.LocalNavController.current

    val gradient = remember(appearance, Primary, isDark) {
        Brush.verticalGradient(
            colors = com.qdash.ui.theme.deriveHeroGradient(appearance, Primary, isDark)
        )
    }

    val greetingSubtitle = remember(monthlyIncome, monthlyExpense) {
        when {
            monthlyIncome <= 0.0 && monthlyExpense <= 0.0 -> "ابدأ بتسجيل معاملاتك لمتابعة وضعك المالي"
            monthlyIncome > 0.0 && monthlyExpense > monthlyIncome -> "تنبيه: مصاريفك تجاوزت دخلك هذا الشهر"
            monthlyIncome > 0.0 && monthlyExpense >= monthlyIncome * 0.8 -> "اقتربت مصاريفك من سقف دخلك الشهري"
            monthlyIncome <= 0.0 && monthlyExpense > 0.0 -> "سجّل مصادر دخلك لحساب معدل ادخارك بدقة"
            else -> "تبدو ميزانيتك بأمان اليوم"
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCardClick() },
        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(top = 12.dp, bottom = 24.dp, start = 20.dp, end = 20.dp)
        ) {
            // Background decoration circles (glassmorphism look)
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 30.dp, y = (-10).dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-20).dp, y = 25.dp)
                    .background(Color.White.copy(alpha = 0.05f), CircleShape)
            )

            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Top row: App title + Search & Notifications
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = "Qdash Logo",
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "قداشّ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Search Button
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                                .clickable { onSearchClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "بحث",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Notification Button
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                                .clickable { onNotificationClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge(
                                            containerColor = ExpenseRed,
                                            contentColor = com.qdash.ui.theme.bestOnColor(ExpenseRed)
                                        ) {
                                            Text(
                                                text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "الإشعارات",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Greeting section (matches "Hello, James!" layout)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مرحباً بك 👋",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = greetingSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    // Avatar box (navigates to AccountManagement)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.15f))
                            .clickable {
                                navController?.navigate(com.qdash.presentation.navigation.Screen.AccountManagement.route)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Face,
                            contentDescription = "إدارة الحساب",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Wallet / Balance Label
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "الرصيد المتوفر (دج)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )

                    // Show/hide eye icon
                    AppCircleIconButton(
                        icon = if (showBalances) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = if (showBalances) "إخفاء الرصيد" else "إظهار الرصيد",
                        onClick = onToggleShowBalances,
                        size = 34.dp,
                        iconSize = 18.dp,
                        tint = Color.White.copy(alpha = 0.85f),
                        containerColor = Color.White.copy(alpha = 0.14f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Balance amount & savings rate badge row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val balanceText = remember(totalBalance, showBalances) {
                        if (showBalances) FormatterUtils.formatCurrency(totalBalance) else "•••• دج"
                    }
                    val balanceFontSize = remember(balanceText) {
                        val length = balanceText.length
                        when {
                            length > 18 -> 22.sp
                            length > 15 -> 26.sp
                            length > 12 -> 30.sp
                            else -> 36.sp
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = balanceText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = balanceFontSize,
                                letterSpacing = (-0.5).sp
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (showBalances) {
                            val colloquialText = remember(totalBalance) {
                                FormatterUtils.formatColloquialAlgerian(totalBalance)
                            }
                            if (colloquialText != null) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "أي ما يعادل: $colloquialText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }

                    // Percentage change / savings rate badge (matching image "+8.56%")
                    val savingsRatio = if (monthlyIncome > 0) ((monthlyIncome - monthlyExpense) / monthlyIncome).toFloat() else 0f
                    val savingsPercent = (savingsRatio * 100).toInt()
                    val badgeText = if (savingsPercent >= 0) "+$savingsPercent%" else "$savingsPercent%"
                    val lightSemantic = remember(appearance.semanticPalette) {
                        com.qdash.ui.theme.buildSemanticColors(appearance.semanticPalette, darkTheme = false)
                    }
                    val badgeColor = when {
                        savingsPercent > 0 -> lightSemantic.income
                        savingsPercent < 0 -> lightSemantic.expense
                        else -> if (com.qdash.ui.theme.contrastRatio(Primary, Color.White) >= 4.0f) Primary else ColorTokens.Primary
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color.White,
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Safe-to-Spend Daily Pill
                if (safeToSpendInfo != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    val pillAccent = if (safeToSpendInfo.isOverBudget) ExpenseRed else IncomeGreen
                    val dailyFormatted = if (showBalances) {
                        FormatterUtils.formatCurrency(safeToSpendInfo.dailyAmount)
                    } else {
                        "•••• دج"
                    }
                    val pillText = if (safeToSpendInfo.isOverBudget) {
                        "تجاوزت حد الدخل الشهري • باقي ${safeToSpendInfo.daysLeftInMonth} يوم"
                    } else {
                        "المتاح يومياً: $dailyFormatted • باقي ${safeToSpendInfo.daysLeftInMonth} يوم"
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, pillAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (safeToSpendInfo.isOverBudget) Icons.Default.WarningAmber else Icons.Default.AutoGraph,
                                contentDescription = "المتاح للإنفاق اليومي",
                                tint = pillAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Bottom actions row (matches image layout: Pill Add button + 3 circular buttons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // "Add +" button (wide pill button)
                    Button(
                        onClick = onAddTransactionClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(44.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "إضافة +",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    // Calendar button (navigates to financial plans)
                    AppCircleIconButton(
                        icon = Icons.Default.DateRange,
                        contentDescription = "الخطط المالية",
                        onClick = { navController?.navigate(com.qdash.presentation.navigation.Screen.FinancialPlans.route) },
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = Color.White,
                        containerColor = Color.White.copy(alpha = 0.15f)
                    )

                    // Currency Exchange button (navigates to exchange rates)
                    AppCircleIconButton(
                        icon = Icons.Default.CurrencyExchange,
                        contentDescription = "أسعار الصرف",
                        onClick = { navController?.navigate(com.qdash.presentation.navigation.Screen.CurrencyExchange.route) },
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = Color.White,
                        containerColor = Color.White.copy(alpha = 0.15f)
                    )

                    // Settings button (navigates to settings)
                    AppCircleIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "الإعدادات",
                        onClick = { navController?.navigate(com.qdash.presentation.navigation.Screen.Settings.route) },
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = Color.White,
                        containerColor = Color.White.copy(alpha = 0.15f)
                    )
                }
            }
        }
    }
}


