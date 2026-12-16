package com.qdash.presentation.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.domain.model.*
import com.qdash.domain.repository.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONArray
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Locale
import com.qdash.core.preferences.PreferencesManager

private const val HOME_AI_CACHE_TTL_MS = 24 * 60 * 60 * 1000L

@Immutable
data class ExpenseTrendPoint(val label: String, val amount: Double)

@Immutable
data class HomeUiState(
    val totalBalance: Double = 0.0,
    val totalAmana: Double = 0.0, // Sum of all amana amounts — deducted from net worth
    val monthlyIncome: Double = 0.0,
    val monthlyExpense: Double = 0.0,
    val incomeChangePercent: Double = 0.0,
    val expenseChangePercent: Double = 0.0,
    val accounts: List<Account> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val monthlySavingsTransfers: List<Transaction> = emptyList(),
    val safeToSpendInfo: HomeDashboardCalculator.SafeToSpendInfo? = null,
    val categories: List<Category> = emptyList(),
    val upcomingSubscriptions: List<Subscription> = emptyList(),
    val budgetUsagePercent: Float = 0f,
    val monthlyCategorySpending: Map<Long, Double> = emptyMap(),
    val chartPeriod: String = "WEEK", // "DAY", "WEEK", "MONTH", "YEAR"
    val expenseTrendData: List<ExpenseTrendPoint> = emptyList(),
    val pinnedTemplates: List<TransactionTemplate> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val showBalances: Boolean = true,
    val showWalletReminder: Boolean = false,
    val visibleSections: List<String> = emptyList(),
    val allSectionsOrder: List<String> = emptyList(),
    val sectionsVisibility: Map<String, Boolean> = emptyMap(),
    val accountBalancesVisibility: Map<Long, Boolean> = emptyMap(),
    val aiTimeSuggestion: ContextAwareSuggestion? = null,
    val proactiveInsights: List<String> = emptyList()
)

class HomeViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val incomeRepository: IncomeRepository,
    private val templateRepository: TransactionTemplateRepository,
    private val preferencesManager: PreferencesManager,
    private val aiRepository: com.qdash.domain.repository.AiRepository,
    private val amanaRepository: com.qdash.domain.repository.AmanaRepository,
    private val exchangeRateRepository: com.qdash.domain.repository.ExchangeRateRepository? = null
) : ViewModel() {

    private val initialOrder = preferencesManager.dashboardSectionsOrder.split(",").filter { it.isNotBlank() }

    private val _uiState = MutableStateFlow(
        HomeUiState(
            visibleSections = initialOrder.filter { preferencesManager.isSectionVisible(it) },
            allSectionsOrder = initialOrder,
            sectionsVisibility = initialOrder.associateWith { preferencesManager.isSectionVisible(it) },
            showBalances = preferencesManager.showBalanceTotal,
            showWalletReminder = preferencesManager.walletSetupSkipped && !preferencesManager.walletSetupReminderDismissed
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _chartPeriod = MutableStateFlow("WEEK")
    private var aiFetchJob: Job? = null

    private val dashboardConfigChangedTrigger = preferencesManager.dashboardConfigUpdates
        .onStart { emit(Unit) }

    private val dashboardFlow = combine(
        accountRepository.getAllAccounts(),
        _chartPeriod.flatMapLatest { period ->
            val startOfPreviousMonth = Calendar.getInstance().apply {
                add(Calendar.MONTH, -1)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val startDate = minOf(startOfPreviousMonth, calculateStartDateForPeriod(period))
            transactionRepository.getTransactionsByDateRange(startDate, Long.MAX_VALUE)
        },
        transactionRepository.getRecentTransactions(4),
        categoryRepository.getAllCategories(),
        subscriptionRepository.getAllSubscriptions(),
        templateRepository.getPinnedTemplates(),
        _chartPeriod,
        dashboardConfigChangedTrigger,
        amanaRepository.getTotalAmanaAmount(),
        exchangeRateRepository?.getAllRatesFlow() ?: flowOf(emptyList<com.qdash.domain.model.ExchangeRate>())
    ) { array ->
        val accounts = array[0] as List<Account>
        val transactions = array[1] as List<Transaction>
        val recentTransactions = array[2] as List<Transaction>
        val categories = array[3] as List<Category>
        val subscriptions = array[4] as List<Subscription>
        val pinnedTemplates = array[5] as List<TransactionTemplate>
        val period = array[6] as String
        // array[7] is dashboardConfigChangedTrigger (Unit)
        val totalAmana = array[8] as Double
        val exchangeRates = array[9] as List<com.qdash.domain.model.ExchangeRate>

        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            // Only active, non-archived accounts contribute to net worth (foreign currencies converted to DZD)
            val valuation = com.qdash.domain.usecase.currency.CurrencyValuationHelper.computeNetWorth(
                accounts = accounts,
                rates = exchangeRates,
                totalAmanaDzd = totalAmana,
                preferParallel = true
            )
            val totalBal = valuation.netWorthDzd
            val stats = HomeDashboardCalculator.computeMonthlyStats(transactions, categories)
            val trendPoints = HomeDashboardCalculator.computeTrendPoints(transactions, period)
            val monthlySavingsTransfers = HomeDashboardCalculator.computeMonthlySavingsTransfers(transactions, accounts)
            val safeToSpendInfo = HomeDashboardCalculator.computeSafeToSpend(
                monthlyIncome = stats.monthlyIncome,
                monthlyExpense = stats.monthlyExpense,
                netAvailableBalance = totalBal,
                subscriptions = subscriptions
            )

            val sectionsOrder = preferencesManager.dashboardSectionsOrder.split(",").filter { it.isNotBlank() }

            HomeUiState(
                totalBalance = totalBal,
                totalAmana = totalAmana,
                monthlyIncome = stats.monthlyIncome,
                monthlyExpense = stats.monthlyExpense,
                incomeChangePercent = stats.incomeChangePercent,
                expenseChangePercent = stats.expenseChangePercent,
                accounts = accounts,
                recentTransactions = recentTransactions,
                monthlySavingsTransfers = monthlySavingsTransfers,
                safeToSpendInfo = safeToSpendInfo,
                categories = categories,
                upcomingSubscriptions = subscriptions.filter { it.isActive }.sortedBy { it.nextBillingDate },
                budgetUsagePercent = stats.budgetUsagePercent,
                monthlyCategorySpending = stats.categoryMonthlySpent,
                chartPeriod = period,
                expenseTrendData = trendPoints,
                pinnedTemplates = pinnedTemplates,
                isLoading = false,
                showBalances = preferencesManager.showBalanceTotal,
                showWalletReminder = preferencesManager.walletSetupSkipped && !preferencesManager.walletSetupReminderDismissed,
                visibleSections = sectionsOrder.filter { preferencesManager.isSectionVisible(it) },
                allSectionsOrder = sectionsOrder,
                sectionsVisibility = sectionsOrder.associateWith { preferencesManager.isSectionVisible(it) },
                accountBalancesVisibility = accounts.associate { it.id to preferencesManager.getShowBalanceAcc(it.id) }
            )
        }
    }

    init {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                dashboardFlow.collect { state ->
                    _uiState.value = state.copy(
                        aiTimeSuggestion = _uiState.value.aiTimeSuggestion,
                        proactiveInsights = _uiState.value.proactiveInsights
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.localizedMessage) }
            }
        }
        processAutomaticSalaryAndRenewals()
        fetchAiInsightsAndSuggestions(forceRefresh = false)
    }

    private fun calculateStartDateForPeriod(period: String): Long {
        val cal = Calendar.getInstance()
        val startOfCurrentMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val chartStart = when (period) {
            "DAY" -> {
                cal.add(Calendar.HOUR_OF_DAY, -24)
                cal.timeInMillis
            }
            "WEEK" -> {
                cal.add(Calendar.DAY_OF_YEAR, -7)
                cal.timeInMillis
            }
            "MONTH" -> {
                cal.add(Calendar.DAY_OF_YEAR, -30)
                cal.timeInMillis
            }
            "YEAR" -> {
                cal.add(Calendar.MONTH, -12)
                cal.timeInMillis
            }
            else -> {
                cal.add(Calendar.DAY_OF_YEAR, -7)
                cal.timeInMillis
            }
        }
        return minOf(startOfCurrentMonth, chartStart)
    }

    fun setChartPeriod(period: String) {
        _chartPeriod.value = period
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val job = fetchAiInsightsAndSuggestions(forceRefresh = true)
            withTimeoutOrNull(20_000L) { job.join() }
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private fun currentTimeBucket(hour: Int): Int = when (hour) {
        in 6..11 -> 0
        in 12..16 -> 1
        in 17..21 -> 2
        else -> 3
    }

    private fun fetchAiInsightsAndSuggestions(forceRefresh: Boolean = false): Job {
        if (forceRefresh) {
            aiFetchJob?.cancel()
        } else if (aiFetchJob?.isActive == true) {
            return aiFetchJob!!
        }
        val job = viewModelScope.launch(Dispatchers.IO) {
            try {
                val cachedJson = preferencesManager.cachedHomeAiInsightJson
                val cachedTime = preferencesManager.cachedHomeAiInsightTime
                val cachedBucket = preferencesManager.cachedHomeAiSuggestionBucket
                val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val bucket = currentTimeBucket(currentHour)
                val (rawCachedSuggestion, cachedInsights) = HomeDashboardCalculator.parseCachedAiPayload(cachedJson)
                val validBucketSuggestion = rawCachedSuggestion.takeIf { cachedBucket == bucket }

                if (validBucketSuggestion != null || cachedInsights.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            aiTimeSuggestion = validBucketSuggestion,
                            proactiveInsights = cachedInsights.ifEmpty { it.proactiveInsights }
                        )
                    }
                } else if (rawCachedSuggestion != null) {
                    _uiState.update { it.copy(aiTimeSuggestion = null) }
                }

                val now = System.currentTimeMillis()
                val isInsightsCacheValid = !cachedJson.isNullOrBlank() &&
                    (now - cachedTime) in 0 until HOME_AI_CACHE_TTL_MS &&
                    cachedInsights.isNotEmpty()
                val isSuggestionCacheValid = isInsightsCacheValid &&
                    cachedBucket == bucket &&
                    rawCachedSuggestion != null

                if (!forceRefresh && isInsightsCacheValid && isSuggestionCacheValid) {
                    return@launch
                }

                val accounts = accountRepository.getAllAccounts().first()
                val categories = categoryRepository.getAllCategories().first()
                val recentTxs = transactionRepository.getRecentTransactions(20).first()
                if (accounts.isEmpty() && recentTxs.isEmpty() && !forceRefresh) {
                    return@launch
                }

                val exchangeRates = runCatching {
                    exchangeRateRepository?.getAllRatesFlow()?.first().orEmpty()
                }.getOrDefault(emptyList())
                val valuation = com.qdash.domain.usecase.currency.CurrencyValuationHelper.computeNetWorth(
                    accounts = accounts,
                    rates = exchangeRates,
                    totalAmanaDzd = 0.0,
                    preferParallel = true
                )

                val currentMonthStart = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val thisMonthTxs = transactionRepository.getTransactionsByDateRange(currentMonthStart, Long.MAX_VALUE).first()
                val thisMonthExpense = thisMonthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val thisMonthIncome = thisMonthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }

                val prompt = HomeAiPromptHelper.buildCombinedPrompt(
                    currentHour = currentHour,
                    grossAssetsDzd = valuation.grossAssetsDzd,
                    thisMonthIncome = thisMonthIncome,
                    thisMonthExpense = thisMonthExpense,
                    categories = categories,
                    recentTxs = recentTxs
                )

                val replyText = aiRepository.generateStructuredJson(prompt = prompt)
                val parsed = HomeAiPromptHelper.parseCombinedResponse(replyText) ?: return@launch
                val freshSuggestion = parsed.suggestion ?: validBucketSuggestion
                val freshInsights = parsed.insights.ifEmpty { cachedInsights }

                _uiState.update {
                    it.copy(
                        aiTimeSuggestion = freshSuggestion ?: it.aiTimeSuggestion,
                        proactiveInsights = freshInsights.ifEmpty { it.proactiveInsights }
                    )
                }

                if (freshSuggestion != null || freshInsights.isNotEmpty()) {
                    preferencesManager.cachedHomeAiInsightJson = HomeDashboardCalculator.serializeAiPayload(freshSuggestion, freshInsights)
                    preferencesManager.cachedHomeAiInsightTime = System.currentTimeMillis()
                    if (freshSuggestion != null) {
                        preferencesManager.cachedHomeAiSuggestionBucket = bucket
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent fallback to cached insights and local time-based suggestion card
            }
        }
        aiFetchJob = job
        return job
    }

    private fun processAutomaticSalaryAndRenewals() {
        viewModelScope.launch {
            try {
                // Process automatic salaries if day is reached
                incomeRepository.getActiveIncomeSources().firstOrNull()?.forEach { salary ->
                    val cal = Calendar.getInstance()
                    val currentDay = cal.get(Calendar.DAY_OF_MONTH)
                    val maxDayInCurrentMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val effectiveSalaryDay = minOf(salary.dayOfMonth.coerceAtLeast(1), maxDayInCurrentMonth)
                    
                    // If the current day matches or exceeds the configured dayOfMonth AND its nextExpectedDate is prior/now
                    if (salary.isActive && salary.type == "SALARY" && currentDay >= effectiveSalaryDay) {
                        val salaryExpectedCal = Calendar.getInstance().apply { timeInMillis = salary.nextExpectedDate }
                        val currentMonth = cal.get(Calendar.MONTH)
                        val currentYear = cal.get(Calendar.YEAR)
                        
                        if (salaryExpectedCal.get(Calendar.MONTH) == currentMonth && salaryExpectedCal.get(Calendar.YEAR) == currentYear) {
                            // Calculate current month start and end dates
                            val startOfMonth = Calendar.getInstance().apply {
                                set(Calendar.DAY_OF_MONTH, 1)
                                set(Calendar.HOUR_OF_DAY, 0)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            val endOfMonth = Calendar.getInstance().apply {
                                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                                set(Calendar.MILLISECOND, 999)
                            }.timeInMillis

                            // Check if we already inserted salary for this month by querying database directly
                            val alreadyInserted = transactionRepository.isTransactionAlreadyInserted(
                                type = TransactionType.INCOME,
                                note = "راتب تلقائي: ${salary.name}",
                                startDate = startOfMonth,
                                endDate = endOfMonth
                            )
                            
                            if (!alreadyInserted) {
                                // Find salary category
                                val categories = categoryRepository.getAllCategories().first()
                                val salaryCat = categories.firstOrNull { it.type == CategoryType.INCOME && it.name.contains("راتب") }
                                val catId = salaryCat?.id ?: 11L // Default or salary ID
                                
                                val transaction = Transaction(
                                    amount = salary.amount,
                                    type = TransactionType.INCOME,
                                    categoryId = catId,
                                    accountId = salary.accountId,
                                    note = "راتب تلقائي: ${salary.name}",
                                    date = System.currentTimeMillis()
                                )
                                
                                // Insert salary transaction
                                transactionRepository.insertTransaction(transaction)
                                
                                // Update salary nextExpectedDate forward by 1 month without day overflow
                                val nextMonthCal = Calendar.getInstance().apply {
                                    set(Calendar.DAY_OF_MONTH, 1)
                                    add(Calendar.MONTH, 1)
                                    val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                                    set(Calendar.DAY_OF_MONTH, minOf(salary.dayOfMonth.coerceAtLeast(1), maxDay))
                                }
                                incomeRepository.updateIncomeSource(salary.copy(nextExpectedDate = nextMonthCal.timeInMillis))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun toggleSubscription(subscription: Subscription, isActive: Boolean = !subscription.isActive) {
        viewModelScope.launch {
            subscriptionRepository.updateSubscription(subscription.copy(isActive = isActive))
        }
    }

    fun saveDashboardCustomization(order: List<String>, visibility: Map<String, Boolean>) {
        visibility.forEach { (section, isVisible) ->
            preferencesManager.setSectionVisible(section, isVisible)
        }
        preferencesManager.dashboardSectionsOrder = order.joinToString(",")
    }

    fun quickDeleteTransaction(id: Long) {
        viewModelScope.launch {
            transactionRepository.deleteTransactionById(id)
        }
    }

    fun toggleShowBalances() {
        val nextVal = !preferencesManager.showBalanceTotal
        preferencesManager.showBalanceTotal = nextVal
        _uiState.update { it.copy(showBalances = nextVal) }
    }

    fun toggleAccountBalanceVisibility(accountId: Long) {
        val nextVal = !preferencesManager.getShowBalanceAcc(accountId)
        preferencesManager.setShowBalanceAcc(accountId, nextVal)
        _uiState.update { state ->
            val updatedMap = state.accountBalancesVisibility.toMutableMap().apply {
                put(accountId, nextVal)
            }
            state.copy(accountBalancesVisibility = updatedMap)
        }
    }

    fun dismissWalletReminder() {
        preferencesManager.walletSetupReminderDismissed = true
        _uiState.update { it.copy(showWalletReminder = false) }
    }
}
