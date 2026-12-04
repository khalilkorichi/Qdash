package com.qdash.presentation.home

import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.Subscription
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.presentation.savings.DaretGroup
import com.qdash.presentation.savings.DaretStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Wave6FeaturesUnitTest {

    @Test
    fun computeSafeToSpend_deductsUpcomingMonthBillsAndDividesByRemainingDays() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 22, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // May has 31 days -> days left inclusive = 31 - 22 + 1 = 10
        val dueSoon = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 3) }.timeInMillis
        val dueNextMonth = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis

        val subs = listOf(
            Subscription(
                id = 1, name = "إنترنت", amount = 2000.0, billingCycle = "MONTHLY",
                nextBillingDate = dueSoon, accountId = 1, categoryId = 1, isActive = true
            ),
            Subscription(
                id = 2, name = "خدمة الشهر القادم", amount = 5000.0, billingCycle = "MONTHLY",
                nextBillingDate = dueNextMonth, accountId = 1, categoryId = 1, isActive = true
            )
        )

        val info = HomeDashboardCalculator.computeSafeToSpend(
            monthlyIncome = 60_000.0,
            monthlyExpense = 28_000.0,
            netAvailableBalance = 80_000.0,
            subscriptions = subs,
            nowMillis = cal.timeInMillis
        )

        assertNotNull(info)
        // Remaining pool = 60,000 - 28,000 - 2,000 = 30,000 / 10 days = 3,000/day
        assertEquals(10, info!!.daysLeftInMonth)
        assertEquals(2000.0, info.upcomingBillsThisMonth, 0.01)
        assertEquals(3000.0, info.dailyAmount, 0.01)
        assertFalse(info.isOverBudget)
    }

    @Test
    fun computeSafeToSpend_marksOverBudgetWhenExpensesExceedIncome() {
        val info = HomeDashboardCalculator.computeSafeToSpend(
            monthlyIncome = 40_000.0,
            monthlyExpense = 50_000.0,
            netAvailableBalance = 10_000.0,
            subscriptions = emptyList()
        )
        assertNotNull(info)
        assertTrue(info!!.isOverBudget)
        assertEquals(0.0, info.dailyAmount, 0.01)
    }

    @Test
    fun computeSafeToSpend_returnsNullWhenNoIncomeAndNoBalance() {
        val info = HomeDashboardCalculator.computeSafeToSpend(
            monthlyIncome = 0.0,
            monthlyExpense = 0.0,
            netAvailableBalance = 0.0,
            subscriptions = emptyList()
        )
        assertNull(info)
    }

    @Test
    fun computeMonthlySavingsTransfers_returnsAllCurrentMonthTransfersToActiveSavings() {
        val now = System.currentTimeMillis()
        val accounts = listOf(
            Account(id = 1, name = "CCP", type = AccountType.CCP, balance = 10000.0, color = "#000000", icon = "bank"),
            Account(id = 2, name = "حصالة", type = AccountType.SAVINGS, balance = 50000.0, color = "#10B981", icon = "savings")
        )
        val txs = (1..6).map { i ->
            Transaction(
                id = i.toLong(),
                amount = 1000.0 * i,
                type = TransactionType.TRANSFER,
                categoryId = null,
                accountId = 1,
                toAccountId = 2,
                date = now - i * 1000L
            )
        }
        val result = HomeDashboardCalculator.computeMonthlySavingsTransfers(txs, accounts)
        assertEquals(6, result.size)
        assertEquals(21_000.0, result.sumOf { it.amount }, 0.01)
    }

    @Test
    fun daretStore_roundTripAndTurnTracking() {
        val group = DaretGroup(
            id = 42L,
            name = "جمعية العمل",
            monthlyContribution = 10_000.0,
            totalMembers = 10,
            myTurn = 4,
            paidRounds = 3,
            organizerName = "أمين"
        )
        assertEquals(100_000.0, group.totalPayout, 0.01)
        assertTrue(group.isMyTurnNext)
        assertFalse(group.hasReceivedPayout)

        val serialized = DaretStore.serialize(listOf(group))
        val parsed = DaretStore.parse(serialized)
        assertEquals(1, parsed.size)
        assertEquals("جمعية العمل", parsed.first().name)
        assertEquals(4, parsed.first().myTurn)
        assertEquals(3, parsed.first().paidRounds)
    }
}
