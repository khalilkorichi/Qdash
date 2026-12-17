package com.qdash.presentation.transactions

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.*
import com.qdash.domain.repository.*
import com.qdash.domain.usecase.categorization.GetCategorySuggestionUseCase
import com.qdash.domain.usecase.categorization.LearnCategoryMappingUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import androidx.room.withTransaction
import com.qdash.domain.usecase.transaction.BulkEditTransactionsUseCase
import com.qdash.domain.usecase.transaction.BulkEditParams
import com.qdash.domain.usecase.transaction.FilterTransactionsUseCase
import com.qdash.domain.usecase.transaction.TransactionFilterParams

@Immutable
data class TransactionsUiState(
    val transactions: List<Transaction> = emptyList(),
    val filteredTransactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val isAmountWordsEnabled: Boolean = true,
    val smartCategorySortEnabled: Boolean = false,
    
    // Filters
    val searchQuery: String = "",
    val selectedType: TransactionType? = null,
    val selectedCategoryId: Long? = null,
    val selectedAccountId: Long? = null,
    
    // Smart Suggestions state
    val currentSuggestion: CategorySuggestion? = null,
    val suggestedCategory: Category? = null,
    val isSuggestingCategory: Boolean = false,
    
    val filterLargeOnly: Boolean = false,
    val filterBaridiMobOnly: Boolean = false,
    
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val saveCompleted: Boolean = false,
    val error: String? = null,

    // Advanced Filters
    val filterMinAmount: Double? = null,
    val filterStartDate: Long? = null,
    val filterEndDate: Long? = null,

    // Bulk actions
    val selectedTransactionIds: Set<Long> = emptySet(),
 
    // Budget goals
    val budgetGoals: List<BudgetGoal> = emptyList(),
 
    // Activity Calendar state
    val dailyAggregates: List<DailyFinancialAggregate> = emptyList(),
    val selectedCalendarDate: Long? = null,
    val selectedMetricMode: String = "COUNT", // "COUNT", "EXPENSE", "INCOME", "SCORE"
    val visibleMonth: Int = FormatterUtils.currentYearMonth().second,
    val visibleYear: Int = FormatterUtils.currentYearMonth().first
)

private data class FilterState(
    val query: String = "",
    val type: TransactionType? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val filterLargeOnly: Boolean = false,
    val filterBaridiMobOnly: Boolean = false,
    val filterMinAmount: Double? = null,
    val filterStartDate: Long? = null,
    val filterEndDate: Long? = null
)

private data class CalendarState(
    val selectedDate: Long?,
    val visibleMonth: Int,
    val visibleYear: Int,
    val metricMode: String
)

private data class CombinedTransactionsData(
    val transactions: List<Transaction>,
    val filteredTransactions: List<Transaction>,
    val categories: List<Category>,
    val accounts: List<Account>,
    val dailyAggregates: List<DailyFinancialAggregate>,
    val budgetGoals: List<BudgetGoal>,
    val calendarState: CalendarState,
    val filters: FilterState,
    val isAmountWordsEnabled: Boolean,
    val smartCategorySortEnabled: Boolean
)

class TransactionsViewModel(
    internal val transactionRepository: TransactionRepository,
    internal val accountRepository: AccountRepository,
    internal val categoryRepository: CategoryRepository,
    internal val incomeRepository: IncomeRepository,
    private val getCategorySuggestionUseCase: GetCategorySuggestionUseCase,
    internal val learnCategoryMappingUseCase: LearnCategoryMappingUseCase,
    internal val budgetGoalRepository: com.qdash.domain.repository.BudgetGoalRepository,
    internal val templateRepository: TransactionTemplateRepository,
    internal val preferencesManager: com.qdash.core.preferences.PreferencesManager,
    internal val bulkEditTransactionsUseCase: BulkEditTransactionsUseCase
) : ViewModel() {

    private val filterTransactionsUseCase = FilterTransactionsUseCase()

    private val initialYearMonth = FormatterUtils.currentYearMonth()

    internal val _uiState = MutableStateFlow(
        TransactionsUiState(
            isAmountWordsEnabled = runCatching { preferencesManager.amountWordsEnabled }.getOrDefault(true),
            smartCategorySortEnabled = runCatching { preferencesManager.smartCategorySortEnabled }.getOrDefault(false),
            visibleMonth = initialYearMonth.second,
            visibleYear = initialYearMonth.first
        )
    )
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    internal val _bulkEditEvent = MutableSharedFlow<BulkEditEvent>()
    val bulkEditEvent: SharedFlow<BulkEditEvent> = _bulkEditEvent.asSharedFlow()

    val selectedTotal: StateFlow<Double> = uiState
        .map { state ->
            val selectedIds = state.selectedTransactionIds
            if (selectedIds.isEmpty()) 0.0
            else state.transactions.sumOf { if (it.id in selectedIds) it.amount else 0.0 }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    fun consumeSaveCompleted() {
        _uiState.update { it.copy(saveCompleted = false) }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _selectedType = MutableStateFlow<TransactionType?>(null)
    private val _selectedCategoryId = MutableStateFlow<Long?>(null)
    private val _selectedAccountId = MutableStateFlow<Long?>(null)
    private val _filterLargeOnly = MutableStateFlow(false)
    private val _filterBaridiMobOnly = MutableStateFlow(false)
    private val _filterMinAmount = MutableStateFlow<Double?>(null)
    private val _filterStartDate = MutableStateFlow<Long?>(null)
    private val _filterEndDate = MutableStateFlow<Long?>(null)

    // Calendar state flows
    private val _selectedCalendarDate = MutableStateFlow<Long?>(null)
    private val _selectedMetricMode = MutableStateFlow("COUNT")
    private val _visibleMonth = MutableStateFlow(initialYearMonth.second)
    private val _visibleYear = MutableStateFlow(initialYearMonth.first)

    init {
        preloadFormEssentials()
        loadTransactions()
    }

    private fun getMonthRange(year: Int, month: Int): Pair<Long, Long> = FormatterUtils.monthBounds(year, month)

    @OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun loadTransactions() {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val baseFilterFlow = combine(
                    _searchQuery.debounce(300L).onStart { emit(_searchQuery.value) }.distinctUntilChanged(),
                    _selectedType,
                    _selectedCategoryId,
                    _selectedAccountId
                ) { query, type, catId, accId ->
                    FilterState(
                        query = query,
                        type = type,
                        categoryId = catId,
                        accountId = accId
                    )
                }

                val advancedFilterFlow = combine(
                    _filterLargeOnly,
                    _filterBaridiMobOnly,
                    _filterMinAmount,
                    _filterStartDate,
                    _filterEndDate
                ) { largeOnly, baridiOnly, minAmount, startDate, endDate ->
                    Triple(largeOnly, baridiOnly, Triple(minAmount, startDate, endDate))
                }

                val filtersFlow = combine(
                    baseFilterFlow,
                    advancedFilterFlow,
                    _selectedCalendarDate
                ) { base, adv, calDate ->
                    val (largeOnly, baridiOnly, extra) = adv
                    val (minAmount, startDate, endDate) = extra
                    Pair(
                        base.copy(
                            filterLargeOnly = largeOnly,
                            filterBaridiMobOnly = baridiOnly,
                            filterMinAmount = minAmount,
                            filterStartDate = startDate,
                            filterEndDate = endDate
                        ),
                        calDate
                    )
                }

                val calendarStateFlow = combine(
                    _selectedCalendarDate,
                    _visibleMonth,
                    _visibleYear,
                    _selectedMetricMode
                ) { selectedDate, visibleMonth, visibleYear, metricMode ->
                    CalendarState(selectedDate, visibleMonth, visibleYear, metricMode)
                }

                val coreDataFlow = combine(
                    transactionRepository.getAllTransactions(),
                    categoryRepository.getAllCategories(),
                    accountRepository.getAllAccounts()
                ) { txs, cats, accs ->
                    Triple(txs, cats, accs)
                }

                val aggregatesFlow = combine(_visibleYear, _visibleMonth) { year, month ->
                    getMonthRange(year, month)
                }.flatMapLatest { range ->
                    transactionRepository.getDailyFinancialAggregatesForRange(range.first, range.second)
                }

                val budgetsFlow = budgetGoalRepository.getActiveBudgetGoals()

                combine(
                    coreDataFlow,
                    filtersFlow,
                    calendarStateFlow,
                    aggregatesFlow,
                    budgetsFlow
                ) { coreData, filtersPair, calendarState, aggregates, budgets ->
                    val (txs, cats, accs) = coreData
                    val filters = filtersPair.first
                    val selectedDate = filtersPair.second

                    val filtered = filterTransactionsUseCase(
                        transactions = txs,
                        accounts = accs,
                        params = TransactionFilterParams(
                            query = filters.query,
                            type = filters.type,
                            categoryId = filters.categoryId,
                            accountId = filters.accountId,
                            filterLargeOnly = filters.filterLargeOnly,
                            filterBaridiMobOnly = filters.filterBaridiMobOnly,
                            filterMinAmount = filters.filterMinAmount,
                            filterStartDate = filters.filterStartDate,
                            filterEndDate = filters.filterEndDate,
                            selectedCalendarDate = selectedDate
                        )
                    )
                    
                    CombinedTransactionsData(
                        transactions = txs,
                        filteredTransactions = filtered,
                        categories = cats,
                        accounts = accs,
                        dailyAggregates = aggregates,
                        budgetGoals = budgets,
                        calendarState = calendarState,
                        filters = filters,
                        isAmountWordsEnabled = preferencesManager.amountWordsEnabled,
                        smartCategorySortEnabled = preferencesManager.smartCategorySortEnabled
                    )
                }
                .flowOn(kotlinx.coroutines.Dispatchers.Default)
                .collect { data ->
                    _uiState.update {
                        it.copy(
                            transactions = data.transactions,
                            filteredTransactions = data.filteredTransactions,
                            categories = data.categories,
                            accounts = data.accounts,
                            dailyAggregates = data.dailyAggregates,
                            budgetGoals = data.budgetGoals,
                            searchQuery = data.filters.query,
                            visibleMonth = data.calendarState.visibleMonth,
                            visibleYear = data.calendarState.visibleYear,
                            selectedCalendarDate = data.calendarState.selectedDate,
                            selectedMetricMode = data.calendarState.metricMode,
                            filterLargeOnly = data.filters.filterLargeOnly,
                            filterBaridiMobOnly = data.filters.filterBaridiMobOnly,
                            filterMinAmount = data.filters.filterMinAmount,
                            filterStartDate = data.filters.filterStartDate,
                            filterEndDate = data.filters.filterEndDate,
                            isAmountWordsEnabled = data.isAmountWordsEnabled,
                            smartCategorySortEnabled = data.smartCategorySortEnabled,
                            isLoading = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.localizedMessage) }
            }
        }
    }

    private var suggestionJob: kotlinx.coroutines.Job? = null
    private val keywordMatcher = com.qdash.data.categorization.KeywordMatcher()

    fun onNoteChanged(
        note: String,
        amount: Double?,
        accountId: Long?,
        forceAi: Boolean = false,
        transactionType: TransactionType? = null
    ) {
        suggestionJob?.cancel()
        if (note.trim().isEmpty() && !forceAi) {
            _uiState.update { it.copy(currentSuggestion = null, suggestedCategory = null, isSuggestingCategory = false) }
            return
        }
        suggestionJob = viewModelScope.launch {
            try {
                if (!forceAi) kotlinx.coroutines.delay(180L)
                val localResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    findLocalCategorySuggestion(note, _uiState.value, keywordMatcher, transactionType)
                }
                if (localResult != null && !forceAi) {
                    _uiState.update { it.copy(currentSuggestion = localResult.first, suggestedCategory = localResult.second, isSuggestingCategory = false) }
                    return@launch
                }
                if (!forceAi && note.trim().length < 3) {
                    _uiState.update { it.copy(currentSuggestion = null, suggestedCategory = null, isSuggestingCategory = false) }
                    return@launch
                }
                if (!forceAi) kotlinx.coroutines.delay(500L)
                _uiState.update { it.copy(isSuggestingCategory = true) }
                val suggestion = getCategorySuggestionUseCase(note, amount, accountId, transactionType?.name, forceAi)
                val matched = _uiState.value.categories.find {
                    it.id == suggestion.suggestedCategoryId && (transactionType == null || it.type.name == transactionType.name)
                }
                _uiState.update { it.copy(currentSuggestion = suggestion, suggestedCategory = matched, isSuggestingCategory = false) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isSuggestingCategory = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSuggestingCategory = false) }
            }
        }
    }

    fun acceptSuggestion(noteText: String, categoryId: Long) {
        learnMapping(noteText, categoryId)
    }

    fun learnMapping(noteText: String, categoryId: Long) {
        viewModelScope.launch {
            try {
                learnCategoryMappingUseCase(noteText, categoryId)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearSuggestion() {
        _uiState.update { it.copy(currentSuggestion = null, suggestedCategory = null) }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onTypeSelected(type: TransactionType?) {
        _uiState.update { it.copy(selectedType = type) }
        _selectedType.value = type
    }

    fun onCategorySelected(categoryId: Long?) {
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
        _selectedCategoryId.value = categoryId
    }

    fun onAccountSelected(accountId: Long?) {
        _uiState.update { it.copy(selectedAccountId = accountId) }
        _selectedAccountId.value = accountId
    }


    private var lastDeletedTransaction: Transaction? = null

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            lastDeletedTransaction = transaction
            transactionRepository.deleteTransaction(transaction)
        }
    }

    fun restoreLastDeletedTransaction() {
        val tx = lastDeletedTransaction ?: return
        viewModelScope.launch {
            val restoredTx = if (tx.type == TransactionType.TRANSFER) {
                val srcAcc = if (tx.isDebit) tx.accountId else (tx.toAccountId ?: tx.accountId)
                val dstAcc = if (tx.isDebit) tx.toAccountId else tx.accountId
                tx.copy(
                    id = 0L,
                    accountId = srcAcc,
                    toAccountId = dstAcc,
                    transferId = null,
                    isDebit = true
                )
            } else {
                tx.copy(id = 0L)
            }
            transactionRepository.insertTransaction(restoredTx)
            lastDeletedTransaction = null
        }
    }

    fun onCalendarDateSelected(timestamp: Long?) {
        _selectedCalendarDate.value = timestamp
    }

    fun onMetricModeChanged(mode: String) {
        _selectedMetricMode.value = mode
    }

    fun onCalendarMonthChanged(year: Int, month: Int) {
        _visibleYear.value = year
        _visibleMonth.value = month
        _selectedCalendarDate.value = null
    }

    fun toggleFilterLarge() {
        val newVal = !_uiState.value.filterLargeOnly
        _uiState.update { it.copy(filterLargeOnly = newVal) }
        _filterLargeOnly.value = newVal
    }

    fun toggleFilterBaridiMob() {
        val newVal = !_uiState.value.filterBaridiMobOnly
        _uiState.update { it.copy(filterBaridiMobOnly = newVal) }
        _filterBaridiMobOnly.value = newVal
    }


    fun setAdvancedFilters(minAmount: Double?, startDate: Long?, endDate: Long?) {
        val (validStart, validEnd) = if (startDate != null && endDate != null && startDate > endDate) {
            Pair(endDate, startDate)
        } else {
            Pair(startDate, endDate)
        }
        _filterMinAmount.value = minAmount
        _filterStartDate.value = validStart
        _filterEndDate.value = validEnd
    }

    fun clearAdvancedFilters() {
        _filterMinAmount.value = null
        _filterStartDate.value = null
        _filterEndDate.value = null
    }

    fun toggleTransactionSelection(id: Long) {
        _uiState.update { state ->
            val current = state.selectedTransactionIds
            val updated = if (current.contains(id)) current - id else current + id
            state.copy(selectedTransactionIds = updated)
        }
    }

    fun clearTransactionSelection() {
        _uiState.update { it.copy(selectedTransactionIds = emptySet()) }
    }

    fun selectAllTransactions() {
        _uiState.update { state ->
            val allIds = state.filteredTransactions.map { it.id }.toSet()
            state.copy(selectedTransactionIds = allIds)
        }
    }

}

sealed interface BulkEditEvent {
    data class Success(val count: Int) : BulkEditEvent
    data class Error(val error: String) : BulkEditEvent
}
