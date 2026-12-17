package com.qdash.data.ai

import com.qdash.domain.ai.AlgerianCurrencyParser
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.first

/**
 * Deterministic mock responder used strictly when `isTesting == true` in unit tests.
 * Never invoked in production builds.
 */
internal class AiMockResponder(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetGoalRepository: BudgetGoalRepository,
    private val transactionRepository: TransactionRepository
) {
    suspend fun respond(
        prompt: String,
        onToolCreatedTransaction: (() -> Unit)? = null
    ): String {
        val normalized = prompt.trim().lowercase()

        if (normalized.contains("خطأ شبكة") || normalized.contains("network error") || normalized.contains("test_network_fail")) {
            throw AiFailureException.NetworkFailure("فشل تجريبي في الاتصال بالشبكة (الوضع التجريبي).")
        }
        if (normalized.contains("خطأ خادم") || normalized.contains("ai error") || normalized.contains("test_ai_fail")) {
            throw AiFailureException.AiServiceFailure("فشل تجريبي في استجابة الذكاء الاصطناعي (الوضع التجريبي).")
        }

        val isBalanceInquiry = normalized.contains("رصيد") || normalized.contains("balance")
        val isAccountInquiry = normalized.contains("account") || normalized.contains("حساب")
        if (isBalanceInquiry || isAccountInquiry) {
            val accounts = accountRepository.getAllAccounts().first()
            if (accounts.isEmpty()) return "ليس لديك أي حسابات مسجلة حالياً."

            val matched = accounts.firstOrNull { acc ->
                val accName = acc.name.trim().lowercase()
                (accName.isNotEmpty() && normalized.contains(accName)) ||
                    normalized.contains(acc.type.name.lowercase()) ||
                    (acc.type == AccountType.CCP && (normalized.contains("ccp") || normalized.contains("البريد"))) ||
                    (acc.type == AccountType.BANK && (normalized.contains("bank") || normalized.contains("بنك"))) ||
                    (acc.type == AccountType.CASH && (normalized.contains("cash") || normalized.contains("كاش") || normalized.contains("نقد"))) ||
                    (acc.type == AccountType.WALLET && (normalized.contains("wallet") || normalized.contains("محفظة"))) ||
                    (acc.type == AccountType.BARIDIMOB && (normalized.contains("baridimob") || normalized.contains("بريدي"))) ||
                    (acc.type == AccountType.SAVINGS && (normalized.contains("savings") || normalized.contains("توفير") || normalized.contains("ادخار")))
            }

            if (matched != null) {
                return "رصيد حسابك *${matched.name}* (${accountTypeLabel(matched.type)}) هو: **${matched.balance} ${matched.currency}**."
            }

            val totalBalance = accounts.sumOf { it.balance }
            val currency = accounts.firstOrNull()?.currency ?: "دج"
            if (isBalanceInquiry && !normalized.contains("تفاصيل") && !normalized.contains("كل") && !normalized.contains("جميع")) {
                return "إجمالي رصيد محفظتك هو: **$totalBalance $currency**.\n\nيمكنني أيضاً عرض تفاصيل كل حساب على حدة عند الطلب."
            }
            val sb = StringBuilder("إجمالي رصيد محفظتك هو: **$totalBalance $currency**.\n\nتفاصيل الحسابات:\n")
            accounts.forEach { acc ->
                sb.append("- *${acc.name}* (${accountTypeLabel(acc.type)}): **${acc.balance} ${acc.currency}**\n")
            }
            return sb.toString()
        }

        if (normalized.contains("category") || normalized.contains("فئة") || normalized.contains("تصنيف")) {
            val categories = categoryRepository.getAllCategories().first()
            if (categories.isEmpty()) return "لا توجد فئات مسجلة حالياً."
            return buildString {
                append("الفئات المتوفرة:\n")
                categories.filter { it.parentId == null }.forEach { append("- ${it.name} (${it.type})\n") }
            }
        }

        if (normalized.contains("budget") || normalized.contains("ميزانية") || normalized.contains("أهداف")) {
            val goals = budgetGoalRepository.getAllBudgetGoals().first()
            if (goals.isEmpty()) return "لا توجد ميزانيات محددة حالياً."
            return buildString {
                append("أهداف الميزانية:\n")
                goals.forEach { append("- ${it.title}: الحد **${it.amountLimit} DZD**، المنفق **${it.spentAmount} DZD**\n") }
            }
        }

        if (ADD_INTENT_REGEX.containsMatchIn(normalized)) {
            val amount = AlgerianCurrencyParser.parseFirstAmountDzd(prompt)
                ?: NUMBER_REGEX.find(normalized)?.value?.toDoubleOrNull()
                ?: 150.0
            val accounts = accountRepository.getAllAccounts().first()
            val categories = categoryRepository.getAllCategories().first()
            val accountId = accounts.firstOrNull()?.id ?: return "ليس لديك أي حسابات مسجلة حالياً."
            val id = transactionRepository.insertTransaction(
                Transaction(
                    amount = amount,
                    type = TransactionType.EXPENSE,
                    categoryId = categories.firstOrNull()?.id,
                    accountId = accountId,
                    note = "AI generated transaction from: $prompt",
                    date = System.currentTimeMillis(),
                    occurredAt = System.currentTimeMillis()
                )
            )
            onToolCreatedTransaction?.invoke()
            return "تم تسجيل معاملة تجريبية بقيمة **$amount DZD** (ID: $id)."
        }

        return "قداشّ — المساعد المالي الذكي: يمكنني مساعدتك في إدارة حساباتك ومعاملاتك وميزانيتك."
    }

    private fun accountTypeLabel(type: AccountType): String = when (type) {
        AccountType.BARIDIMOB -> "بريدي موب"
        AccountType.CCP -> "CCP"
        AccountType.CASH -> "نقدي"
        AccountType.BANK -> "بنك"
        AccountType.SAVINGS -> "توفير"
        AccountType.WALLET -> "محفظة"
        AccountType.OTHER -> "أخرى"
    }

    companion object {
        private val ADD_INTENT_REGEX = Regex("(?:^|\\s)(?:add|insert|إضافة|أضف|اضف|سجّل)(?:\\s|$)")
        private val NUMBER_REGEX = Regex("\\d+(?:\\.\\d+)?")
    }
}
