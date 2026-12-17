package com.qdash.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.presentation.home.components.*
import com.qdash.presentation.navigation.LocalBottomBarPadding
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import com.qdash.presentation.settings.components.DashboardCustomizationDialog
import com.qdash.domain.model.CategoryType
import androidx.compose.ui.text.font.FontWeight
import com.qdash.core.ui.components.SubscriptionItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddTransactionClick: () -> Unit,
    onViewAllTransactionsClick: () -> Unit,
    onViewAllIncomeClick: () -> Unit = {},
    onAccountClick: (Long) -> Unit,
    onSavingsClick: () -> Unit,
    onSubscriptionsClick: () -> Unit,
    onBudgetGoalsClick: () -> Unit,
    onAddExpenseClick: () -> Unit = {},
    onAddIncomeClick: () -> Unit = {},
    onTransferClick: () -> Unit = {},
    onAddDebtClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onDocumentSimulatorClick: () -> Unit = {},
    onCurrencyExchangeClick: () -> Unit = {},
    unreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing = uiState.isRefreshing
    val pullRefreshState = rememberPullToRefreshState()
    val navController = LocalNavController.current
    val bottomBarPadding = LocalBottomBarPadding.current

    var showBalanceDetails by remember { mutableStateOf(false) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    val showBalances = uiState.showBalances
    val shouldShowReminder = remember(uiState.showWalletReminder, uiState.accounts) {
        uiState.showWalletReminder && uiState.accounts.none { it.balance > 0.0 }
    }
    val accountsById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }
    val categoriesById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }
    val distinctSections = remember(uiState.visibleSections) { uiState.visibleSections.distinct() }
    val primaryBudgetCat = remember(uiState.categories) {
        uiState.categories.firstOrNull { it.type == CategoryType.EXPENSE && it.budgetLimit != null }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val blurRadiusState = androidx.compose.animation.core.animateDpAsState(
            targetValue = if (showBalanceDetails) 15.dp else 0.dp,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
            label = "blur"
        )

        // Stable lambda references — wrapped in remember so child composables
        // are not recomposed when HomeScreen recomposes for unrelated state changes.
        val onRefresh = remember(viewModel) { { viewModel.refresh() } }
        val onToggleShowBalances = remember(viewModel) { { viewModel.toggleShowBalances() } }
        val onDismissReminder = remember(viewModel) { { viewModel.dismissWalletReminder() } }
        val onToggleAccountBalance = remember(viewModel) { { id: Long -> viewModel.toggleAccountBalanceVisibility(id) } }
        val onPeriodSelected = remember(viewModel) { { period: String -> viewModel.setChartPeriod(period) } }

        Scaffold(
            modifier = modifier
                .fillMaxSize()
                // conditionalBlur: draw-phase RenderEffect on API 31+, no-op on API 24-30
                .conditionalBlur(blurRadiusState)
                .testTag("home_screen"),
            floatingActionButton = {} // Radial FAB is overlaid manually by the shell container
        ) { innerPadding ->

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = pullRefreshState,
                modifier = Modifier.fillMaxSize()
            ) {
                if (uiState.isLoading) {
                    com.qdash.ui.designsystem.components.home.HomeSkeleton(
                        modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                    )
                } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = bottomBarPadding + 24.dp)
                ) {

                    // ── Premium Top Card ──
                    item(key = "home_top_balance", contentType = "top_balance") {
                        PremiumTopBalanceCard(
                            totalBalance = uiState.totalBalance,
                            monthlyIncome = uiState.monthlyIncome,
                            monthlyExpense = uiState.monthlyExpense,
                            safeToSpendInfo = uiState.safeToSpendInfo,
                            unreadCount = unreadCount,
                            onNotificationClick = onNotificationClick,
                            onSearchClick = onSearchClick,
                            onAddTransactionClick = onAddTransactionClick,
                            onTransferClick = onTransferClick,
                            onAddIncomeClick = onAddIncomeClick,
                            onCardClick = { showBalanceDetails = true },
                            showBalances = showBalances,
                            onToggleShowBalances = onToggleShowBalances
                        )
                    }

                    // ── Setup Reminder (if needed) ──
                    if (shouldShowReminder) {
                        item(key = "home_wallet_reminder", contentType = "wallet_reminder") {
                            WalletSetupReminderCard(
                                onDismiss = onDismissReminder,
                                onSetupClick = { navController?.navigate(Screen.Accounts.route) }
                            )
                        }
                    }

                    // ── Customizable Dashboard Sections ──
                    distinctSections.forEach { section ->
                        when (section) {
                            "split_cards" -> {
                                item(key = "home_split_cards", contentType = "split_cards") {
                                    IncomeExpenseSplitCards(
                                        monthlyIncome = uiState.monthlyIncome,
                                        monthlyExpense = uiState.monthlyExpense,
                                        incomeChangePercent = uiState.incomeChangePercent,
                                        expenseChangePercent = uiState.expenseChangePercent,
                                        totalAmana = uiState.totalAmana,
                                        accounts = uiState.accounts,
                                        recentTransactions = uiState.recentTransactions,
                                        monthlySavingsTransfers = uiState.monthlySavingsTransfers,
                                        onIncomeShowAllClick = onViewAllIncomeClick,
                                        onExpenseShowAllClick = onViewAllTransactionsClick,
                                        showBalances = showBalances,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                            "context_templates" -> {
                                item(key = "home_context_templates", contentType = "context_templates") {
                                    ContextAwareTemplateCard(
                                        categories = uiState.categories,
                                        aiTimeSuggestion = uiState.aiTimeSuggestion,
                                        onSelectTemplate = { json ->
                                            navController?.navigate(Screen.AddTransaction.createRoute("EXPENSE", draft = json))
                                        }
                                    )
                                }
                                if (uiState.proactiveInsights.isNotEmpty()) {
                                    item(key = "home_ai_insights", contentType = "ai_insights") {
                                        AiProactiveInsightsSection(insights = uiState.proactiveInsights)
                                    }
                                }
                            }
                            "templates" -> {
                                if (uiState.pinnedTemplates.isNotEmpty()) {
                                    item(key = "home_pinned_templates", contentType = "pinned_templates") {
                                        PinnedTemplatesSection(
                                            pinnedTemplates = uiState.pinnedTemplates,
                                            onManageTemplatesClick = { navController?.navigate(Screen.Templates.route) },
                                            onTemplateSelect = { type, json ->
                                                navController?.navigate(Screen.AddTransaction.createRoute(type, draft = json))
                                            },
                                            showBalances = showBalances
                                        )
                                    }
                                }
                            }
                            "quick_actions" -> {
                                item(key = "home_quick_actions", contentType = "quick_actions") {
                                    QuickActionsSection(
                                        onAddTransactionClick = onAddTransactionClick,
                                        onViewAllTransactionsClick = onViewAllTransactionsClick,
                                        onSavingsClick = onSavingsClick,
                                        onSubscriptionsClick = onSubscriptionsClick,
                                        onDocumentSimulatorClick = onDocumentSimulatorClick,
                                        onAiAssistantClick = { navController?.navigate(Screen.AiChat.route) },
                                        onCurrencyExchangeClick = onCurrencyExchangeClick
                                    )
                                }
                            }
                            "accounts" -> {
                                item(key = "home_accounts", contentType = "accounts") {
                                    HomeAccountsSection(
                                        accounts = uiState.accounts,
                                        accountBalancesVisibility = uiState.accountBalancesVisibility,
                                        isLoading = uiState.isLoading,
                                        onToggleBalanceVisibility = onToggleAccountBalance,
                                        onAccountClick = onAccountClick
                                    )
                                }
                            }
                            "chart" -> {
                                item(key = "home_chart", contentType = "chart") {
                                    ExpenseAnalysisChartCard(
                                        expenseTrendData = uiState.expenseTrendData,
                                        chartPeriod = uiState.chartPeriod,
                                        isLoading = uiState.isLoading,
                                        onPeriodSelected = onPeriodSelected
                                    )
                                }
                            }
                            "budget" -> {
                                item(key = "home_budget", contentType = "budget") {
                                    val matchingSpent = if (primaryBudgetCat != null) {
                                        uiState.monthlyCategorySpending[primaryBudgetCat.id] ?: 0.0
                                    } else 0.0

                                    BudgetProgressSection(
                                        budgetCategory = primaryBudgetCat,
                                        spentAmount = matchingSpent,
                                        onBudgetGoalsClick = onBudgetGoalsClick
                                    )
                                }
                            }
                            "subscriptions" -> {
                                if (uiState.upcomingSubscriptions.isNotEmpty()) {
                                    item(key = "home_subscriptions", contentType = "subscriptions") {
                                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "تذكيرات الاشتراكات القادمة",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.Default.Notifications,
                                                    contentDescription = null,
                                                    tint = primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                uiState.upcomingSubscriptions.take(2).forEach { sub ->
                                                    val linkedAcc = accountsById[sub.accountId]?.name ?: "غير محدد"
                                                    SubscriptionItem(
                                                        subscription = sub,
                                                        onToggleActive = { active ->
                                                            viewModel.toggleSubscription(sub, active)
                                                        },
                                                        accountName = linkedAcc
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "recent_transactions" -> {
                                homeRecentTransactionsSection(
                                    recentTransactions = uiState.recentTransactions,
                                    categories = uiState.categories,
                                    accounts = uiState.accounts,
                                    categoriesById = categoriesById,
                                    accountsById = accountsById,
                                    isLoading = uiState.isLoading,
                                    onViewAllTransactionsClick = onViewAllTransactionsClick,
                                    primaryColor = primary,
                                    onTransactionClick = { tx ->
                                        navController?.navigate(Screen.AddTransaction.createRoute(tx.type.name, tx.id))
                                    }
                                )
                            }
                        }
                    }

                    // ── Customize Dashboard Sections Button ──
                    item(key = "home_customize_button", contentType = "customize_button") {
                        OutlinedButton(
                            onClick = { showCustomizeDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تخصيص ترتيب الصفحة الرئيسية",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

        if (showCustomizeDialog) {
            DashboardCustomizationDialog(
                initialSectionsOrder = uiState.allSectionsOrder,
                initialSectionsVisibility = uiState.sectionsVisibility,
                onDismiss = { showCustomizeDialog = false },
                onConfirm = { order, visibility ->
                    viewModel.saveDashboardCustomization(order, visibility)
                    showCustomizeDialog = false
                }
            )
        }

        // ── Available Balance Detailed Modal ──
        BalanceDetailsDialog(
            showBalanceDetails = showBalanceDetails,
            totalBalance = uiState.totalBalance,
            showBalances = showBalances,
            accounts = uiState.accounts,
            accountBalancesVisibility = uiState.accountBalancesVisibility,
            onToggleShowBalances = onToggleShowBalances,
            onToggleAccountBalanceVisibility = onToggleAccountBalance,
            onAccountClick = onAccountClick,
            onDismiss = { showBalanceDetails = false },
            primaryColor = primary,
            totalAmana = uiState.totalAmana
        )
    } // end root Box
}
