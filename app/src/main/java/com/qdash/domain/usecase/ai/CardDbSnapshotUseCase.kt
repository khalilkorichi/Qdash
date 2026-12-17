package com.qdash.domain.usecase.ai

import com.qdash.domain.model.CardDbSnapshot
import com.qdash.domain.model.CardAiContextType
import com.qdash.domain.repository.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class CardDbSnapshotUseCase(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val budgetGoalRepository: BudgetGoalRepository,
    private val savingRepository: SavingRepository,
    private val categoryRepository: CategoryRepository
) {
    suspend operator fun invoke(
        periodStart: Long,
        periodEnd: Long,
        cardType: CardAiContextType
    ): CardDbSnapshot = withContext(Dispatchers.IO) {
        coroutineScope {
            val txsDef = async {
                transactionRepository.getAllTransactions().first()
                    .filter { it.date in periodStart..periodEnd }
            }
            val accountsDef = async { accountRepository.getAllAccounts().first() }
            val budgetsDef = async { budgetGoalRepository.getAllBudgetGoals().first() }
            val savingsDef = async { savingRepository.getAllSavingGoals().first() }
            val categoriesDef = async { categoryRepository.getAllCategories().first() }

            CardDbSnapshot(
                transactions = txsDef.await(),
                accounts = accountsDef.await(),
                budgets = budgetsDef.await(),
                savings = savingsDef.await(),
                categories = categoriesDef.await()
            )
        }
    }
}
