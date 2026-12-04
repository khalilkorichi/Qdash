package com.qdash.presentation.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Debt
import com.qdash.domain.model.SavingGoal
import com.qdash.domain.model.Subscription
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionTemplate
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.SavingRepository
import com.qdash.domain.repository.SubscriptionRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.repository.TransactionTemplateRepository
import com.qdash.presentation.search.components.accountTypeLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Immutable
data class SearchUiState(
    val query: String = "",
    val selectedFilters: Set<String> = emptySet(),
    val transactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val savingGoals: List<SavingGoal> = emptyList(),
    val templates: List<TransactionTemplate> = emptyList(),
    val matchedIncomeTotal: Double = 0.0,
    val matchedExpenseTotal: Double = 0.0,
    val isSearching: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val suggestedCategories: List<Category> = emptyList()
) {
    val hasAnyResult: Boolean
        get() = transactions.isNotEmpty() ||
            categories.isNotEmpty() ||
            accounts.isNotEmpty() ||
            debts.isNotEmpty() ||
            subscriptions.isNotEmpty() ||
            savingGoals.isNotEmpty() ||
            templates.isNotEmpty()
}

private data class RawSearchBundle(
    val transactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val savingGoals: List<SavingGoal> = emptyList(),
    val templates: List<TransactionTemplate> = emptyList()
)

private const val MAX_RECENT_SEARCHES = 8
private const val SEARCH_DEBOUNCE_MS = 300L
private val ENTITY_FILTERS = setOf("المعاملات", "الحسابات", "الفئات", "الديون", "الاشتراكات", "الأهداف", "القوالب")

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val transactionRepo: TransactionRepository,
    private val categoryRepo: CategoryRepository,
    private val accountRepo: AccountRepository,
    private val preferencesManager: com.qdash.core.preferences.PreferencesManager,
    private val debtRepo: DebtRepository? = null,
    private val subscriptionRepo: SubscriptionRepository? = null,
    private val savingRepo: SavingRepository? = null,
    private val templateRepo: TransactionTemplateRepository? = null
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _selectedFilters = MutableStateFlow<Set<String>>(emptySet())
    private val _isSearching = MutableStateFlow(false)
    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())

    private val _suggestedCategories = categoryRepo.getAllCategories()
        .map { list -> list.take(8) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    @Suppress("UNCHECKED_CAST")
    private val _searchResults = _query
        .debounce(SEARCH_DEBOUNCE_MS)
        .flatMapLatest { q ->
            if (q.isBlank()) {
                _isSearching.value = false
                flowOf(RawSearchBundle())
            } else {
                _isSearching.value = true
                val debtsFlow = debtRepo?.getAllDebts()?.map { list ->
                    list.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.creditorName.contains(q, ignoreCase = true) ||
                            it.notes.orEmpty().contains(q, ignoreCase = true)
                    }
                } ?: flowOf(emptyList<Debt>())

                val subsFlow = subscriptionRepo?.getAllSubscriptions()?.map { list ->
                    list.filter {
                        it.name.contains(q, ignoreCase = true) ||
                            it.billingCycle.contains(q, ignoreCase = true)
                    }
                } ?: flowOf(emptyList<Subscription>())

                val goalsFlow = savingRepo?.getAllSavingGoals()?.map { list ->
                    list.filter { !it.isArchived && it.name.contains(q, ignoreCase = true) }
                } ?: flowOf(emptyList<SavingGoal>())

                val templatesFlow = templateRepo?.getAllTemplates()?.map { list ->
                    list.filter {
                        it.name.contains(q, ignoreCase = true) ||
                            it.notes.orEmpty().contains(q, ignoreCase = true)
                    }
                } ?: flowOf(emptyList<TransactionTemplate>())

                combine(
                    transactionRepo.searchTransactions(q),
                    categoryRepo.searchCategories(q),
                    accountRepo.getAllAccounts().map { accounts ->
                        accounts.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                accountTypeLabel(it.type).contains(q, ignoreCase = true)
                        }
                    },
                    debtsFlow,
                    subsFlow,
                    goalsFlow,
                    templatesFlow
                ) { arr ->
                    _isSearching.value = false
                    RawSearchBundle(
                        transactions = arr[0] as List<Transaction>,
                        categories = arr[1] as List<Category>,
                        accounts = arr[2] as List<Account>,
                        debts = arr[3] as List<Debt>,
                        subscriptions = arr[4] as List<Subscription>,
                        savingGoals = arr[5] as List<SavingGoal>,
                        templates = arr[6] as List<TransactionTemplate>
                    )
                }.flowOn(kotlinx.coroutines.Dispatchers.Default)
            }
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        _searchResults,
        _isSearching,
        _recentSearches,
        _suggestedCategories,
        _selectedFilters
    ) { array ->
        val query = array[0] as String
        val bundle = array[1] as RawSearchBundle
        val searching = array[2] as Boolean
        val recents = array[3] as List<String>
        val suggestedCats = array[4] as List<Category>
        val filters = array[5] as Set<String>

        val hasEntityFilter = filters.any { it in ENTITY_FILTERS }
        val wantExpenses = "المصاريف" in filters
        val wantIncomes = "المداخيل" in filters
        val hasTypeFilter = wantExpenses || wantIncomes

        val filteredTransactions = if (!hasEntityFilter || "المعاملات" in filters) {
            if (hasTypeFilter) {
                bundle.transactions.filter { tx ->
                    (wantExpenses && tx.type == TransactionType.EXPENSE) ||
                        (wantIncomes && tx.type == TransactionType.INCOME)
                }
            } else {
                bundle.transactions
            }
        } else {
            emptyList()
        }

        val filteredAccounts = if ("الحسابات" in filters || (!hasEntityFilter && !hasTypeFilter)) {
            bundle.accounts
        } else {
            emptyList()
        }

        val filteredCategories = if (!hasEntityFilter || "الفئات" in filters) {
            if (hasTypeFilter) {
                bundle.categories.filter { cat ->
                    (wantExpenses && cat.type == CategoryType.EXPENSE) ||
                        (wantIncomes && cat.type == CategoryType.INCOME)
                }
            } else {
                bundle.categories
            }
        } else {
            emptyList()
        }

        val filteredDebts = if ("الديون" in filters || (!hasEntityFilter && !hasTypeFilter)) {
            bundle.debts
        } else {
            emptyList()
        }

        val filteredSubscriptions = if ("الاشتراكات" in filters || (!hasEntityFilter && !hasTypeFilter)) {
            bundle.subscriptions
        } else {
            emptyList()
        }

        val filteredGoals = if ("الأهداف" in filters || (!hasEntityFilter && !hasTypeFilter)) {
            bundle.savingGoals
        } else {
            emptyList()
        }

        val filteredTemplates = if ("القوالب" in filters || (!hasEntityFilter && !hasTypeFilter)) {
            bundle.templates
        } else {
            emptyList()
        }

        val matchedIncomeTotal = filteredTransactions
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amount }
        val matchedExpenseTotal = filteredTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amount }

        SearchUiState(
            query = query,
            selectedFilters = filters,
            transactions = filteredTransactions,
            categories = filteredCategories,
            accounts = filteredAccounts,
            debts = filteredDebts,
            subscriptions = filteredSubscriptions,
            savingGoals = filteredGoals,
            templates = filteredTemplates,
            matchedIncomeTotal = matchedIncomeTotal,
            matchedExpenseTotal = matchedExpenseTotal,
            isSearching = searching,
            recentSearches = recents,
            suggestedCategories = suggestedCats
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState()
    )

    init {
        loadRecentSearches()
    }

    fun toggleFilter(filter: String) {
        _selectedFilters.update { current ->
            if (filter in current) current - filter else current + filter
        }
    }

    fun clearFilters() {
        _selectedFilters.value = emptySet()
    }

    fun onQueryChange(query: String) {
        _query.value = query
        if (query.isBlank()) {
            _isSearching.value = false
        } else {
            _isSearching.value = true
        }
    }

    fun clearQuery() {
        _query.value = ""
        _isSearching.value = false
    }

    fun saveRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        val current = _recentSearches.value.toMutableList()
        current.remove(trimmed)
        current.add(0, trimmed)
        val updated = current.take(MAX_RECENT_SEARCHES)
        _recentSearches.value = updated

        viewModelScope.launch {
            preferencesManager.recentSearches = updated.joinToString("|||")
        }
    }

    fun loadRecentSearches() {
        viewModelScope.launch {
            val raw = preferencesManager.recentSearches
            _recentSearches.value = if (raw.isBlank()) {
                emptyList()
            } else {
                raw.split("|||").filter { it.isNotBlank() }
            }
        }
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filter { it != query }
        _recentSearches.value = updated
        viewModelScope.launch {
            preferencesManager.recentSearches = updated.joinToString("|||")
        }
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        viewModelScope.launch {
            preferencesManager.recentSearches = ""
        }
    }
}
