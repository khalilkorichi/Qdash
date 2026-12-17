package com.qdash.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.qdash.core.di.AppContainer
import com.qdash.presentation.ViewModelFactory
import com.qdash.presentation.accounts.AccountsScreen
import com.qdash.presentation.accounts.AccountsViewModel
import com.qdash.presentation.analytics.AnalyticsScreen
import com.qdash.presentation.analytics.AnalyticsViewModel
import com.qdash.presentation.analytics.CardAiChatViewModel
import com.qdash.presentation.home.HomeScreen
import com.qdash.presentation.home.HomeViewModel
import com.qdash.presentation.onboarding.OnboardingScreen
import com.qdash.presentation.savings.SavingsScreen
import com.qdash.presentation.savings.SavingsViewModel
import com.qdash.presentation.debt.DebtViewModel
import com.qdash.presentation.debt.DebtsScreen
import com.qdash.presentation.transfer.TransferViewModel
import com.qdash.presentation.transfer.TransferScreen
import com.qdash.presentation.export.ExportViewModel
import com.qdash.presentation.export.ExportScreen
import com.qdash.presentation.settings.SettingsScreen
import com.qdash.presentation.settings.SettingsViewModel
import com.qdash.presentation.settings.AccountManagementScreen
import com.qdash.presentation.settings.AccountManagementViewModel
import com.qdash.presentation.splash.SplashScreen
import com.qdash.presentation.subscriptions.SubscriptionsScreen
import com.qdash.presentation.subscriptions.SubscriptionsViewModel
import com.qdash.presentation.transactions.AddTransactionScreen
import com.qdash.presentation.transactions.TransactionsScreen
import com.qdash.presentation.transactions.IncomeHistoryScreen
import com.qdash.presentation.transactions.TransactionsViewModel
import com.qdash.presentation.notifications.NotificationsScreen
import com.qdash.presentation.notifications.NotificationsViewModel
import com.qdash.presentation.search.SearchScreen
import com.qdash.presentation.search.SearchViewModel
import com.qdash.presentation.categories.CategoriesScreen
import com.qdash.presentation.categories.CategoriesViewModel
import com.qdash.presentation.plans.FinancialPlansScreen
import com.qdash.presentation.plans.FinancialPlansViewModel
import com.qdash.presentation.templates.TemplatesViewModel
import com.qdash.presentation.templates.TemplatesScreen
import com.qdash.presentation.templates.CreateEditTemplateScreen
import com.qdash.presentation.simulator.DocumentSimulatorEntryScreen
import com.qdash.presentation.simulator.DocumentSimulatorScreen
import com.qdash.presentation.simulator.PostalProfilesScreen
import com.qdash.presentation.simulator.CreateEditPostalProfileScreen
import com.qdash.presentation.simulator.DocumentSimulatorViewModel
import com.qdash.presentation.simulator.DocumentType
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * All composable() navigation registrations for the app.
 * Extracted from MainActivity — exact same behavior.
 */
@Composable
internal fun FinTrackNavGraph(
    navController: NavHostController,
    factory: ViewModelFactory,
    container: AppContainer,
    sharedViewModelOwner: androidx.lifecycle.ViewModelStoreOwner,
    startDestination: String,
    updatesViewModel: com.qdash.presentation.update.UpdatesViewModel,
    scope: CoroutineScope,
    isFirstLaunch: Boolean,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        enterTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            if ((isBottomNavRoute(initial) && isBottomNavRoute(target)) || isLaunchRoute(initial)) {
                NavTransitions.fadeEnter
            } else {
                NavTransitions.pushEnterRtl
            }
        },
        exitTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            if ((isBottomNavRoute(initial) && isBottomNavRoute(target)) || isLaunchRoute(initial)) {
                NavTransitions.fadeExit
            } else {
                NavTransitions.pushExitRtl
            }
        },
        popEnterTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            if (isBottomNavRoute(initial) && isBottomNavRoute(target)) {
                NavTransitions.fadeEnter
            } else {
                NavTransitions.popEnterRtl
            }
        },
        popExitTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            if (isBottomNavRoute(initial) && isBottomNavRoute(target)) {
                NavTransitions.fadeExit
            } else {
                NavTransitions.popExitRtl
            }
        }
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                onSplashFinished = {
                    val target = if (isFirstLaunch) Screen.Onboarding.route else Screen.Home.route
                    navController.navigate(target) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Onboarding.route) {
            val onboardingViewModel: com.qdash.presentation.onboarding.OnboardingViewModel =
                viewModel(factory = factory)
            val context = androidx.compose.ui.platform.LocalContext.current
            OnboardingScreen(
                viewModel = onboardingViewModel,
                onFinished = {
                    scope.launch {
                        val welcomeNotification = com.qdash.domain.model.AppNotification(
                            id = 10001L,
                            title = context.getString(com.qdash.R.string.welcome_title),
                            message = context.getString(com.qdash.R.string.welcome_desc),
                            type = com.qdash.domain.model.NotificationType.TIP,
                            isRead = false,
                            timestamp = System.currentTimeMillis(),
                            deepLinkRoute = Screen.Home.route,
                            relatedEntityId = null
                        )
                        container.notificationRepository.insertNotification(welcomeNotification)
                        com.qdash.core.utils.SystemNotificationHelper.showNotification(
                            context = context,
                            appNotification = welcomeNotification
                        )
                    }
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Home.route) {
            val homeViewModel: HomeViewModel = viewModel(factory = factory)
            val unreadCountFlow = remember(container) {
                container.notificationRepository.getUnreadCount()
            }
            val unreadCount by unreadCountFlow.collectAsStateWithLifecycle(initialValue = 0)
            HomeScreen(
                viewModel = homeViewModel,
                unreadCount = unreadCount,
                onAddTransactionClick = {
                    navController.navigate(Screen.AddTransaction.createRoute("EXPENSE"))
                },
                onViewAllTransactionsClick = {
                    navController.navigate(Screen.Transactions.route)
                },
                onViewAllIncomeClick = {
                    navController.navigate(Screen.IncomeHistory.route)
                },
                onAccountClick = { accountId ->
                    navController.navigate(Screen.AccountDetails.createRoute(accountId))
                },
                onSavingsClick = {
                    navController.navigate(Screen.Savings.route)
                },
                onSubscriptionsClick = {
                    navController.navigate(Screen.Subscriptions.route)
                },
                onBudgetGoalsClick = {
                    navController.navigate(Screen.BudgetGoals.route)
                },
                onAddExpenseClick = {
                    navController.navigate(Screen.AddTransaction.createRoute("EXPENSE"))
                },
                onAddIncomeClick = {
                    navController.navigate(Screen.AddTransaction.createRoute("INCOME"))
                },
                onTransferClick = {
                    navController.navigate(Screen.Transfer.route)
                },
                onAddDebtClick = {
                    navController.navigate(Screen.Debts.route)
                },
                onNotificationClick = {
                    navController.navigate(Screen.Notifications.route)
                },
                onSearchClick = {
                    navController.navigate(Screen.Search.route)
                },
                onDocumentSimulatorClick = {
                    navController.navigate(Screen.DocumentSimulatorEntry.route)
                },
                onCurrencyExchangeClick = {
                    navController.navigate(Screen.CurrencyExchange.route)
                }
            )
        }

        composable(
            route = Screen.AddTransaction.route,
            arguments = listOf(
                androidx.navigation.navArgument("type") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = "EXPENSE"
                },
                androidx.navigation.navArgument("transactionId") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                androidx.navigation.navArgument("date") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                androidx.navigation.navArgument("draft") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val transactionType = backStackEntry.arguments?.getString("type") ?: "EXPENSE"
            val transactionId = backStackEntry.arguments?.getString("transactionId")?.toLongOrNull()
            val transactionDate = backStackEntry.arguments?.getString("date")?.toLongOrNull()
            val draftJson = backStackEntry.arguments?.getString("draft")
            val transactionsViewModel: TransactionsViewModel = viewModel(factory = factory)
            val addTransactionViewModel: com.qdash.presentation.transactions.AddTransactionViewModel = viewModel(factory = factory)
            AddTransactionScreen(
                viewModel = transactionsViewModel,
                addTxViewModel = addTransactionViewModel,
                initialType = transactionType,
                transactionId = transactionId,
                initialDate = transactionDate,
                draftJson = draftJson,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Transactions.route) {
            val transactionsViewModel: TransactionsViewModel = viewModel(factory = factory)
            TransactionsScreen(
                viewModel = transactionsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Accounts.route) {
            val accountsViewModel: AccountsViewModel = viewModel(factory = factory)
            AccountsScreen(
                viewModel = accountsViewModel,
                onBack = { navController.popBackStack() },
                onNavigateToAddAccount = { accountId ->
                    navController.navigate(Screen.AddEditAccount.createRoute(accountId))
                },
                onNavigateToAccountDetails = { accountId ->
                    navController.navigate(Screen.AccountDetails.createRoute(accountId))
                }
            )
        }

        composable(Screen.Analytics.route) {
            val analyticsViewModel: AnalyticsViewModel = viewModel(factory = factory)
            val cardAiChatViewModel: CardAiChatViewModel = viewModel(factory = factory)
            AnalyticsScreen(
                viewModel = analyticsViewModel,
                cardAiChatViewModel = cardAiChatViewModel
            )
        }

        composable(Screen.Settings.route) {
            val settingsViewModel: SettingsViewModel = viewModel(
                viewModelStoreOwner = sharedViewModelOwner,
                factory = factory
            )
            val backupViewModel: com.qdash.presentation.backup.BackupViewModel =
                viewModel(factory = factory)
            SettingsScreen(
                viewModel = settingsViewModel,
                backupViewModel = backupViewModel,
                onNavigateToBudgetGoals = { navController.navigate(Screen.BudgetGoals.route) },
                onNavigateToDebts = { navController.navigate(Screen.Debts.route) },
                onNavigateToTransfer = { navController.navigate(Screen.Transfer.route) },
                onNavigateToExport = { navController.navigate(Screen.Export.route) },
                onNavigateToCategories = { navController.navigate(Screen.Categories.route) },
                onNavigateToFinancialPlans = { navController.navigate(Screen.FinancialPlans.route) },
                onNavigateToSalary = { navController.navigate(Screen.Salary.route) },
                onNavigateToAccountManagement = { navController.navigate(Screen.AccountManagement.route) }
            )
        }

        composable(Screen.AccountManagement.route) {
            val accountViewModel: AccountManagementViewModel = viewModel(factory = factory)
            AccountManagementScreen(
                viewModel = accountViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.AddEditAccount.route,
            arguments = listOf(
                androidx.navigation.navArgument("accountId") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val accountIdStr = backStackEntry.arguments?.getString("accountId")
            val accountId = accountIdStr?.toLongOrNull()
            val addEditViewModel: com.qdash.presentation.accounts.AddEditAccountViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.accounts.AddEditAccountScreen(
                viewModel = addEditViewModel,
                accountId = accountId,
                onBack = { navController.popBackStack() },
                onNavigateToAccountDetails = { id ->
                    navController.navigate(Screen.AccountDetails.createRoute(id)) {
                        // Pop up to the details page, or avoid stacking duplicate edit-details-edit screens
                        popUpTo(Screen.Accounts.route) { inclusive = false }
                    }
                }
            )
        }

        composable(
            route = Screen.AccountDetails.route,
            arguments = listOf(
                androidx.navigation.navArgument("accountId") {
                    type = androidx.navigation.NavType.LongType
                }
            )
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getLong("accountId") ?: return@composable
            val detailsFactory = remember(accountId, container) {
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return com.qdash.presentation.accounts.AccountDetailsViewModel(
                            accountId = accountId,
                            accountRepository = container.accountRepository,
                            transactionRepository = container.transactionRepository,
                            amanaRepository = container.amanaRepository,
                            categoryRepository = container.categoryRepository
                        ) as T
                    }
                }
            }
            val detailsViewModel: com.qdash.presentation.accounts.AccountDetailsViewModel =
                viewModel(
                    key = "account_details_$accountId",
                    factory = detailsFactory
                )
            com.qdash.presentation.accounts.AccountDetailsScreen(
                viewModel = detailsViewModel,
                onBack = { navController.popBackStack() },
                onEditAccount = { id ->
                    navController.navigate(Screen.AddEditAccount.createRoute(id))
                },
                onEditTransaction = { type, transactionId ->
                    navController.navigate(Screen.AddTransaction.createRoute(type, transactionId))
                }
            )
        }


        composable(Screen.Savings.route) {
            val savingsViewModel: SavingsViewModel = viewModel(factory = factory)
            SavingsScreen(
                viewModel = savingsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Subscriptions.route) {
            val subscriptionsViewModel: SubscriptionsViewModel = viewModel(factory = factory)
            SubscriptionsScreen(
                viewModel = subscriptionsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Debts.route) {
            val debtViewModel: DebtViewModel = viewModel(factory = factory)
            DebtsScreen(
                viewModel = debtViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Transfer.route) {
            val transferViewModel: TransferViewModel = viewModel(factory = factory)
            TransferScreen(
                viewModel = transferViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Export.route) {
            val exportViewModel: ExportViewModel = viewModel(factory = factory)
            ExportScreen(
                viewModel = exportViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.BudgetGoals.route) {
            val budgetGoalsViewModel: com.qdash.presentation.budgetgoals.BudgetGoalsViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.budgetgoals.BudgetGoalsScreen(
                viewModel = budgetGoalsViewModel,
                onNavigateToAdd = { navController.navigate(Screen.AddBudgetGoal.route) },
                onNavigateToDetails = { id ->
                    navController.navigate(Screen.BudgetGoalDetails.createRoute(id))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Salary.route) {
            val salaryViewModel =
                viewModel<com.qdash.presentation.salary.SalaryViewModel>(factory = factory)
            com.qdash.presentation.salary.SalaryScreen(
                viewModel = salaryViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.AddBudgetGoal.route) {
            val budgetGoalsViewModel: com.qdash.presentation.budgetgoals.BudgetGoalsViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.budgetgoals.AddBudgetGoalScreen(
                viewModel = budgetGoalsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.BudgetGoalDetails.route,
            arguments = listOf(
                androidx.navigation.navArgument("budgetId") {
                    type = androidx.navigation.NavType.LongType
                }
            )
        ) { backStackEntry ->
            val budgetId = backStackEntry.arguments?.getLong("budgetId") ?: 0L
            val budgetGoalsViewModel: com.qdash.presentation.budgetgoals.BudgetGoalsViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.budgetgoals.BudgetGoalDetailsScreen(
                budgetId = budgetId,
                viewModel = budgetGoalsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Notifications.route) {
            val notificationsViewModel: NotificationsViewModel = viewModel(factory = factory)
            NotificationsScreen(
                viewModel = notificationsViewModel,
                onNavigateTo = { route ->
                    runCatching {
                        if (route == Screen.Home.route) {
                            val popped = navController.popBackStack(Screen.Home.route, inclusive = false)
                            if (!popped) {
                                navController.navigate(Screen.Home.route) { launchSingleTop = true }
                            }
                        } else {
                            navController.navigate(route) { launchSingleTop = true }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.AiChat.route) {
            val aiChatViewModel: com.qdash.presentation.ai.AiChatViewModel = viewModel(
                viewModelStoreOwner = sharedViewModelOwner,
                factory = factory
            )
            val initialMessage = navController.previousBackStackEntry
                ?.savedStateHandle
                ?.get<String>("ai_initial_message")
            com.qdash.presentation.ai.AiChatScreen(
                viewModel = aiChatViewModel,
                onBack = { navController.popBackStack() },
                onVoiceInput = { navController.navigate(Screen.AiVoice.route) },
                onNavigateToTransactions = { navController.navigate(Screen.Transactions.route) },
                initialMessage = initialMessage
            )
            LaunchedEffect(initialMessage) {
                if (!initialMessage.isNullOrBlank()) {
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.remove<String>("ai_initial_message")
                }
            }
        }

        composable(Screen.AiVoice.route) {
            val aiChatViewModel: com.qdash.presentation.ai.AiChatViewModel = viewModel(
                viewModelStoreOwner = sharedViewModelOwner,
                factory = factory
            )
            com.qdash.presentation.ai.AiVoiceInputScreen(
                viewModel = aiChatViewModel,
                onNavigateToChat = { initialText ->
                    if (initialText.isNotBlank()) {
                        aiChatViewModel.setInputText(initialText)
                    }
                    if (!navController.popBackStack(Screen.AiChat.route, false)) {
                        navController.navigate(Screen.AiChat.route) {
                            launchSingleTop = true
                        }
                    }
                },
                onClose = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Search.route) {
            val searchViewModel: SearchViewModel = viewModel(factory = factory)
            SearchScreen(
                viewModel = searchViewModel,
                onTransactionClick = { txId ->
                    navController.navigate(Screen.AddTransaction.createRoute("EXPENSE", transactionId = txId))
                },
                onAccountClick = { accId ->
                    navController.navigate(Screen.AccountDetails.createRoute(accId))
                },
                onCategoryClick = { _ ->
                    navController.navigate(Screen.Categories.route)
                },
                onDebtClick = { navController.navigate(Screen.Debts.route) },
                onSubscriptionClick = { navController.navigate(Screen.Subscriptions.route) },
                onSavingGoalClick = { navController.navigate(Screen.Savings.route) },
                onTemplateClick = { navController.navigate(Screen.Templates.route) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Categories.route) {
            val categoriesViewModel: CategoriesViewModel = viewModel(factory = factory)
            CategoriesScreen(
                viewModel = categoriesViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.FinancialPlans.route) {
            val financialPlansViewModel: FinancialPlansViewModel = viewModel(factory = factory)
            FinancialPlansScreen(
                viewModel = financialPlansViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.Templates.route) {
            val templatesViewModel: TemplatesViewModel = viewModel(factory = factory)
            TemplatesScreen(
                viewModel = templatesViewModel,
                onNavigateToCreate = { navController.navigate(Screen.CreateTemplate.route) },
                onNavigateToEdit = { id -> navController.navigate(Screen.EditTemplate.createRoute(id)) },
                onNavigateToPreFill = { json ->
                    navController.navigate(Screen.AddTransaction.createRoute("EXPENSE", draft = json))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.CreateTemplate.route) {
            val templatesViewModel: TemplatesViewModel = viewModel(factory = factory)
            CreateEditTemplateScreen(
                viewModel = templatesViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.EditTemplate.route,
            arguments = listOf(
                androidx.navigation.navArgument("templateId") {
                    type = androidx.navigation.NavType.LongType
                }
            )
        ) { backStackEntry ->
            val templateId = backStackEntry.arguments?.getLong("templateId") ?: 0L
            val templatesViewModel: TemplatesViewModel = viewModel(factory = factory)
            CreateEditTemplateScreen(
                viewModel = templatesViewModel,
                templateId = templateId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Backup.route) {
            val backupViewModel: com.qdash.presentation.backup.BackupViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.backup.BackupScreen(
                viewModel = backupViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.IncomeHistory.route) {
            val transactionsViewModel: TransactionsViewModel = viewModel(factory = factory)
            IncomeHistoryScreen(
                viewModel = transactionsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Updates.route) {
            com.qdash.presentation.update.UpdatesScreen(
                viewModel = updatesViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.DocumentSimulatorEntry.route) {
            val simulatorViewModel: DocumentSimulatorViewModel = viewModel(factory = factory)
            DocumentSimulatorEntryScreen(
                viewModel = simulatorViewModel,
                onSelectDocType = { docType ->
                    navController.navigate(Screen.DocumentSimulator.createRoute(docType.name))
                },
                onManageProfiles = {
                    navController.navigate(Screen.DocumentSimulator.createRoute("POSTAL_PROFILES"))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.DocumentSimulator.route,
            arguments = listOf(
                androidx.navigation.navArgument("docType") {
                    type = androidx.navigation.NavType.StringType
                }
            )
        ) { backStackEntry ->
            val simulatorViewModel: DocumentSimulatorViewModel = viewModel(factory = factory)
            val docTypeArg = backStackEntry.arguments?.getString("docType") ?: "CHEQUE"
            val initialTab = when (docTypeArg) {
                "SFP01" -> com.qdash.presentation.simulator.components.SimulatorBottomTab.CHEQUE_SECOURS
                "POSTAL_PROFILES" -> com.qdash.presentation.simulator.components.SimulatorBottomTab.POSTAL_PROFILES
                else -> com.qdash.presentation.simulator.components.SimulatorBottomTab.CHEQUE
            }
            LaunchedEffect(docTypeArg) {
                when (docTypeArg) {
                    "CHEQUE" -> simulatorViewModel.selectDocumentType(DocumentType.CHEQUE)
                    "SFP01" -> simulatorViewModel.selectDocumentType(DocumentType.SFP01)
                }
            }
            DocumentSimulatorScreen(
                viewModel = simulatorViewModel,
                initialTab = initialTab,
                onAddProfile = {
                    navController.navigate(Screen.CreateEditPostalProfile.createRoute())
                },
                onEditProfile = { id ->
                    navController.navigate(Screen.CreateEditPostalProfile.createRoute(id))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.PostalProfiles.route) {
            val simulatorViewModel: DocumentSimulatorViewModel = viewModel(factory = factory)
            PostalProfilesScreen(
                viewModel = simulatorViewModel,
                onAddProfile = {
                    navController.navigate(Screen.CreateEditPostalProfile.createRoute())
                },
                onEditProfile = { id ->
                    navController.navigate(Screen.CreateEditPostalProfile.createRoute(id))
                },
                onSelectDocType = { docType ->
                    navController.navigate(Screen.DocumentSimulator.createRoute(docType.name)) {
                        popUpTo(Screen.DocumentSimulatorEntry.route) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.CreateEditPostalProfile.route,
            arguments = listOf(
                androidx.navigation.navArgument("profileId") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val profileIdStr = backStackEntry.arguments?.getString("profileId")
            val profileId = profileIdStr?.toLongOrNull()
            val simulatorViewModel: DocumentSimulatorViewModel = viewModel(factory = factory)
            CreateEditPostalProfileScreen(
                viewModel = simulatorViewModel,
                profileId = profileId,
                onBack = { navController.popBackStack() }
            )
        }

        // ── Currency Exchange ───────────────────────────────────────────────
        composable(Screen.CurrencyExchange.route) {
            val currencyViewModel: com.qdash.presentation.currency.CurrencyExchangeViewModel =
                viewModel(factory = factory)
            com.qdash.presentation.currency.CurrencyExchangeScreen(
                viewModel = currencyViewModel,
                onBackClick = { navController.popBackStack() }
            )
        }
    }
}

private fun isBottomNavRoute(route: String?): Boolean {
    if (route == null) return false
    val base = route.substringBefore("?").substringBefore("/")
    return base == "home" || base == "analytics" || base == "accounts" || base == "settings"
}

private fun isLaunchRoute(route: String?): Boolean {
    if (route == null) return false
    val base = route.substringBefore("?").substringBefore("/")
    return base == "splash" || base == "onboarding"
}
