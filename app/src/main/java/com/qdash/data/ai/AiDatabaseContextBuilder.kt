package com.qdash.data.ai

import com.qdash.core.utils.AmountConversionEngine
import com.qdash.core.utils.FormatterUtils
import com.qdash.data.local.dao.SalaryDistributionDao
import com.qdash.data.local.entities.SalaryDistributionEntity
import com.qdash.data.local.entities.SalaryEnvelopeEntity
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.InstallmentDebt
import com.qdash.domain.model.RegularDebt
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.ExchangeRateRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.currency.CurrencyValuationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.PriorityQueue
import java.util.concurrent.ConcurrentHashMap

/**
 * Builds an accurate, token-efficient, multi-currency financial snapshot for the AI assistant.
 * Runs Room queries in parallel, aggregates transactions in a single pass, and caches the
 * rendered snapshot briefly to eliminate redundant DB reads on rapid follow-up turns.
 */
class AiDatabaseContextBuilder(
    private val salaryDistributionDao: SalaryDistributionDao,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetGoalRepository: BudgetGoalRepository,
    private val debtRepository: DebtRepository,
    private val exchangeRateRepository: ExchangeRateRepository? = null,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private data class CachedSnapshot(val text: String, val expiresAtMs: Long)

    private val snapshotCache = ConcurrentHashMap<Int, CachedSnapshot>()

    fun invalidate() {
        snapshotCache.clear()
    }

    suspend fun build(
        compact: Boolean = false,
        includeColloquialCentimes: Boolean = false
    ): String {
        val now = clockMs()
        val cacheKey = (if (compact) 1 else 0) or (if (includeColloquialCentimes) 2 else 0)
        val cached = snapshotCache[cacheKey]
        if (cached != null && now < cached.expiresAtMs) {
            return cached.text
        }
        return try {
            val snapshot = coroutineScope {
                val accountsDef = async { accountRepository.getAllAccounts().first() }
                val categoriesDef = async { categoryRepository.getAllCategories().first() }
                val transactionsDef = async { transactionRepository.getAllTransactions().first() }
                val budgetsDef = async { budgetGoalRepository.getAllBudgetGoals().first() }
                val debtsDef = async { debtRepository.getAllDebts().first() }
                val ratesDef = async {
                    try {
                        exchangeRateRepository?.getAllRatesFlow()?.first().orEmpty()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val distributionsDef = async { salaryDistributionDao.getAllDistributionsOnce() }
                val envelopesDef = async { salaryDistributionDao.getAllEnvelopesOnce() }

                val allAccounts = accountsDef.await()
                val categories = categoriesDef.await()
                val allTransactions = transactionsDef.await()
                val budgetGoals = budgetsDef.await()
                val debts = debtsDef.await()
                val exchangeRates = ratesDef.await()
                val distributions = distributionsDef.await()
                val envelopes = envelopesDef.await()

                renderSnapshot(
                    now = now,
                    compact = compact,
                    includeColloquialCentimes = includeColloquialCentimes,
                    allAccounts = allAccounts,
                    categories = categories,
                    allTransactions = allTransactions,
                    budgetGoals = budgetGoals,
                    debts = debts,
                    exchangeRates = exchangeRates,
                    distributions = distributions,
                    envelopes = envelopes
                )
            }
            if (snapshot.isNotEmpty()) {
                snapshotCache[cacheKey] = CachedSnapshot(snapshot, now + CACHE_TTL_MS)
            }
            snapshot
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiHttpClient.logWarning("AiDbContext", "Failed to build DB context: ${e.message}")
            ""
        }
    }

    private fun renderSnapshot(
        now: Long,
        compact: Boolean,
        includeColloquialCentimes: Boolean,
        allAccounts: List<com.qdash.domain.model.Account>,
        categories: List<Category>,
        allTransactions: List<Transaction>,
        budgetGoals: List<com.qdash.domain.model.BudgetGoal>,
        debts: List<com.qdash.domain.model.Debt>,
        exchangeRates: List<com.qdash.domain.model.ExchangeRate>,
        distributions: List<SalaryDistributionEntity>,
        envelopes: List<SalaryEnvelopeEntity>
    ): String {
        val activeAccounts = allAccounts.filter { !it.isArchived }
        val categoryMap = categories.associateBy { it.id }
        val accountMap = allAccounts.associateBy { it.id }

        val startOfToday = FormatterUtils.startOfDay(now)
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfToday
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val startOfMonth = cal.timeInMillis
        val thirtyDaysAgo = now - THIRTY_DAYS_MS
        val nowIsoDateTime = FormatterUtils.formatIsoDateTime(now, '-')
        val todayIso = nowIsoDateTime.substring(0, 10)
        val dayName = dayNameFormat.get()!!.format(Date(now))

        val valuation = CurrencyValuationHelper.computeNetWorth(
            accounts = allAccounts,
            rates = exchangeRates,
            totalAmanaDzd = 0.0,
            preferParallel = true
        )

        val accountsStr = if (activeAccounts.isEmpty()) {
            "لا توجد حسابات."
        } else {
            activeAccounts.joinToString("\n") { acc ->
                val flags = when {
                    acc.isDefault && !acc.isActive -> " [افتراضي، مستبعد]"
                    acc.isDefault -> " [افتراضي]"
                    !acc.isActive -> " [مستبعد]"
                    else -> ""
                }
                val isDzd = acc.currency.isBlank() || acc.currency.equals("DZD", ignoreCase = true) || acc.currency.equals("DA", ignoreCase = true) || acc.currency == "دج"
                val centimeHint = if (includeColloquialCentimes && isDzd) " (${colloquialHint(acc.balance)})" else ""
                "- ${acc.name} (${acc.type.name}, ID:${acc.id}): ${acc.balance} ${acc.currency}$centimeHint$flags"
            }
        }

        // Single-pass aggregation over ALL transactions + bounded min-heap for newest N
        val recentLimit = if (compact) COMPACT_RECENT_LIMIT else FULL_RECENT_LIMIT
        val newestHeap = PriorityQueue<Transaction>(recentLimit + 1, compareBy { it.date })
        var todayExpense = 0.0
        var monthIncome = 0.0
        var monthExpense = 0.0
        var income30 = 0.0
        var expense30 = 0.0

        for (tx in allTransactions) {
            val d = tx.date
            val amt = tx.amount
            when (tx.type) {
                TransactionType.EXPENSE -> {
                    if (d >= startOfToday) todayExpense += amt
                    if (d >= startOfMonth) monthExpense += amt
                    if (d >= thirtyDaysAgo) expense30 += amt
                }
                TransactionType.INCOME -> {
                    if (d >= startOfMonth) monthIncome += amt
                    if (d >= thirtyDaysAgo) income30 += amt
                }
                TransactionType.TRANSFER -> Unit
            }
            if (newestHeap.size < recentLimit) {
                newestHeap.offer(tx)
            } else if (d > newestHeap.peek()!!.date) {
                newestHeap.poll()
                newestHeap.offer(tx)
            }
        }

        val recentTransactions = newestHeap.sortedByDescending { it.date }
        val recentTxStr = if (recentTransactions.isEmpty()) {
            "لا توجد معاملات."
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
                val notePart = if (!tx.note.isNullOrBlank()) " | ${tx.note.take(60)}" else ""
                val txDate = FormatterUtils.formatIsoDateTime(tx.date, '-').substring(0, 10)
                "- #${tx.id} [${tx.type.name}] ${tx.amount} $currency | $catName | $accName | $txDate$notePart"
            }
        }

        val categoriesSection = if (compact) {
            "الفئات: محجوبة للاختصار (عددها ${categories.size}؛ استخدم get_categories عند الحاجة لمعرّفات الفئات)."
        } else {
            "الفئات المتوفرة:\n${formatCompactCategories(categories, categoryMap)}"
        }

        val activeBudgets = budgetGoals.filter { it.isActive }
        val budgetSection = if (activeBudgets.isNotEmpty()) {
            val lines = activeBudgets.joinToString("\n") { bg ->
                val catName = categoryMap[bg.linkedCategoryId]?.name ?: "عام"
                "- ${bg.title} ($catName): حد ${bg.amountLimit} دج | مُنفق ${bg.spentAmount} دج"
            }
            "\nالميزانيات النشطة:\n$lines"
        } else ""

        val activeDebts = debts.filter { !it.isClosed }
        val debtsSection = if (activeDebts.isNotEmpty()) {
            val lines = activeDebts.joinToString("\n") { d ->
                when (d) {
                    is RegularDebt -> {
                        val due = d.dueDate?.let { FormatterUtils.formatIsoDateTime(it, '-').substring(0, 10) } ?: "غير محدد"
                        "- دين: ${d.title} (${d.creditorName}) | متبقي ${d.remainingAmount}/${d.totalAmount} دج | استحقاق $due"
                    }
                    is InstallmentDebt -> {
                        "- قرض: ${d.title} (${d.creditorName}) | متبقي ${d.remainingAmount}/${d.totalAmount} دج | قسط ${d.minimumPayment} دج | فائدة ${d.interestRate}%"
                    }
                }
            }
            "\nالديون النشطة:\n$lines"
        } else ""

        val distributionSection = buildDistributionSummary(categories, distributions, envelopes)
            ?.let { "\nالأظرف المالية:\n$it" }
            .orEmpty()

        fun hint(amount: Double): String = if (includeColloquialCentimes) " (${colloquialHint(amount)})" else ""
        return buildString(if (compact) 760 else 1440) {
            append("سياق المحفظة — ").append(dayName).append(' ').append(nowIsoDateTime).append('\n')
            append("إجمالي الرصيد النشط: ").append(valuation.grossAssetsDzd).append(" DZD").append(hint(valuation.grossAssetsDzd)).append('\n')
            append("التدفقات: اليوم (").append(todayIso).append(") مصاريف=").append(todayExpense).append(" دج").append(hint(todayExpense))
            append(" | الشهر: دخل=").append(monthIncome).append(hint(monthIncome)).append(" مصاريف=").append(monthExpense).append(hint(monthExpense))
            append(" صافي=").append(monthIncome - monthExpense).append(" دج").append(hint(monthIncome - monthExpense))
            append(" | 30 يوم: دخل=").append(income30).append(" مصاريف=").append(expense30).append(" دج")
            append(" | عدد المعاملات: ").append(allTransactions.size).append("\n\n")
            append("الحسابات:\n").append(accountsStr).append("\n\n")
            append("آخر ").append(recentLimit).append(" معاملات:\n").append(recentTxStr).append("\n\n")
            append(categoriesSection)
            append(budgetSection)
            append(debtsSection)
            append(distributionSection)
        }
    }

    private fun formatCompactCategories(categories: List<Category>, categoryMap: Map<Long, Category>): String {
        if (categories.isEmpty()) return "لا توجد فئات."
        val expense = mutableListOf<String>()
        val income = mutableListOf<String>()
        for (cat in categories) {
            val parent = cat.parentId?.let { categoryMap[it]?.name }
            val entry = if (parent != null) "${cat.id}:$parent>${cat.name}" else "${cat.id}:${cat.name}"
            if (cat.type == CategoryType.INCOME) income.add(entry) else expense.add(entry)
        }
        return buildString {
            if (expense.isNotEmpty()) append("EXPENSE: ").append(expense.joinToString(", "))
            if (income.isNotEmpty()) {
                if (isNotEmpty()) append('\n')
                append("INCOME: ").append(income.joinToString(", "))
            }
        }
    }

    private fun buildDistributionSummary(
        categories: List<Category>,
        distributions: List<SalaryDistributionEntity>,
        allEnvelopes: List<SalaryEnvelopeEntity>
    ): String? {
        val dist = distributions.firstOrNull()?.takeIf { it.isEnabled } ?: return null
        val envelopes = allEnvelopes.filter { it.distributionId == dist.id }
        if (envelopes.isEmpty()) return null
        val catNamesById = categories.associate { it.id to it.name }
        return envelopes.joinToString("\n") { env ->
            val linkedNames = env.linkedCategoryIds.split(",")
                .mapNotNull { it.trim().toLongOrNull()?.let(catNamesById::get) }
            "- ${env.label} (${env.type}): ${env.percentage}% | مخصص ${env.allocatedAmount} | مُنفق ${env.spentAmount} دج | [${linkedNames.joinToString(", ")}]"
        }
    }

    private fun colloquialHint(amountDzd: Double): String {
        val words = AmountConversionEngine.getAlgerianColloquialWords(kotlin.math.abs(amountDzd))
        return if (amountDzd < 0.0 && words != "صفر سنتيم") "ناقص $words" else words
    }

    companion object {
        private const val CACHE_TTL_MS = 8_000L
        private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000
        private const val COMPACT_RECENT_LIMIT = 6
        private const val FULL_RECENT_LIMIT = 12

        private val dayNameFormat = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat =
                SimpleDateFormat("EEEE", Locale.forLanguageTag("ar-DZ"))
        }

        private val FULL_CONTEXT_KEYWORDS = listOf(
            "أضف", "اضف", "إضافة", "ضيف", "ضيفلي", "سجّل", "سجل", "قيّد", "قيد", "زيد", "زيدلي",
            "صرف", "صرفت", "أنفقت", "انفقت", "شريت", "اشتريت", "دفعت", "خلصت", "سلكت", "مديت", "عطيت",
            "خسرت", "قضيت", "فليكسيت", "حط ", "حطلي", "حطيت", "نحي ", "نحيلي", "نحيت", "جبدت", "سحبت", "خرجت", "بعت",
            "دخلت", "دخللي", "دخلولي", "دخلتلي", "جاتني", "وصلتني", "تخلصت", "خلصوني", "قبضت", "استلمت", "أودعت", "اودعت",
            "راتب", "شهرية", "رابال", "منحة", "بريم",
            "حوّل", "حول", "تحويل", "ابعث", "ابعت", "فيري", "عدّل", "عدل", "احذف", "حذف", "امسح", "مسح",
            "فئة", "فئات", "تصنيف", "ميزانية", "بقالة", "قضيان", "فواتير", "ديون", "أقساط", "اشتراك", "ادخار", "توفير",
            "add", "record", "category", "budget", "delete", "update", "transfer"
        )

        fun needsFullContext(prompt: String): Boolean {
            val lower = prompt.lowercase()
            return FULL_CONTEXT_KEYWORDS.any { lower.contains(it) }
        }
    }
}
