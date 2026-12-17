package com.qdash.presentation.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.domain.model.*
import com.qdash.domain.repository.*
import com.qdash.domain.usecase.accounts.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

import com.qdash.core.preferences.PreferencesManager

@Immutable
data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val archivedAccounts: List<Account> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val deleteError: String? = null,
    val editingAccount: Account? = null,
    val showBalances: Boolean = true,
    val accountBalancesVisibility: Map<Long, Boolean> = emptyMap(),
    val netWorthDzd: Double = 0.0,
    val totalAmanaDzd: Double = 0.0,
    val foreignBalances: Map<String, Double> = emptyMap(),
    val usedParallelRates: Boolean = false
)

class AccountsViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesManager: PreferencesManager,
    private val deleteAccountUseCase: DeleteAccountUseCase,
    private val updateAccountsOrderUseCase: UpdateAccountsOrderUseCase,
    private val amanaRepository: AmanaRepository? = null,
    private val exchangeRateRepository: ExchangeRateRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState: StateFlow<AccountsUiState> = _uiState.asStateFlow()

    init {
        loadAccounts()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            loadAccounts()
            kotlinx.coroutines.delay(600)
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    fun toggleTotalBalanceVisibility() {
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

    private var loadJob: kotlinx.coroutines.Job? = null

    private fun loadAccounts() {
        loadJob?.cancel()
        if (_uiState.value.accounts.isEmpty() && _uiState.value.archivedAccounts.isEmpty()) {
            _uiState.update { it.copy(isLoading = true) }
        }
        loadJob = viewModelScope.launch {
            try {
                combine(
                    accountRepository.getAllAccounts(),
                    accountRepository.getArchivedAccounts(),
                    transactionRepository.getAllTransactions(),
                    categoryRepository.getAllCategories(),
                    amanaRepository?.getTotalAmanaAmount() ?: flowOf(0.0),
                    exchangeRateRepository?.getAllRatesFlow() ?: flowOf(emptyList<ExchangeRate>())
                ) { array ->
                    @Suppress("UNCHECKED_CAST")
                    val active = array[0] as List<Account>
                    @Suppress("UNCHECKED_CAST")
                    val archived = array[1] as List<Account>
                    @Suppress("UNCHECKED_CAST")
                    val txs = array[2] as List<Transaction>
                    @Suppress("UNCHECKED_CAST")
                    val cats = array[3] as List<Category>
                    val totalAmana = array[4] as Double
                    @Suppress("UNCHECKED_CAST")
                    val rates = array[5] as List<ExchangeRate>

                    val valuation = com.qdash.domain.usecase.currency.CurrencyValuationHelper.computeNetWorth(
                        accounts = active,
                        rates = rates,
                        totalAmanaDzd = totalAmana,
                        preferParallel = true
                    )

                    AccountsUiState(
                        accounts = active,
                        archivedAccounts = archived,
                        transactions = txs,
                        categories = cats,
                        showBalances = preferencesManager.showBalanceTotal,
                        accountBalancesVisibility = active.associate { it.id to preferencesManager.getShowBalanceAcc(it.id) },
                        netWorthDzd = valuation.netWorthDzd,
                        totalAmanaDzd = valuation.totalAmanaDzd,
                        foreignBalances = valuation.foreignBalances,
                        usedParallelRates = valuation.usedParallelRates,
                        isLoading = false
                    )
                }
                .flowOn(kotlinx.coroutines.Dispatchers.Default)
                .collect { newState ->
                    _uiState.update { prev ->
                        newState.copy(
                            error = prev.error,
                            deleteError = prev.deleteError,
                            editingAccount = prev.editingAccount,
                            isRefreshing = prev.isRefreshing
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

    fun addAccount(name: String, type: AccountType, balance: Double, color: String, icon: String) {
        viewModelScope.launch {
            val account = Account(
                name = name,
                type = type,
                balance = balance,
                color = color,
                icon = icon
            )
            accountRepository.insertAccount(account)
        }
    }

    fun editAccount(account: Account) {
        viewModelScope.launch {
            accountRepository.updateAccount(account)
            _uiState.update { it.copy(editingAccount = null) }
        }
    }

    fun deleteAccount(account: Account) {
        viewModelScope.launch {
            deleteAccountUseCase(account, confirmed = true).onFailure { error ->
                _uiState.update {
                    it.copy(deleteError = error.message ?: "خطأ أثناء حذف الحساب.")
                }
            }
        }
    }

    fun updateAccountsOrder(orderedAccounts: List<Account>) {
        viewModelScope.launch {
            updateAccountsOrderUseCase(orderedAccounts)
        }
    }

    fun archiveAccount(id: Long) {
        viewModelScope.launch {
            accountRepository.archiveAccount(id)
        }
    }

    fun unarchiveAccount(id: Long) {
        viewModelScope.launch {
            accountRepository.unarchiveAccount(id)
        }
    }

    fun setDefaultAccount(id: Long) {
        viewModelScope.launch {
            accountRepository.setDefaultAccount(id)
        }
    }

    fun setEditingAccount(account: Account?) {
        _uiState.update { it.copy(editingAccount = account) }
    }

    fun clearDeleteError() {
        _uiState.update { it.copy(deleteError = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun executeTransfer(fromAccountId: Long, toAccountId: Long, amount: Double, note: String?) {
        viewModelScope.launch {
            val transferTx = Transaction(
                amount = amount,
                type = TransactionType.TRANSFER,
                categoryId = 12L,
                accountId = fromAccountId,
                toAccountId = toAccountId,
                note = note ?: "تحويل بين الحسابات",
                date = System.currentTimeMillis()
            )
            transactionRepository.insertTransaction(transferTx)
        }
    }
}
