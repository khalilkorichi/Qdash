package com.qdash.presentation.home

import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.ContextAwareSuggestion
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionKind
import com.qdash.domain.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure stateless helper for dashboard metric calculations.
 * Extracted from HomeViewModel to keep it under the SIZE-001 500-line threshold.
 * All functions are pure — no coroutines, no repositories, no side effects.
 */
object HomeDashboardCalculator {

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
        val currentMonthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val currentMonthEnd = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val savingsAccountIds = accounts
            .filter { it.isActive && !it.isArchived && it.type == com.qdash.domain.model.AccountType.SAVINGS }
            .map { it.id }
            .toSet()

        if (savingsAccountIds.isEmpty()) return emptyList()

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

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val totalDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val daysLeft = (totalDaysInMonth - today + 1).coerceAtLeast(1)

        val monthEnd = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, totalDaysInMonth)
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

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
        val currentMonthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val currentMonthEnd = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val prevMonthStart = Calendar.getInstance().apply {
            add(Calendar.MONTH, -1); set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val prevMonthEnd = Calendar.getInstance().apply {
            add(Calendar.MONTH, -1)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val catById = categories.associateBy { it.id }
        val categorySpent = mutableMapOf<Long, Double>()

        var monthlyIn = 0.0; var monthlyOut = 0.0
        var prevIn = 0.0;    var prevOut = 0.0

        transactions.forEach { tx ->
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

        val expenseCatsWithLimits = categories.filter { it.type == CategoryType.EXPENSE && it.budgetLimit != null }
        var totalLimit = 0.0; var totalSpent = 0.0
        if (expenseCatsWithLimits.isNotEmpty()) {
            val ids = expenseCatsWithLimits.map { it.id }.toSet()
            totalLimit = expenseCatsWithLimits.sumOf { it.budgetLimit ?: 0.0 }
            transactions.forEach { tx ->
                val catId = tx.categoryId
                val parentId = if (catId != null) catById[catId]?.parentId else null
                if (tx.type == TransactionType.EXPENSE && (catId in ids || parentId in ids) && tx.date in currentMonthStart..currentMonthEnd) {
                    totalSpent += tx.amount
                }
            }
        }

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
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        val points = mutableListOf<ExpenseTrendPoint>()

        when (period) {
            "WEEK" -> {
                val fmt = SimpleDateFormat("EEE", Locale("ar"))
                val todayStart = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val oneDayMs = 24 * 60 * 60 * 1000L
                for (i in 6 downTo 0) {
                    val s = todayStart - i * oneDayMs; val e = s + oneDayMs - 1
                    points.add(ExpenseTrendPoint(fmt.format(java.util.Date(s)), expenses.filter { it.date in s..e }.sumOf { it.amount }))
                }
            }
            "MONTH" -> {
                val fmt = SimpleDateFormat("dd", Locale("ar"))
                val todayEnd = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                }.timeInMillis
                val oneDayMs = 24 * 60 * 60 * 1000L
                val bucketSpanMs = 5L * oneDayMs
                for (bucket in 5 downTo 0) {
                    val bucketEnd = todayEnd - bucket * bucketSpanMs
                    val bucketStart = bucketEnd - bucketSpanMs + 1L
                    points.add(
                        ExpenseTrendPoint(
                            fmt.format(java.util.Date(bucketEnd)),
                            expenses.filter { it.date in bucketStart..bucketEnd }.sumOf { it.amount }
                        )
                    )
                }
            }
            "YEAR" -> {
                val fmt = SimpleDateFormat("MMM", Locale("ar"))
                val baseCal = Calendar.getInstance()
                for (i in 11 downTo 0) {
                    val c = Calendar.getInstance().apply { timeInMillis = baseCal.timeInMillis; add(Calendar.MONTH, -i) }
                    val s = (c.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    val e = (c.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis
                    points.add(ExpenseTrendPoint(fmt.format(c.time), expenses.filter { it.date in s..e }.sumOf { it.amount }))
                }
            }
            else -> { // DAY
                val fmt = SimpleDateFormat("HH:mm", Locale("ar"))
                val nowMs = System.currentTimeMillis()
                val fourHoursMs = 4L * 60 * 60 * 1000L
                for (i in 5 downTo 0) {
                    val blockEnd = nowMs - i * fourHoursMs; val blockStart = blockEnd - fourHoursMs
                    points.add(ExpenseTrendPoint(fmt.format(java.util.Date(blockEnd)), expenses.filter { it.date in blockStart..blockEnd }.sumOf { it.amount }))
                }
            }
        }
        return points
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
