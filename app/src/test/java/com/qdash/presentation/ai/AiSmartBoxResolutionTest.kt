package com.qdash.presentation.ai

import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Test

class AiSmartBoxResolutionTest {

    private val accounts = listOf(
        Account(id = 1, name = "حساب CCP", type = AccountType.CCP, balance = 40_000.0, color = "#F59E0B", icon = "wallet"),
        Account(id = 2, name = "كاش", type = AccountType.CASH, balance = 10_000.0, color = "#22C55E", icon = "wallet")
    )

    private fun simpleAmountParser(text: String): Double? =
        """\d+""".toRegex().find(text)?.value?.toDoubleOrNull()

    private fun resolve(prompt: String?, reply: String): SmartBoxType = AiSmartBoxResolver.resolve(
        userPrompt = prompt,
        aiReply = reply,
        accounts = accounts,
        parseAmount = ::simpleAmountParser,
        isSelectedAccount = { t, accs ->
            t.contains("رصيد") && accs.any { t.contains(it.name.lowercase()) || (it.type == AccountType.CCP && t.contains("ccp")) }
        },
        isRecentActivity = { it.contains("آخر المعاملات") || it.contains("آخر الحركات") },
        isWalletDistribution = { it.contains("توزيع المحفظة") || it.contains("توزيع أموالي") },
        isLowBalanceAlert = { it.contains("رصيد منخفض") || it.contains("تنبيه رصيد") }
    )

    @Test
    fun analyticalExpenseQuestion_returnsNone_noFakeDraftOrBalanceCard() {
        val result = resolve(
            prompt = "حلل مصاريفي هذا الشهر واعطني نصائح",
            reply = "### تحليل المصاريف\n- بلغت مصاريفك 15,000 دج ورصيدك الحالي في الميزانية جيد.\n> نصيحة: قلل المصاريف الترفيهية."
        )
        assertEquals(SmartBoxType.NONE, result)
    }

    @Test
    fun explicitBalanceQuestion_returnsWalletBalanceOnly() {
        val result = resolve(
            prompt = "كم رصيدي الإجمالي الآن؟",
            reply = "إجمالي رصيدك هو 50,000 دج."
        )
        assertEquals(SmartBoxType.WALLET_BALANCE, result)
    }

    @Test
    fun explicitExpenseCommand_returnsTransactionDraft() {
        val result = resolve(
            prompt = "صرفت 500 دج قهوة",
            reply = "تم تجهيز مسودة معاملة بمبلغ 500 دج."
        )
        assertEquals(SmartBoxType.TRANSACTION_DRAFT, result)
    }

    @Test
    fun explicitTransferCommand_returnsTransferDraft() {
        val result = resolve(
            prompt = "حول 2000 دج من CCP إلى كاش",
            reply = "إليك مسودة تحويل بمبلغ 2000 دج."
        )
        assertEquals(SmartBoxType.TRANSFER_DRAFT, result)
    }

    @Test
    fun namedAccountBalanceQuestion_returnsSelectedAccount_notGeneralBalance() {
        val result = resolve(
            prompt = "كم رصيد CCP؟",
            reply = "رصيد حساب CCP هو 40,000 دج."
        )
        assertEquals(SmartBoxType.SELECTED_ACCOUNT, result)
    }
}
