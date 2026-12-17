package com.qdash.presentation.home

import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.ContextAwareSuggestion
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionKind
import com.qdash.domain.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure stateless helper for dashboard metric calculations.
 * Extracted from HomeViewModel to keep it under the SIZE-001 500-line threshold.
 * All functions are pure — no coroutines, no repositories, no side effects.
 */
object HomeDashboardCalculator {

    private val arabicLocale = Locale("ar")
    private val weekFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("EEE", arabicLocale)
    }
    private val monthFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd", arabicLocale)
    }
    private val yearFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM", arabicLocale)
    }
    private val dayFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", arabicLocale)
    }

    private fun formatLocal(tl: ThreadLocal<SimpleDateFormat>, millis: Long): String {
        val fmt = tl.get()!!
        val tz = TimeZone.getDefault()
        if (fmt.timeZone.id != tz.id) fmt.timeZone = tz
        return fmt.format(Date(millis))
    }

    @androidx.compose.runtime.Immutable
    data class MonthlyStats(
        val monthlyIncome: Double,
        val monthlyExpense: Double,
        val incomeChangePercent: Double,
        val expenseChangePercent: Double,
        val budgetUsagePercent: Float,
        val categoryMonthlySpent: Map<Long, Double> = emptyMap()
    )

    @androidx.compose.runtime.Immutable
    data class SafeToSpendInfo(
        val dailyAmount: Double,
        val daysLeftInMonth: Int,
        val upcomingBillsThisMonth: Double,
        val isOverBudget: Boolean
    )

    /**
     * Computes all current-month transfers directed to active savings accounts.
     */
    fun computeMonthlySavingsTransfers(
        transactions: List<Transaction>,
        accounts: List<com.qdash.domain.model.Account>
    ): List<Transaction> {
        val savingsAccountIds = HashSet<Long>()
        for (acc in accounts) {
            if (acc.isActive && !acc.isArchived && acc.type == com.qdash.domain.model.AccountType.SAVINGS) {
                savingsAccountIds.add(acc.id)
            }
        }
        if (savingsAccountIds.isEmpty()) return emptyList()

        val (currentYear, currentMonth) = FormatterUtils.currentYearMonth()
        val (currentMonthStart, currentMonthEnd) = FormatterUtils.monthBounds(currentYear, currentMonth)

        return transactions
            .filter { tx ->
                tx.type == TransactionType.TRANSFER &&
                    tx.toAccountId in savingsAccountIds &&
                    tx.date in currentMonthStart..currentMonthEnd
            }
            .sortedByDescending { it.date }
    }

    /**
     * Computes daily safe-to-spend budget for the remaining days of the current month,
     * accounting for upcoming active subscriptions due before month end.
     */
    fun computeSafeToSpend(
        monthlyIncome: Double,
        monthlyExpense: Double,
        netAvailableBalance: Double,
        subscriptions: List<com.qdash.domain.model.Subscription>,
        nowMillis: Long = System.currentTimeMillis()
    ): SafeToSpendInfo? {
        if (monthlyIncome <= 0.0 && netAvailableBalance <= 0.0) return null

        val cal = FormatterUtils.borrowCalendar()
        cal.timeInMillis = nowMillis
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val totalDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val daysLeft = (totalDaysInMonth - today + 1).coerceAtLeast(1)

        cal.set(Calendar.DAY_OF_MONTH, totalDaysInMonth)
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999)
        val monthEnd = cal.timeInMillis

        val upcomingBills = subscriptions
            .filter { it.isActive && it.nextBillingDate in nowMillis..monthEnd }
            .sumOf { it.amount }

        val remainingPool = if (monthlyIncome > 0.0) {
            monthlyIncome - monthlyExpense - upcomingBills
        } else {
            netAvailableBalance - upcomingBills
        }

        val isOver = remainingPool < 0.0
        val daily = (remainingPool.coerceAtLeast(0.0)) / daysLeft
        return SafeToSpendInfo(
            dailyAmount = daily,
            daysLeftInMonth = daysLeft,
            upcomingBillsThisMonth = upcomingBills,
            isOverBudget = isOver
        )
    }

    /**
     * Computes monthly income/expense totals, MoM change %, and budget consumption ratio.
     */
    fun computeMonthlyStats(
        transactions: List<Transaction>,
        categories: List<com.qdash.domain.model.Category>
    ): MonthlyStats {
        val cal = FormatterUtils.borrowCalendar()
        cal.timeInMillis = System.currentTimeMillis()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val currentMonthStart = cal.timeInMillis
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999)
        val currentMonthEnd = cal.timeInMillis

        cal.add(Calendar.MONTH, -1)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val prevMonthStart = cal.timeInMillis
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999)
        val prevMonthEnd = cal.timeInMillis

        val catById = HashMap<Long, com.qdash.domain.model.Category>(categories.size)
        val limitIds = HashSet<Long>()
        var totalLimit = 0.0
        for (cat in categories) {
            catById[cat.id] = cat
            val limit = cat.budgetLimit
            if (cat.type == CategoryType.EXPENSE && limit != null) {
                limitIds.add(cat.id)
                totalLimit += limit
            }
        }
        val hasLimits = limitIds.isNotEmpty()
        val categorySpent = HashMap<Long, Double>()

        var monthlyIn = 0.0; var monthlyOut = 0.0
        var prevIn = 0.0;    var prevOut = 0.0
        var totalSpent = 0.0

        for (tx in transactions) {
            val d = tx.date
            when {
                d in currentMonthStart..currentMonthEnd -> {
                    if (tx.kind == TransactionKind.INCOME || tx.kind == TransactionKind.SALARY) {
                        monthlyIn += tx.amount
                    } else if (tx.kind == TransactionKind.EXPENSE || tx.kind == TransactionKind.SAVINGS_WITHDRAWAL) {
                        monthlyOut += tx.amount
                    }
                    if (tx.type == TransactionType.EXPENSE) {
                        val catId = tx.categoryId
                        if (catId != null) {
                            categorySpent[catId] = (categorySpent[catId] ?: 0.0) + tx.amount
                            val parentId = catById[catId]?.parentId
                            if (parentId != null && parentId != catId) {
                                categorySpent[parentId] = (categorySpent[parentId] ?: 0.0) + tx.amount
                            }
                            if (hasLimits && (catId in limitIds || parentId in limitIds)) {
                                totalSpent += tx.amount
                            }
                        }
                    }
                }
                d in prevMonthStart..prevMonthEnd -> {
                    if (tx.kind == TransactionKind.INCOME || tx.kind == TransactionKind.SALARY) prevIn += tx.amount
                    else if (tx.kind == TransactionKind.EXPENSE || tx.kind == TransactionKind.SAVINGS_WITHDRAWAL) prevOut += tx.amount
                }
            }
        }

        val incomeChange = if (prevIn > 0.0) ((monthlyIn - prevIn) / prevIn) * 100.0 else if (monthlyIn > 0.0) 100.0 else 0.0
        val expenseChange = if (prevOut > 0.0) ((monthlyOut - prevOut) / prevOut) * 100.0 else if (monthlyOut > 0.0) 100.0 else 0.0

        return MonthlyStats(
            monthlyIncome = monthlyIn,
            monthlyExpense = monthlyOut,
            incomeChangePercent = incomeChange,
            expenseChangePercent = expenseChange,
            budgetUsagePercent = if (totalLimit > 0) (totalSpent / totalLimit).toFloat().coerceIn(0f, 1f) else 0f,
            categoryMonthlySpent = categorySpent
        )
    }

    /**
     * Builds expense trend data points for the selected period.
     */
    fun computeTrendPoints(
        transactions: List<Transaction>,
        period: String
    ): List<ExpenseTrendPoint> {
        val nowMs = System.currentTimeMillis()
        val oneDayMs = 24L * 60 * 60 * 1000L

        return when (period) {
            "WEEK" -> {
                val todayStart = FormatterUtils.startOfDay(nowMs)
                val firstStart = todayStart - 6L * oneDayMs
                val lastEnd = todayStart + oneDayMs - 1L
                val buckets = DoubleArray(7)
                for (tx in transactions) {
                    val d = tx.date
                    if (tx.type == TransactionType.EXPENSE && d in firstStart..lastEnd) {
                        val idx = ((d - firstStart) / oneDayMs).toInt()
                        if (idx in 0..6) buckets[idx] += tx.amount
                    }
                }
                List(7) { idx ->
                    ExpenseTrendPoint(formatLocal(weekFmt, firstStart + idx * oneDayMs), buckets[idx])
                }
            }
            "MONTH" -> {
                val todayEnd = FormatterUtils.startOfDay(nowMs) + oneDayMs - 1L
                val bucketSpanMs = 5L * oneDayMs
                val firstStart = todayEnd - 6L * bucketSpanMs + 1L
                val buckets = DoubleArray(6)
                for (tx in transactions) {
                    val d = tx.date
                    if (tx.type == TransactionType.EXPENSE && d in firstStart..todayEnd) {
                        val idx = ((d - firstStart) / bucketSpanMs).toInt()
                        if (idx in 0..5) buckets[idx] += tx.amount
                    }
                }
                List(6) { idx ->
                    val bucketEnd = firstStart + (idx + 1) * bucketSpanMs - 1L
                    ExpenseTrendPoint(formatLocal(monthFmt, bucketEnd), buckets[idx])
                }
            }
            "YEAR" -> {
                val cal = FormatterUtils.borrowCalendar()
                val starts = LongArray(12)
                val ends = LongArray(12)
                val labels = Array(12) { "" }
                for (idx in 0 until 12) {
                    val monthsBack = 11 - idx
                    cal.timeInMillis = nowMs
                    cal.add(Calendar.MONTH, -monthsBack)
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                    starts[idx] = cal.timeInMillis
                    labels[idx] = formatLocal(yearFmt, starts[idx])
                    cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59)
                    cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999)
                    ends[idx] = cal.timeInMillis
                }
                val buckets = DoubleArray(12)
                val minStart = starts[0]
                val maxEnd = ends[11]
                for (tx in transactions) {
                    val d = tx.date
                    if (tx.type == TransactionType.EXPENSE && d in minStart..maxEnd) {
                        for (idx in 0 until 12) {
                            if (d <= ends[idx]) {
                                if (d >= starts[idx]) buckets[idx] += tx.amount
                                break
                            }
                        }
                    }
                }
                List(12) { idx -> ExpenseTrendPoint(labels[idx], buckets[idx]) }
            }
            else -> { // DAY
                val fourHoursMs = 4L * 60 * 60 * 1000L
                val starts = LongArray(6)
                val ends = LongArray(6)
                for (idx in 0 until 6) {
                    val i = 5 - idx
                    ends[idx] = nowMs - i * fourHoursMs
                    starts[idx] = ends[idx] - fourHoursMs
                }
                val buckets = DoubleArray(6)
                val minStart = starts[0]
                for (tx in transactions) {
                    val d = tx.date
                    if (tx.type == TransactionType.EXPENSE && d in minStart..nowMs) {
                        for (idx in 0 until 6) {
                            if (d in starts[idx]..ends[idx]) buckets[idx] += tx.amount
                        }
                    }
                }
                List(6) { idx -> ExpenseTrendPoint(formatLocal(dayFmt, ends[idx]), buckets[idx]) }
            }
        }
    }

    fun parseCachedAiPayload(rawJson: String?): Pair<ContextAwareSuggestion?, List<String>> {
        if (rawJson.isNullOrBlank()) return null to emptyList()
        return try {
            val root = JSONObject(rawJson)
            val suggestion = root.optJSONObject("suggestion")?.let { s ->
                ContextAwareSuggestion(
                    title = s.optString("title"),
                    suggestionText = s.optString("suggestionText"),
                    note = s.optString("note"),
                    defaultAmount = s.optDouble("defaultAmount", 0.0),
                    targetKeyword = s.optString("targetKeyword"),
                    iconName = s.optString("iconName")
                ).takeIf { it.suggestionText.isNotBlank() }
            }
            val insights = mutableListOf<String>()
            val arr = root.optJSONArray("insights")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i)
                    if (item.isNotBlank()) insights.add(item)
                }
            }
            suggestion to insights
        } catch (_: Exception) {
            null to emptyList()
        }
    }

    fun serializeAiPayload(suggestion: ContextAwareSuggestion?, insights: List<String>): String {
        val root = JSONObject()
        if (suggestion != null) {
            root.put(
                "suggestion",
                JSONObject().apply {
                    put("title", suggestion.title)
                    put("suggestionText", suggestion.suggestionText)
                    put("note", suggestion.note)
                    put("defaultAmount", suggestion.defaultAmount)
                    put("targetKeyword", suggestion.targetKeyword)
                    put("iconName", suggestion.iconName)
                }
            )
        }
        if (insights.isNotEmpty()) {
            root.put("insights", JSONArray(insights))
        }
        return root.toString()
    }
}
