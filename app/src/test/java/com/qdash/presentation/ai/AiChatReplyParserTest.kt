package com.qdash.presentation.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.qdash.core.preferences.PreferencesManager
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.SavingRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.ai.EvaluateLowBalanceAlertsUseCase
import com.qdash.domain.usecase.ai.GetQuickImpactPreviewUseCase
import com.qdash.domain.usecase.ai.GetRecentActivitySummaryUseCase
import com.qdash.domain.usecase.ai.GetWalletDistributionUseCase
import com.qdash.presentation.home.HomeAiPromptHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiChatReplyParserTest {

    private lateinit var parser: AiChatReplyParser

    private val accounts = listOf(
        Account(id = 1, name = "بنك الخليج", type = AccountType.BANK, balance = 100_000.0, color = "#1D4ED8", icon = "bank", isDefault = true),
        Account(id = 2, name = "حساب CCP", type = AccountType.CCP, balance = 30_000.0, color = "#F59E0B", icon = "ccp"),
        Account(id = 3, name = "كاش قديم", type = AccountType.CASH, balance = 5_000.0, color = "#6B7280", icon = "cash", isArchived = true)
    )

    private val categories = listOf(
        Category(id = 10, name = "طعام وبقالة", type = CategoryType.EXPENSE, icon = "food", color = "#EF4444"),
        Category(id = 11, name = "فواتير", type = CategoryType.EXPENSE, icon = "bill", color = "#F59E0B"),
        Category(id = 12, name = "راتب", type = CategoryType.INCOME, icon = "salary", color = "#22C55E")
    )

    private inline fun <reified T : Any> stub(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            when (m.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Double::class.javaPrimitiveType -> 0.0
                else -> null
            }
        } as T

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesManager(ctx)
        val txRepo = stub<TransactionRepository>()
        val accRepo = stub<AccountRepository>()
        val savingRepo = stub<SavingRepository>()
        parser = AiChatReplyParser(
            transactionRepository = txRepo,
            savingRepository = savingRepo,
            getRecentActivitySummaryUseCase = GetRecentActivitySummaryUseCase(txRepo),
            getWalletDistributionUseCase = GetWalletDistributionUseCase(accRepo),
            evaluateLowBalanceAlertsUseCase = EvaluateLowBalanceAlertsUseCase(accRepo, prefs),
            getQuickImpactPreviewUseCase = GetQuickImpactPreviewUseCase(txRepo, stub<BudgetGoalRepository>(), savingRepo, stub<DebtRepository>())
        )
    }

    @Test
    fun parseDarijaAmount_handlesArabicDigitsCentimesAndExplicitDzd() {
        assertEquals("500 دج", AiChatReplyParser.normalizeArabicDigits("٥٠٠ دج"))
        assertEquals(500.0, AiChatReplyParser.parseDarijaAmountStatic("٥٠٠ دج")!!, 0.01)
        assertEquals(500.0, AiChatReplyParser.parseDarijaAmountStatic("500 دج")!!, 0.01)
        assertEquals(20_000.0, AiChatReplyParser.parseDarijaAmountStatic("مليونين")!!, 0.01)
        assertEquals(5_000.0, AiChatReplyParser.parseDarijaAmountStatic("5 آلاف دينار")!!, 0.01)
        assertEquals(500.0, AiChatReplyParser.parseDarijaAmountStatic("50 الف")!!, 0.01)
    }

    @Test
    fun parseDraftTransaction_noteNotSplitOnBa_andExpenseVsIncome() {
        val bread = parser.parseDraftTransactionFromText("شريت خبز 50 دج", accounts, categories)
        assertNotNull(bread)
        assertEquals(50.0, bread!!.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, bread.type)
        assertTrue(bread.isDebit)
        assertTrue("Note '${bread.note}' should preserve 'خبز'", bread.note?.contains("خبز") == true)

        val bill = parser.parseDraftTransactionFromText("خلصت فاتورة الكهرباء 3200 دج", accounts, categories)
        assertNotNull(bill)
        assertEquals(TransactionType.EXPENSE, bill!!.type)
        assertTrue(bill.isDebit)

        val salary = parser.parseDraftTransactionFromText("خلصت الشهرية 60000 دج", accounts, categories)
        assertNotNull(salary)
        assertEquals(TransactionType.INCOME, salary!!.type)
        assertFalse(salary.isDebit)

        val spokenGroceries = parser.parseDraftTransactionFromText("شريت قضيان بمليون ونص", accounts, categories)
        assertNotNull(spokenGroceries)
        assertEquals(15_000.0, spokenGroceries!!.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, spokenGroceries.type)

        val spokenSalary = parser.parseDraftTransactionFromText("جاتني الشهرية ست ملايين", accounts, categories)
        assertNotNull(spokenSalary)
        assertEquals(60_000.0, spokenSalary!!.amount, 0.01)
        assertEquals(TransactionType.INCOME, spokenSalary.type)

        val walletDeposit = parser.parseDraftTransactionFromText("ضيف في المحفظة عشرة ملايين", accounts, categories)
        assertNotNull(walletDeposit)
        assertEquals(100_000.0, walletDeposit!!.amount, 0.01)
        assertEquals(TransactionType.INCOME, walletDeposit.type)
    }

    @Test
    fun parseTransferDraft_respectsFromToDirection_andSkipsArchived() {
        val transfer = parser.parseTransferDraftFromText("حول 2000 من بنك إلى CCP", accounts)
        assertNotNull(transfer)
        assertEquals(2000.0, transfer!!.amount, 0.01)
        assertEquals(1L, transfer.fromAccountId)
        assertEquals(2L, transfer.toAccountId)
    }

    @Test
    fun buildUniqueSessionTitle_handlesCollisionsAndBlankInput() {
        val first = AiChatViewModel.buildUniqueSessionTitle("كم صرفت هذا الشهر؟", emptyList())
        assertEquals("صرفت هذا الشهر", first)

        val second = AiChatViewModel.buildUniqueSessionTitle("كم صرفت هذا الشهر؟", listOf(first))
        assertEquals("$first (2)", second)

        val blank = AiChatViewModel.buildUniqueSessionTitle("   ", emptyList())
        assertTrue(blank.isNotBlank())
        assertNotEquals(AiChatViewModel.NEW_SESSION_TITLE, blank)

        val sameAsDefault = AiChatViewModel.buildUniqueSessionTitle(AiChatViewModel.NEW_SESSION_TITLE, emptyList())
        assertNotEquals(AiChatViewModel.NEW_SESSION_TITLE, sameAsDefault)

        assertEquals("رصيدي", AiChatViewModel.buildUniqueSessionTitle("شحال راهو رصيدي؟", emptyList()))
    }

    @Test
    fun homeAiPromptHelper_parsesValidPayloadAndIgnoresNullStrings() {
        val raw = """
            ```json
            {
              "suggestion": {
                "title": "قهوة الصباح",
                "suggestionText": "هل سجلت قهوتك؟",
                "note": "قهوة",
                "defaultAmount": 120.0,
                "targetKeyword": "طعام",
                "iconName": "Coffee"
              },
              "insights": ["💡 مصاريفك مستقرة", null, "null", "📉 وفر 10%"]
            }
            ```
        """.trimIndent()
        val parsed = HomeAiPromptHelper.parseCombinedResponse(raw)
        assertNotNull(parsed)
        assertEquals(120.0, parsed!!.suggestion!!.defaultAmount, 0.01)
        assertEquals(listOf("💡 مصاريفك مستقرة", "📉 وفر 10%"), parsed.insights)
    }
}
