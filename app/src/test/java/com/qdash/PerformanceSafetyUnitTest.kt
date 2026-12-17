package com.qdash

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.qdash.core.preferences.CornerStyle
import com.qdash.core.preferences.PreferencesManager
import com.qdash.core.utils.FormatterUtils
import com.qdash.core.utils.ThousandsSeparatorTransformation
import com.qdash.data.categorization.KeywordMatcher
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.SavingGoal
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.presentation.analytics.AnalyticsCalculator
import com.qdash.presentation.analytics.AnalyticsUiState
import com.qdash.presentation.home.HomeDashboardCalculator
import com.qdash.presentation.transactions.FormulaThousandsSeparatorTransformation
import com.qdash.ui.theme.scaleShape
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceSafetyUnitTest {

    private var savedHideDecimals = false
    private var savedUseWestern = true
    private var savedUseAlgerian = true

    @Before
    fun setUp() {
        savedHideDecimals = FormatterUtils.hideDecimals
        savedUseWestern = FormatterUtils.useWesternNumerals
        savedUseAlgerian = FormatterUtils.useAlgerianMonths
        FormatterUtils.hideDecimals = false
        FormatterUtils.useWesternNumerals = true
        FormatterUtils.useAlgerianMonths = true
    }

    @After
    fun tearDown() {
        FormatterUtils.hideDecimals = savedHideDecimals
        FormatterUtils.useWesternNumerals = savedUseWestern
        FormatterUtils.useAlgerianMonths = savedUseAlgerian
    }

    @Test
    fun formatterUtils_convertNumerals_fastPathAndRoundTrip() {
        val ascii = "12,345.67 دج"
        assertSame(ascii, FormatterUtils.convertNumerals(ascii, useWestern = true))

        val eastern = FormatterUtils.convertNumerals("0123456789", useWestern = false)
        assertEquals("٠١٢٣٤٥٦٧٨٩", eastern)
        assertEquals("0123456789", FormatterUtils.convertNumerals(eastern, useWestern = true))
        assertEquals("١٢٬٣٤٥٫٦٧", FormatterUtils.convertNumerals("12,345.67", useWestern = false))
        assertEquals("12,345.67", FormatterUtils.convertNumerals("١٢٬٣٤٥٫٦٧", useWestern = true))

        assertSame("", FormatterUtils.convertNumerals("", useWestern = false))
    }

    @Test
    fun formatterUtils_normalizeAmount_andFormatCurrency() {
        assertEquals("", FormatterUtils.normalizeAmount(""))
        assertEquals("1234.56", FormatterUtils.normalizeAmount("١٢٣٤٫٥٦"))
        assertEquals("1234567", FormatterUtils.normalizeAmount("1,234٬567"))
        assertEquals("50000", FormatterUtils.normalizeAmount("50 000"))

        FormatterUtils.hideDecimals = true
        FormatterUtils.useWesternNumerals = true
        val formattedHidden = FormatterUtils.formatCurrency(1500.75, prefix = "-", currencyCode = "DZD")
        assertTrue(formattedHidden.contains("1"))
        assertFalse(formattedHidden.contains(".75"))

        FormatterUtils.hideDecimals = false
        val formattedFull = FormatterUtils.formatCurrency(1500.5, currencyCode = "DZD")
        assertTrue(formattedFull.contains("50") || formattedFull.contains("5"))
    }

    @Test
    fun formatterUtils_dateAndTimeHelpers_areAccurate() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 5, 9, 7, 15)
            set(Calendar.MILLISECOND, 123)
        }
        val tsMorning = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 22)
        cal.set(Calendar.MINUTE, 45)
        val tsEvening = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tsNextDay = cal.timeInMillis

        assertEquals("09:07", FormatterUtils.formatTimeRaw(tsMorning))
        assertEquals("09:07", FormatterUtils.formatTime(tsMorning))
        assertEquals("05/03/2026", FormatterUtils.formatSlashDate(tsMorning))
        assertEquals("2026/03/05 09:07", FormatterUtils.formatIsoDateTime(tsMorning, '/'))
        assertEquals("2026-03-05 09:07", FormatterUtils.formatIsoDateTime(tsMorning, '-'))

        assertTrue(FormatterUtils.isSameDay(tsMorning, tsEvening))
        assertFalse(FormatterUtils.isSameDay(tsMorning, tsNextDay))
        assertEquals(FormatterUtils.startOfDay(tsMorning), FormatterUtils.startOfDay(tsEvening))

        val (febStart, febEnd) = FormatterUtils.monthBounds(2024, Calendar.FEBRUARY)
        val endCal = Calendar.getInstance().apply { timeInMillis = febEnd }
        assertTrue(febEnd > febStart)
        assertEquals(2024, endCal.get(Calendar.YEAR))
        assertEquals(Calendar.FEBRUARY, endCal.get(Calendar.MONTH))
        assertEquals(29, endCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, endCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, endCal.get(Calendar.MINUTE))
        assertEquals(59, endCal.get(Calendar.SECOND))
        assertEquals(999, endCal.get(Calendar.MILLISECOND))

        val (feb2025Start, feb2025End) = FormatterUtils.monthBounds(2025, Calendar.FEBRUARY)
        endCal.timeInMillis = feb2025End
        assertTrue(feb2025End > feb2025Start)
        assertEquals(28, endCal.get(Calendar.DAY_OF_MONTH))

        val (yStart, yEnd) = FormatterUtils.yearBounds(2026)
        endCal.timeInMillis = yStart
        assertEquals(Calendar.JANUARY, endCal.get(Calendar.MONTH))
        assertEquals(1, endCal.get(Calendar.DAY_OF_MONTH))
        endCal.timeInMillis = yEnd
        assertEquals(Calendar.DECEMBER, endCal.get(Calendar.MONTH))
        assertEquals(31, endCal.get(Calendar.DAY_OF_MONTH))

        assertEquals("0 ب", FormatterUtils.formatFileSize(0))
        assertEquals("0 ب", FormatterUtils.formatFileSize(-10))
        assertTrue(FormatterUtils.formatFileSize(2048).startsWith("2"))
    }

    @Test
    fun thousandsSeparatorTransformation_equalityAndOffsets() {
        assertEquals(ThousandsSeparatorTransformation(), ThousandsSeparatorTransformation())
        assertEquals(
            ThousandsSeparatorTransformation().hashCode(),
            ThousandsSeparatorTransformation().hashCode()
        )

        val tx = ThousandsSeparatorTransformation()
        val samples = listOf("", "5", "123", "1234", "1234567", "1234.56", "1234.")
        for (raw in samples) {
            val result = tx.filter(AnnotatedString(raw))
            val outLen = result.text.length
            for (origOffset in 0..raw.length) {
                val mapped = result.offsetMapping.originalToTransformed(origOffset)
                assertTrue("orig=$origOffset for '$raw' -> $mapped not in 0..$outLen", mapped in 0..outLen)
                val back = result.offsetMapping.transformedToOriginal(mapped)
                assertTrue("mapped=$mapped for '$raw' -> $back not in 0..${raw.length}", back in 0..raw.length)
            }
            for (transOffset in 0..outLen) {
                val back = result.offsetMapping.transformedToOriginal(transOffset)
                assertTrue("trans=$transOffset for '$raw' -> $back not in 0..${raw.length}", back in 0..raw.length)
            }
        }
        assertEquals("", tx.filter(AnnotatedString("")).text.text)
        assertEquals("123", tx.filter(AnnotatedString("123")).text.text)
        assertTrue(tx.filter(AnnotatedString("1234567")).text.text.length > 7)
    }

    @Test
    fun formulaThousandsSeparatorTransformation_equalityAndOffsets() {
        assertEquals(FormulaThousandsSeparatorTransformation(), FormulaThousandsSeparatorTransformation())
        assertEquals(
            FormulaThousandsSeparatorTransformation().hashCode(),
            FormulaThousandsSeparatorTransformation().hashCode()
        )

        val tx = FormulaThousandsSeparatorTransformation()
        val samples = listOf("", "1000+2500", "10000*2-500.5", "12345/5", "+1000")
        for (raw in samples) {
            val result = tx.filter(AnnotatedString(raw))
            val outLen = result.text.length
            for (origOffset in 0..raw.length) {
                val mapped = result.offsetMapping.originalToTransformed(origOffset)
                assertTrue("orig=$origOffset for '$raw' -> $mapped not in 0..$outLen", mapped in 0..outLen)
            }
            for (transOffset in 0..outLen) {
                val back = result.offsetMapping.transformedToOriginal(transOffset)
                assertTrue("trans=$transOffset for '$raw' -> $back not in 0..${raw.length}", back in 0..raw.length)
            }
        }
    }

    @Test
    fun cornerStyle_scaleShape_preservesEqualityAndIdentity() {
        val base = RoundedCornerShape(16.dp)
        assertSame(base, CornerStyle.MEDIUM.scaleShape(base))
        assertEquals(CornerStyle.SHARP.scaleShape(base), CornerStyle.SHARP.scaleShape(base))
        assertEquals(
            CornerStyle.SHARP.scaleShape(base).hashCode(),
            CornerStyle.SHARP.scaleShape(base).hashCode()
        )
        assertEquals(CornerStyle.ROUNDED.scaleShape(base), CornerStyle.ROUNDED.scaleShape(base))
        assertNotEquals(CornerStyle.SHARP.scaleShape(base), CornerStyle.ROUNDED.scaleShape(base))
    }

    @Test
    fun preferencesManager_preservesExactFilesKeysSaltAndBatchEmission() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mainPrefs = context.getSharedPreferences("kdach_prefs", Context.MODE_PRIVATE)
        val dashPrefs = context.getSharedPreferences("fintrack_prefs", Context.MODE_PRIVATE)
        mainPrefs.edit().clear().commit()
        dashPrefs.edit().clear().commit()

        mainPrefs.edit().putString("app_language", "fr").commit()
        assertEquals("fr", PreferencesManager.readAppLanguage(context))
        mainPrefs.edit().putString("app_language", "").commit()
        assertEquals("ar", PreferencesManager.readAppLanguage(context))

        val prefs = PreferencesManager(context)
        assertEquals("kdach_prefs", PreferencesManager.MAIN_PREFS_NAME)
        assertFalse(prefs.securityConfig.value.isScreenPrivacyEnabled)
        assertFalse(prefs.securityConfig.value.isAppLockEnabled)
        assertFalse(prefs.securityConfig.value.isBiometricUnlockEnabled)

        prefs.screenPrivacyEnabled = true
        assertTrue(prefs.securityConfig.value.isScreenPrivacyEnabled)
        assertTrue(mainPrefs.getBoolean("screen_privacy_enabled", false))

        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest("qdash_pin_salt_v1:2468".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val actualHash = PreferencesManager.hashAppPin("2468")
        assertEquals(expectedHash, actualHash)

        prefs.appPinHash = actualHash
        assertTrue(prefs.securityConfig.value.isAppLockEnabled)
        assertEquals(actualHash, mainPrefs.getString("app_pin_hash", null))
        assertTrue(prefs.verifyAppPin("2468"))
        assertTrue(prefs.verifyAppPin("24-68"))
        assertFalse(prefs.verifyAppPin("1111"))

        prefs.biometricUnlockEnabled = true
        assertTrue(prefs.securityConfig.value.isBiometricUnlockEnabled)
        assertTrue(mainPrefs.getBoolean("biometric_unlock_enabled", false))

        prefs.appPinHash = null
        assertFalse(prefs.securityConfig.value.isAppLockEnabled)
        assertFalse(mainPrefs.contains("app_pin_hash"))

        val updates = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            prefs.dashboardConfigUpdates.collect { updates.add(it) }
        }
        val order = listOf("accounts", "chart", "recent_transactions")
        val visibility = mapOf("accounts" to true, "chart" to false, "recent_transactions" to true)
        prefs.updateDashboardCustomization(order, visibility)
        collector.cancel()

        assertEquals(1, updates.size)
        assertEquals("accounts,chart,recent_transactions", dashPrefs.getString("dashboard_sections_order", null))
        assertTrue(dashPrefs.getBoolean("dashboard_show_accounts", false))
        assertFalse(dashPrefs.getBoolean("dashboard_show_chart", true))
        assertTrue(dashPrefs.getBoolean("dashboard_show_recent_transactions", false))
    }

    @Test
    fun analyticsCalculator_filtersAndAggregatesAccurately() {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)

        val oldCal = Calendar.getInstance().apply {
            set(currentYear - 1, Calendar.JANUARY, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val txTodayExpense = Transaction(1, 1000.0, TransactionType.EXPENSE, 1L, 1L, date = now)
        val txTodayIncome = Transaction(2, 5000.0, TransactionType.INCOME, 2L, 1L, date = now)
        val txLastYear = Transaction(3, 999.0, TransactionType.EXPENSE, 1L, 1L, date = oldCal.timeInMillis)
        val all = listOf(txTodayExpense, txTodayIncome, txLastYear)

        val baseState = AnalyticsUiState(selectedYear = currentYear, selectedMonth = currentMonth)
        assertEquals(3, AnalyticsCalculator.filterByPeriod(all, baseState.copy(selectedPeriod = "ALL"), false, 1).size)
        assertEquals(2, AnalyticsCalculator.filterByPeriod(all, baseState.copy(selectedPeriod = "YEAR"), false, 1).size)
        assertEquals(2, AnalyticsCalculator.filterByPeriod(all, baseState.copy(selectedPeriod = "MONTH"), false, 1).size)
        assertEquals(2, AnalyticsCalculator.filterByPeriod(all, baseState.copy(selectedPeriod = "WEEK"), false, 1).size)
        assertEquals(2, AnalyticsCalculator.filterByPeriod(all, baseState.copy(selectedPeriod = "DAY"), false, 1).size)

        val foodCat = Category(id = 1L, name = "طعام", type = CategoryType.EXPENSE, icon = "restaurant", color = "#F59E0B")
        val shares = AnalyticsCalculator.buildCategoryShares(listOf(txTodayExpense, txLastYear), listOf(foodCat), 1999.0)
        assertEquals(1, shares.size)
        assertEquals("طعام", shares[0].categoryName)
        assertEquals(1999.0, shares[0].amount, 0.001)
        assertEquals(2, shares[0].transactionCount)

        val trend = AnalyticsCalculator.buildCashFlowTrend(all)
        assertEquals(5, trend.size)
        assertEquals(5000.0, trend.last().income, 0.001)
        assertEquals(1000.0, trend.last().expense, 0.001)

        val savingsAccount = Account(1L, "ادخار", AccountType.SAVINGS, 20000.0, color = "#22C55E", icon = "savings")
        val goal = SavingGoal(1L, "طوارئ", 50000.0, 10000.0, accountId = 1L, icon = "flag", color = "#22C55E")
        val ef = AnalyticsCalculator.computeEmergencyFundStats(listOf(savingsAccount), listOf(goal), listOf(txTodayExpense))
        assertEquals(30000.0, ef.totalSavings, 0.001)
        assertTrue(ef.avgMonthlyExpense > 0.0)
    }

    @Test
    fun homeDashboardCalculator_statsAndTrendPoints() {
        val now = System.currentTimeMillis()
        val cat = Category(id = 1L, name = "طعام", type = CategoryType.EXPENSE, icon = "restaurant", color = "#F59E0B", budgetLimit = 4000.0)
        val txs = listOf(
            Transaction(1, 1500.0, TransactionType.EXPENSE, 1L, 1L, date = now),
            Transaction(2, 500.0, TransactionType.EXPENSE, 1L, 1L, date = now),
            Transaction(3, 10000.0, TransactionType.INCOME, 2L, 1L, date = now)
        )

        val stats = HomeDashboardCalculator.computeMonthlyStats(txs, listOf(cat))
        assertEquals(10000.0, stats.monthlyIncome, 0.001)
        assertEquals(2000.0, stats.monthlyExpense, 0.001)
        assertEquals(2000.0, stats.categoryMonthlySpent[1L] ?: 0.0, 0.001)

        for (period in listOf("DAY", "WEEK", "MONTH", "YEAR")) {
            val points = HomeDashboardCalculator.computeTrendPoints(txs, period)
            assertTrue("Expected non-empty points for $period", points.isNotEmpty())
            assertEquals("Expense sum mismatch for $period", 2000.0, points.sumOf { it.amount }, 0.001)
        }
    }

    @Test
    fun keywordMatcher_normalize_stripsDiacriticsAndCollapsesWhitespace() {
        val matcher = KeywordMatcher()
        assertEquals("قهوه و خبز", matcher.normalize("  قَهْوَةٌ   وَ\tخُبْز  "))
        assertEquals("cafe", matcher.normalize("  CAFÉ  "))
        assertEquals("ac", matcher.normalize("ÀÇ"))
    }
}
