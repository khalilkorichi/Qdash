package com.qdash.domain.usecase.currency

import com.qdash.domain.model.Account
import com.qdash.domain.model.DEFAULT_EXCHANGE_RATES
import com.qdash.domain.model.ExchangeRate
import java.util.Locale

data class NetWorthSummary(
    val netWorthDzd: Double = 0.0,
    val grossAssetsDzd: Double = 0.0,
    val totalAmanaDzd: Double = 0.0,
    val foreignBalances: Map<String, Double> = emptyMap(),
    val usedParallelRates: Boolean = false
)

/**
 * Pure domain valuation engine for multi-currency Algerian portfolios.
 * Converts foreign-currency accounts (EUR, USD, GBP, etc.) into DZD using
 * cached Parallel (Square) buy rates when available, falling back to Official
 * buy rates and default seed rates.
 */
object CurrencyValuationHelper {

    fun toDzd(
        amount: Double,
        currency: String,
        rates: List<ExchangeRate>,
        preferParallel: Boolean = true
    ): Double {
        val code = currency.trim().uppercase(Locale.US)
        if (code.isBlank() || code == "DZD") return amount

        val rate = rates.firstOrNull { it.currencyCode.equals(code, ignoreCase = true) }
            ?: DEFAULT_EXCHANGE_RATES.firstOrNull { it.currencyCode.equals(code, ignoreCase = true) }
            ?: return amount

        val multiplier = when {
            preferParallel && rate.parallelBuyRate != null && rate.parallelBuyRate > 0.0 -> rate.parallelBuyRate
            rate.officialBuyRate > 0.0 -> rate.officialBuyRate
            else -> 1.0
        }
        return amount * multiplier
    }

    fun computeNetWorth(
        accounts: List<Account>,
        rates: List<ExchangeRate>,
        totalAmanaDzd: Double = 0.0,
        preferParallel: Boolean = true
    ): NetWorthSummary {
        val activeAccounts = accounts.filter { it.isActive && !it.isArchived }
        var grossDzd = 0.0
        var usedParallel = false
        val foreignTotals = linkedMapOf<String, Double>()

        activeAccounts.forEach { acc ->
            val code = acc.currency.trim().uppercase(Locale.US).ifBlank { "DZD" }
            if (code == "DZD") {
                grossDzd += acc.balance
            } else {
                val rate = rates.firstOrNull { it.currencyCode.equals(code, ignoreCase = true) }
                if (preferParallel && rate?.parallelBuyRate != null && rate.parallelBuyRate > 0.0) {
                    usedParallel = true
                }
                grossDzd += toDzd(acc.balance, code, rates, preferParallel)
                if (acc.balance != 0.0) {
                    foreignTotals[code] = (foreignTotals[code] ?: 0.0) + acc.balance
                }
            }
        }

        return NetWorthSummary(
            netWorthDzd = grossDzd - totalAmanaDzd,
            grossAssetsDzd = grossDzd,
            totalAmanaDzd = totalAmanaDzd,
            foreignBalances = foreignTotals,
            usedParallelRates = usedParallel
        )
    }
}
