package com.qdash.data.ai

import com.qdash.data.local.dao.SalaryDistributionDao
import com.qdash.domain.model.InstallmentDebt
import com.qdash.domain.model.RegularDebt
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.ExchangeRateRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.currency.CurrencyValuationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Builds an accurate, bounded, multi-currency financial snapshot for the AI assistant.
 */
class AiDatabaseContextBuilder(
    private val salaryDistributionDao: SalaryDistributionDao,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetGoalRepository: BudgetGoalRepository,
    private val debtRepository: DebtRepository,
    private val exchangeRateRepository: ExchangeRateRepository? = null
) {
    suspend fun build(): String {
        return try {
            val allAccounts = accountRepository.getAllAccounts().first()
            val activeAccounts = allAccounts.filter { !it.isArchived }
            val categories = categoryRepository.getAllCategories().first()
            val allTransactions = transactionRepository.getAllTransactions().first()
            val budgetGoals = budgetGoalRepository.getAllBudgetGoals().first()
            val debts = debtRepository.getAllDebts().first()
            val exchangeRates = try {
                exchangeRateRepository?.getAllRatesFlow()?.first().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            val categoryMap = categories.associateBy { it.id }
            val accountMap = allAccounts.associateBy { it.id }

            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val dayNameFormat = SimpleDateFormat("EEEE", Locale.forLanguageTag("ar-DZ"))
            val nowDate = Date()
            val now = nowDate.time

            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val startOfMonth = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val thirtyDaysAgo = now - 30L * 24 * 60 * 60 * 1000

            val valuation = CurrencyValuationHelper.computeNetWorth(
                accounts = allAccounts,
                rates = exchangeRates,
                totalAmanaDzd = 0.0,
                preferParallel = true
            )

            val accountsStr = if (activeAccounts.isEmpty()) {
                "لا توجد حسابات مسجلة."
            } else {
                activeAccounts.joinToString("\n") { acc ->
                    val flags = buildList {
                        if (acc.isDefault) add("افتراضي")
                        if (!acc.isActive) add("مستبعد من الإجمالي")
                    }.joinToString("، ")
                    val suffix = if (flags.isNotEmpty()) " [$flags]" else ""
                    "- ${acc.name} (نوع: ${acc.type.name}, ID: ${acc.id}): الرصيد = ${acc.balance} ${acc.currency}$suffix"
                }
            }

            // Compute totals over ALL transactions in each window (never after .take(N))
            val todayExpense = allTransactions
                .filter { it.date >= startOfToday && it.type == TransactionType.EXPENSE }
                .sumOf { it.amount }
            val currentMonthTxs = allTransactions.filter { it.date >= startOfMonth }
            val monthIncome = currentMonthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
            val monthExpense = currentMonthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
            val last30Txs = allTransactions.filter { it.date >= thirtyDaysAgo }
            val income30 = last30Txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
            val expense30 = last30Txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

            val recentTransactions = allTransactions.sortedByDescending { it.date }.take(12)
            val recentTxStr = if (recentTransactions.isEmpty()) {
                "لا توجد معاملات مسجلة."
            } else {
                recentTransactions.joinToString("\n") { tx ->
                    val catName = categoryMap[tx.categoryId]?.name ?: "غير محدد"
                    val acc = accountMap[tx.accountId]
                    val accName = when {
                        acc == null -> "غير محدد"
                        acc.isArchived -> "${acc.name} [مؤرشف]"
                        else -> acc.name
                    }
                    val currency = acc?.currency ?: "DZD"
                    val notePart = if (!tx.note.isNullOrBlank()) " | ملاحظة: ${tx.note.take(80)}" else ""
                    "- #${tx.id} [${tx.type.name}] ${tx.amount} $currency | فئة: $catName | حساب: $accName | تاريخ: ${dateFormat.format(Date(tx.date))}$notePart"
                }
            }

            val categoriesStr = if (categories.isEmpty()) {
                "لا توجد فئات."
            } else {
                categories.joinToString("\n") { cat ->
                    val parentName = cat.parentId?.let { categoryMap[it]?.name }
                    val label = if (parentName != null) "$parentName > ${cat.name}" else cat.name
                    "- $label (${cat.type.name}, ID: ${cat.id})"
                }
            }

            val activeBudgets = budgetGoals.filter { it.isActive }
            val budgetStr = if (activeBudgets.isNotEmpty()) {
                activeBudgets.joinToString("\n") { bg ->
                    val catName = categoryMap[bg.linkedCategoryId]?.name ?: "عام"
                    "- ميزانية ${bg.title} ($catName): الحد = ${bg.amountLimit} دج | المُنفق = ${bg.spentAmount} دج"
                }
            } else "لا توجد ميزانيات نشطة."

            val activeDebts = debts.filter { !it.isClosed }
            val debtsStr = if (activeDebts.isNotEmpty()) {
                activeDebts.joinToString("\n") { d ->
                    when (d) {
                        is RegularDebt -> {
                            val due = d.dueDate?.let { dateFormat.format(Date(it)) } ?: "غير محدد"
                            "- دين عادي: ${d.title} (${d.creditorName}) | المتبقي = ${d.remainingAmount} دج من ${d.totalAmount} دج | الاستحقاق: $due"
                        }
                        is InstallmentDebt -> {
                            "- قرض مقسط: ${d.title} (${d.creditorName}) | المتبقي = ${d.remainingAmount} دج من ${d.totalAmount} دج | القسط = ${d.minimumPayment} دج | الفائدة = ${d.interestRate}%"
                        }
                    }
                }
            } else "لا توجد ديون نشطة."

            val distributionStr = buildDistributionSummary(categories)

            """
═══════════════════════════════════════
سياق قاعدة بيانات المستخدم — التاريخ الحالي: ${dayNameFormat.format(nowDate)} ${dateTimeFormat.format(nowDate)}
═══════════════════════════════════════

💰 إجمالي رصيد المحفظة النشطة (مقوّم بالدينار): ${valuation.grossAssetsDzd} DZD

📊 ملخص التدفقات المالية:
- مصاريف اليوم (${dateFormat.format(nowDate)}): $todayExpense دج
- الشهر الحالي: دخل = $monthIncome دج | مصاريف = $monthExpense دج | الصافي = ${monthIncome - monthExpense} دج
- آخر 30 يوماً: دخل = $income30 دج | مصاريف = $expense30 دج | الصافي = ${income30 - expense30} دج
- إجمالي عدد المعاملات المسجلة: ${allTransactions.size}

🏦 الحسابات المتوفرة وأرصدتها:
$accountsStr

🗂️ آخر 12 معاملة:
$recentTxStr

📑 الفئات المتوفرة:
$categoriesStr

🎯 الميزانيات النشطة:
$budgetStr

💳 الديون النشطة:
$debtsStr

✉️ الأظرف المالية (توزيع الراتب):
$distributionStr
═══════════════════════════════════════
            """.trimIndent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiHttpClient.logWarning("AiDbContext", "Failed to build DB context: ${e.message}")
            ""
        }
    }

    private suspend fun buildDistributionSummary(categories: List<com.qdash.domain.model.Category>): String {
        val distributions = salaryDistributionDao.getAllDistributionsOnce()
        if (distributions.isEmpty()) return "التوزيع التلقائي للراتب غير مهيأ."
        val dist = distributions.first()
        if (!dist.isEnabled) return "التوزيع التلقائي للراتب معطّل حالياً."
        val envelopes = salaryDistributionDao.getAllEnvelopesOnce().filter { it.distributionId == dist.id }
        if (envelopes.isEmpty()) return "لا توجد أظرف مهيأة."
        return envelopes.joinToString("\n") { env ->
            val linkedIds = env.linkedCategoryIds.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
            val linkedNames = categories.filter { it.id in linkedIds }.map { it.name }
            "- ظرف ${env.label} (${env.type}): ${env.percentage}% | المخصص = ${env.allocatedAmount} دج | المُنفق = ${env.spentAmount} دج | الفئات = [${linkedNames.joinToString(", ")}]"
        }
    }
}
