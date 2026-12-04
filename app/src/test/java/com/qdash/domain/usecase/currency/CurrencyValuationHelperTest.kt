package com.qdash.domain.usecase.currency

import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.ExchangeRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyValuationHelperTest {

    private val sampleRates = listOf(
        ExchangeRate(
            currencyCode = "EUR",
            currencyName = "يورو",
            countryFlagEmoji = "🇪🇺",
            officialBuyRate = 148.0,
            officialSellRate = 149.0,
            parallelBuyRate = 245.0,
            parallelSellRate = 247.0
        ),
        ExchangeRate(
            currencyCode = "USD",
            currencyName = "دولار أمريكي",
            countryFlagEmoji = "🇺🇸",
            officialBuyRate = 137.0,
            officialSellRate = 138.0,
            parallelBuyRate = null,
            parallelSellRate = null
        )
    )

    @Test
    fun computeNetWorth_convertsForeignAccountsAndSubtractsAmana() {
        val accounts = listOf(
            Account(id = 1, name = "CCP", type = AccountType.CCP, balance = 50_000.0, currency = "DZD", color = "#F59E0B", icon = "wallet", isActive = true, isArchived = false),
            Account(id = 2, name = "Euro Cash", type = AccountType.CASH, balance = 100.0, currency = "EUR", color = "#22C55E", icon = "wallet", isActive = true, isArchived = false),
            Account(id = 3, name = "USD Bank", type = AccountType.BANK, balance = 10.0, currency = "USD", color = "#3B82F6", icon = "bank", isActive = true, isArchived = false),
            Account(id = 4, name = "Archived", type = AccountType.CASH, balance = 999_999.0, currency = "DZD", color = "#6C63FF", icon = "wallet", isActive = true, isArchived = true),
            Account(id = 5, name = "Inactive", type = AccountType.CASH, balance = 888_888.0, currency = "DZD", color = "#6C63FF", icon = "wallet", isActive = false, isArchived = false)
        )

        val summary = CurrencyValuationHelper.computeNetWorth(
            accounts = accounts,
            rates = sampleRates,
            totalAmanaDzd = 5_000.0,
            preferParallel = true
        )

        // Expected gross: 50,000 + (100 * 245) + (10 * 137) = 50,000 + 24,500 + 1,370 = 75,870
        // Expected net: 75,870 - 5,000 = 70,870
        assertEquals(75_870.0, summary.grossAssetsDzd, 0.01)
        assertEquals(70_870.0, summary.netWorthDzd, 0.01)
        assertEquals(5_000.0, summary.totalAmanaDzd, 0.01)
        assertTrue(summary.usedParallelRates)
        assertEquals(100.0, summary.foreignBalances["EUR"] ?: 0.0, 0.01)
        assertEquals(10.0, summary.foreignBalances["USD"] ?: 0.0, 0.01)
        assertFalse(summary.foreignBalances.containsKey("DZD"))
    }

    @Test
    fun toDzd_usesOfficialRateWhenPreferParallelFalse() {
        val converted = CurrencyValuationHelper.toDzd(
            amount = 100.0,
            currency = "EUR",
            rates = sampleRates,
            preferParallel = false
        )
        assertEquals(14_800.0, converted, 0.01)
    }
}
