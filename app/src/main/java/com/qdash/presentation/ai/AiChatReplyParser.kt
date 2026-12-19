package com.qdash.presentation.ai

import com.qdash.domain.ai.AlgerianCurrencyParser
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.Category
import com.qdash.domain.model.LowBalanceAlertState
import com.qdash.domain.model.QuickImpactPreviewState
import com.qdash.domain.model.RecentActivitySummary
import com.qdash.domain.model.SelectedAccountDetailsState
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.model.TransferDraftState
import com.qdash.domain.model.WalletDistributionSuggestion
import com.qdash.domain.repository.SavingRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.ai.EvaluateLowBalanceAlertsUseCase
import com.qdash.domain.usecase.ai.GetQuickImpactPreviewUseCase
import com.qdash.domain.usecase.ai.GetRecentActivitySummaryUseCase
import com.qdash.domain.usecase.ai.GetWalletDistributionUseCase
import kotlinx.coroutines.flow.first

enum class SmartBoxType {
    NONE,
    TRANSFER_DRAFT,
    TRANSACTION_DRAFT,
    SELECTED_ACCOUNT,
    RECENT_ACTIVITY,
    WALLET_DISTRIBUTION,
    LOW_BALANCE_ALERT,
    WALLET_BALANCE
}

class AiChatReplyParser(
    private val transactionRepository: TransactionRepository,
    private val savingRepository: SavingRepository,
    private val getRecentActivitySummaryUseCase: GetRecentActivitySummaryUseCase,
    private val getWalletDistributionUseCase: GetWalletDistributionUseCase,
    private val evaluateLowBalanceAlertsUseCase: EvaluateLowBalanceAlertsUseCase,
    private val getQuickImpactPreviewUseCase: GetQuickImpactPreviewUseCase
) {
    fun resolveSmartBoxType(
        userPrompt: String?,
        aiReply: String,
        accounts: List<Account>
    ): SmartBoxType = AiSmartBoxResolver.resolve(
        userPrompt = userPrompt,
        aiReply = aiReply,
        accounts = accounts,
        parseAmount = ::parseDarijaAmount,
        isSelectedAccount = ::isSelectedAccountDetailsReply,
        isRecentActivity = ::isRecentActivityReply,
        isWalletDistribution = ::isWalletDistributionReply,
        isLowBalanceAlert = ::isLowBalanceAlertReply
    )

    fun isRecentActivityReply(text: String): Boolean {
        val lower = text.lowercase()
        return ACTIVITY_MARKERS.any { lower.contains(it) }
    }

    fun isWalletDistributionReply(text: String): Boolean {
        val lower = text.lowercase()
        return DISTRIBUTION_MARKERS.any { lower.contains(it) }
    }

    fun isLowBalanceAlertReply(text: String): Boolean {
        val lower = text.lowercase()
        return ALERT_MARKERS.any { lower.contains(it) }
    }

    fun isSelectedAccountDetailsReply(text: String, accounts: List<Account>): Boolean {
        val lower = text.lowercase()
        val hasMarker = DETAILS_MARKERS.any { lower.contains(it) } || lower.contains("رصيد")
        return hasMarker && findAccountMention(lower, accounts) != null
    }

    fun buildWalletSnapshot(accounts: List<Account>): WalletSnapshot {
        val activeAccounts = accounts.filter { it.isActive && !it.isArchived }
        val dzdOnly = activeAccounts.all { it.currency.equals("DZD", ignoreCase = true) || it.currency.isBlank() }
        val totalBalance = if (dzdOnly) activeAccounts.sumOf { it.balance }
        else activeAccounts.filter { it.currency.equals("DZD", ignoreCase = true) || it.currency.isBlank() }.sumOf { it.balance }
        val items = activeAccounts.map { acc ->
            AccountBalanceItem(
                id = acc.id,
                name = acc.name,
                typeLabel = accountTypeLabel(acc.type),
                balance = acc.balance,
                currency = acc.currency.ifBlank { "DZD" },
                color = acc.color
            )
        }
        val displayCurrency = activeAccounts.firstOrNull()?.currency?.takeIf { it.isNotBlank() && dzdOnly } ?: "DZD"
        return WalletSnapshot(totalBalance = totalBalance, currency = displayCurrency, accounts = items)
    }

    fun parseTransferDraftFromText(text: String, accounts: List<Account>): TransferDraftState? {
        val activeAccounts = accounts.filter { !it.isArchived }.ifEmpty { accounts }
        if (activeAccounts.size < 2) return null

        val lower = normalizeArabicDigits(text).lowercase()
        if (!TRANSFER_INTENT_REGEX.containsMatchIn(lower)) return null

        val amount = parseDarijaAmount(text) ?: return null
        if (amount <= 0.0) return null

        val (fromAcc, toAcc) = resolveTransferDirection(lower, activeAccounts)
        val resolvedFrom = fromAcc ?: activeAccounts.firstOrNull() ?: return null
        val resolvedTo = toAcc?.takeIf { it.id != resolvedFrom.id }
            ?: activeAccounts.firstOrNull { it.id != resolvedFrom.id }
            ?: return null

        return TransferDraftState(
            amount = amount,
            fromAccountId = resolvedFrom.id,
            toAccountId = resolvedTo.id,
            note = "تحويل عبر المساعد الذكي",
            fromAccountName = resolvedFrom.name,
            toAccountName = resolvedTo.name
        )
    }

    suspend fun buildSelectedAccountDetails(text: String, accounts: List<Account>): SelectedAccountDetailsState? {
        val active = accounts.filter { !it.isArchived }.ifEmpty { accounts }
        val matched = findAccountMention(text.lowercase(), active) ?: return null
        val recentTxs = transactionRepository.getTransactionsByAccount(matched.id)
            .first()
            .sortedByDescending { it.date }
            .take(3)
        val goals = savingRepository.getAllSavingGoals()
            .first()
            .filter { it.accountId == matched.id && !it.isCompleted }

        return SelectedAccountDetailsState(
            account = matched,
            recentTransactions = recentTxs,
            activeGoals = goals
        )
    }

    fun parseDarijaAmount(text: String): Double? {
        return parseDarijaAmountStatic(text)
    }

    fun findCategoryByKeywords(text: String, categories: List<Category>, type: TransactionType): Category? {
        val typed = categories.filter { it.type.name == type.name }.ifEmpty { categories }
        val clean = text.lowercase()

        // Prefer exact category name containment first (subcategories prioritized over roots)
        val sortedBySpecificity = typed.sortedByDescending { (if (it.parentId != null) 100 else 0) + it.name.length }
        sortedBySpecificity.firstOrNull { cat ->
            val name = cat.name.trim().lowercase()
            name.length >= 2 && clean.contains(name)
        }?.let { return it }

        val targetGroup = KEYWORD_GROUPS.firstOrNull { (_, keywords) ->
            keywords.any { clean.contains(it) }
        }
        if (targetGroup != null) {
            val (categoryHints, keywords) = targetGroup
            sortedBySpecificity.firstOrNull { cat ->
                val name = cat.name.lowercase()
                categoryHints.any { name.contains(it) } || keywords.any { name.contains(it) }
            }?.let { return it }
        }

        return typed.firstOrNull()
    }

    fun parseDraftTransactionFromText(text: String, accounts: List<Account>, categories: List<Category>): Transaction? {
        val activeAccounts = accounts.filter { !it.isArchived }.ifEmpty { accounts }
        val defaultAccount = activeAccounts.firstOrNull { it.isDefault } ?: activeAccounts.firstOrNull() ?: return null

        val lower = normalizeArabicDigits(text).lowercase()
        val containsKeywords = DRAFT_TRIGGER_KEYWORDS.any { lower.contains(it) }
        if (!containsKeywords) return null

        val amount = parseDarijaAmount(text) ?: return null
        if (amount <= 0.0) return null

        val type = when {
            isIncomeText(lower) -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val extractedNote = extractNote(text)
        val category = findCategoryByKeywords(text, categories, type)
        val mentionedAccount = findAccountMention(lower, activeAccounts) ?: defaultAccount

        return Transaction(
            amount = amount,
            type = type,
            categoryId = category?.id,
            accountId = mentionedAccount.id,
            note = extractedNote,
            isDebit = type != TransactionType.INCOME,
            date = System.currentTimeMillis(),
            occurredAt = System.currentTimeMillis()
        )
    }

    suspend fun getQuickImpactPreview(amount: Double, type: TransactionType, categoryId: Long?, accountId: Long?): QuickImpactPreviewState =
        getQuickImpactPreviewUseCase(amount, type, categoryId, accountId)

    suspend fun getRecentActivitySummary(): RecentActivitySummary = getRecentActivitySummaryUseCase()
    suspend fun getWalletDistributionSuggestion(): WalletDistributionSuggestion = getWalletDistributionUseCase()
    suspend fun evaluateLowBalanceAlerts(): LowBalanceAlertState = evaluateLowBalanceAlertsUseCase()

    private fun resolveTransferDirection(lower: String, accounts: List<Account>): Pair<Account?, Account?> {
        val fromIdx = FROM_REGEX.find(lower)?.range?.last
        val toIdx = TO_REGEX.find(lower)?.range?.last
        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
            val fromSegment = if (fromIdx < toIdx) lower.substring(fromIdx + 1, toIdx) else lower.substring(fromIdx + 1)
            val toSegment = if (toIdx < fromIdx) lower.substring(toIdx + 1, fromIdx) else lower.substring(toIdx + 1)
            val fromAcc = findAccountMention(fromSegment, accounts)
            val toAcc = findAccountMention(toSegment, accounts.filter { it.id != fromAcc?.id })
            if (fromAcc != null || toAcc != null) return fromAcc to toAcc
        }
        val orderedMentions = accounts
            .mapNotNull { acc -> firstMentionIndex(lower, acc)?.let { it to acc } }
            .sortedBy { it.first }
            .map { it.second }
        return orderedMentions.getOrNull(0) to orderedMentions.getOrNull(1)
    }

    private fun findAccountMention(lower: String, accounts: List<Account>): Account? {
        return accounts
            .mapNotNull { acc -> firstMentionIndex(lower, acc)?.let { it to acc } }
            .minByOrNull { it.first }
            ?.second
    }

    private fun firstMentionIndex(lower: String, account: Account): Int? {
        val aliases = buildList {
            val name = account.name.trim().lowercase()
            if (name.length >= 2) add(name)
            when (account.type) {
                AccountType.BARIDIMOB -> addAll(listOf("بريدي موب", "بريديموب", "baridimob"))
                AccountType.CCP -> addAll(listOf("ccp", "سي سي بي", "البريد", "بريد", "البوسط", "البوسطة", "لابوسط", "la poste", "الذهبية", "dahabia"))
                AccountType.CASH -> addAll(listOf("كاش", "نقدي", "نقدا", "نقداً", "نقد", "جيبي", "الجيب", "اسبيس", "espece", "espèce", "cash"))
                AccountType.BANK -> addAll(listOf("بنك", "البنك", "bank"))
                AccountType.SAVINGS -> addAll(listOf("توفير", "ادخار", "التوفير", "الادخار", "savings"))
                AccountType.WALLET -> addAll(listOf("محفظة", "wallet"))
                AccountType.OTHER -> Unit
            }
        }
        return aliases.mapNotNull { alias ->
            val idx = lower.indexOf(alias)
            if (idx >= 0) idx else null
        }.minOrNull()
    }

    private fun isIncomeText(lower: String): Boolean {
        if (INCOME_STRONG_KEYWORDS.any { lower.contains(it) }) return true
        // In Algerian Darija, "خلصت" means "I paid" unless paired with salary/payment-received cues.
        if (lower.contains("خلصت") && (lower.contains("شهرية") || lower.contains("راتب") || lower.contains("الشهرية") || lower.contains("من العمل"))) {
            return true
        }
        if ((lower.contains("ضيف") || lower.contains("حط") || lower.contains("أضف") || lower.contains("اضف")) &&
            (lower.contains("في المحفظة") || lower.contains("إلى المحفظة") || lower.contains("الى المحفظة") ||
                lower.contains("في الحساب") || lower.contains("إلى الحساب") || lower.contains("الى الحساب") ||
                lower.contains("في الرصيد") || lower.contains("إلى الرصيد") || lower.contains("الى الرصيد") ||
                lower.contains("في الكونت") || lower.contains("في بريدي"))
        ) {
            return true
        }
        return false
    }

    private fun extractNote(text: String): String {
        val normalized = normalizeArabicDigits(text)
        for (keyword in NOTE_KEYWORDS) {
            val idx = normalized.indexOf(keyword)
            if (idx >= 0) {
                var rest = normalized.substring(idx + keyword.length).trim()
                // Strip leading amount + currency (including spoken Algerian centimes) if user wrote "صرفت 500 دج قهوة" or "صرفت خمسين ألف قهوة"
                rest = rest.removePrefix("مصروفاً ").removePrefix("مصروفا ").removePrefix("مصروف ")
                    .removePrefix("دخلاً ").removePrefix("دخلا ").removePrefix("دخل ")
                    .removePrefix("مبلغ ").removePrefix("بـ").trim()
                val leadingMention = AlgerianCurrencyParser.extractMentions(rest).firstOrNull { it.startIndex <= 2 }
                rest = if (leadingMention != null) {
                    rest.substring(leadingMention.endIndex).trim()
                } else {
                    LEADING_AMOUNT_REGEX.replaceFirst(rest, "").trim()
                }
                rest = rest.removePrefix("على ").removePrefix("في ").removePrefix("في\u00A0").removePrefix("لـ").removePrefix("تاع ").trim()
                val endMatch = NOTE_STOP_REGEX.find(rest)
                val rawNote = (if (endMatch != null) rest.substring(0, endMatch.range.first) else rest).trim()
                if (rawNote.length >= 2) return rawNote.take(48)
            }
        }
        return "عملية مالية"
    }

    private fun accountTypeLabel(type: AccountType): String = when (type) {
        AccountType.BANK -> "بنك"
        AccountType.CCP -> "CCP"
        AccountType.BARIDIMOB -> "بريدي موب"
        AccountType.CASH -> "نقداً"
        AccountType.SAVINGS -> "ادخار"
        AccountType.WALLET -> "محفظة"
        AccountType.OTHER -> "أخرى"
    }

    companion object {
        private val FROM_REGEX = Regex("""(?:^|\s)(?:من|from)\s+""", RegexOption.IGNORE_CASE)
        private val TO_REGEX = Regex("""(?:^|\s)(?:إلى|الى|لـ|to)\s+""", RegexOption.IGNORE_CASE)
        private val TRANSFER_INTENT_REGEX = Regex("""(?:^|\s)(?:حوّل|حول|تحويل|انقل|نقل\s+مبلغ|مسودة\s+تحويل|ابعث|ابعت|فيري|فيرمون|virement|transfer)(?:\s|$)""", RegexOption.IGNORE_CASE)
        private val LEADING_AMOUNT_REGEX = Regex("""^(?:مصروف(?:اً|ا)?|دخل(?:اً|ا)?|مبلغ|بـ|ب\s+)?\s*\d+(?:\.\d+)?\s*(?:دج|د\.ج|دينار|da|dzd|ألف|الف|آلاف|الاف|مليون|ملايين|فرنك|دورو)?\s*""", RegexOption.IGNORE_CASE)
        private val NOTE_STOP_REGEX = Regex("""[.\n,،؛!]|(?:\s+(?:بـ|بمبلغ|بقيمة|من\s+حساب|في\s+حساب))|(?:\s+\d)""")

        private val ACTIVITY_MARKERS = listOf(
            "آخر المعاملات", "آخر معاملات", "آخر حركة", "آخر الحركات", "النشاط الأخير",
            "المعاملات الأخيرة", "سجل المعاملات", "تاريخ المعاملات", "الحركات الأخيرة",
            "المعاملات السابقة", "سجل الإنفاق",
            "recent activity", "last transactions", "recent transactions", "transaction history"
        )
        private val DISTRIBUTION_MARKERS = listOf(
            "توزيع المحفظة", "توزيع أموالك", "توزيع أموالي", "توزيع الحسابات", "نسبة توزيع",
            "كيف تتوزع", "توزيع أرصدتك", "نسبة كل حساب", "توزيع مدخراتك", "توزيع ثروتك",
            "wallet distribution", "portfolio distribution", "fund allocation"
        )
        private val ALERT_MARKERS = listOf(
            "رصيد منخفض", "الأرصدة المنخفضة", "تنبيه رصيد", "حد الرصيد", "تنبيه الرصيد",
            "رصيد ضعيف", "تحذير رصيد", "الحساب منخفض", "تحت الحد",
            "low balance", "balance alert", "minimum balance", "balance warning"
        )
        private val DETAILS_MARKERS = listOf(
            "تفاصيل الحساب", "معلومات الحساب", "كشف الحساب", "account details",
            "رصيد حساب", "رصيد الحساب", "تفاصيل حساب", "معلومات عن حساب", "بيانات الحساب"
        )
        private val DRAFT_TRIGGER_KEYWORDS = listOf(
            "مسودة", "سجل", "سجّل", "قيّد", "قيد", "أضف", "اضف", "ضيف", "ضيفلي", "زيد", "زيدلي",
            "شريت", "اشتريت", "صرفت", "أنفقت", "انفقت", "دفعت", "سلكت", "مديت", "عطيت", "خسرت", "قضيت", "فليكسيت",
            "دخلت", "دخللي", "دخلولي", "دخلتلي", "جاتني", "وصلتني", "أودعت", "اودعت", "استلمت", "قبضت", "خلصت", "تخلصت",
            "حط", "حطلي", "حطيت", "نحي", "نحيلي", "نحيت", "جبدت", "سحبت", "خصمت", "خرجت", "بعت",
            "سنتيم", "سونتيم", "مليون", "ملايين", "ملاين", "لاف", "فرنك", "دورو", "دج", "دينار"
        )
        private val INCOME_STRONG_KEYWORDS = listOf(
            "راتب", "الراتب", "شهرية", "الشهرية", "مدخول", "دخل", "وارد", "دخلولي", "دخلتلي",
            "جاتني", "وصلتني", "أودعت", "اودعت", "استلمت", "قبضت", "خلصوني", "تخلصت",
            "بعت", "رجعولي", "ردولي", "ربحت", "أرباح", "منحة", "رابال", "بريم", "كوميسيون", "خلاص الشهر", "income"
        )
        private val NOTE_KEYWORDS = listOf(
            "شريت", "اشتريت", "صرفت", "أنفقت", "انفقت", "دفعت", "سلكت", "مديت", "عطيت", "خسرت", "قضيت", "خلصت",
            "فليكسيت", "حطلي", "حطيت", "حط", "نحيلي", "نحي", "جبدت", "سحبت", "بعت",
            "سجّل", "سجل", "قيّد", "قيد", "أضف", "اضف", "ضيفلي", "ضيف", "زيدلي", "زيد",
            "لشراء", "مقابل", "بخصوص", "شراء"
        )
        private val KEYWORD_GROUPS = listOf(
            listOf("مواصلات", "وقود", "تاكسي", "نقل") to listOf("مازوت", "توموبيل", "طوموبيل", "ترونسبور", "كار", "طاكسي", "تاكسي", "ياسير", "بنزين", "ليسونس", "ايسونس", "نفطال", "سيارة", "حافلة", "ترامواي"),
            listOf("طعام", "بقالة", "مطاعم", "أكل") to listOf("حليب", "خبز", "قضيان", "مارشي", "سوبيرات", "ماكلة", "مطعم", "قهوة", "شاي", "عشاء", "غداء", "فطور", "سوبرماركت", "خضار", "فواكه", "بقالة", "بوشي", "قرنطيطة", "محاجب"),
            listOf("فواتير", "إنترنت", "فليكسي", "شحن") to listOf("تريسيتي", "سونلغاز", "ماء", "سيال", "غاز", "فليكسي", "انترنت", "كونيكسيو", "adsl", "فاتورة", "كهرباء", "هاتف"),
            listOf("صحة", "صيدلية") to listOf("فرماسي", "صيدلية", "دواء", "طبيب", "عيادة", "تحاليل", "كشف"),
            listOf("ملابس", "تسوق", "قش") to listOf("حوايج", "قش", "لبسة", "سباط", "حذاء", "مشتريات", "تليفون", "ملابس"),
            listOf("راتب", "منح", "عمل") to listOf("شهرية", "راتب", "بريم", "فريلانس", "بريكول", "منحة", "مردودية")
        )

        fun normalizeArabicDigits(input: String): String = AlgerianCurrencyParser.normalizeDigits(input)

        /**
         * Parses Algerian Darja (centimes-based) and standard DZD amounts into Dinars (DZD).
         * Respects explicit "دينار/دج" suffixes so "5 آلاف دينار" parses as 5,000 DZD (not 50 DZD).
         */
        fun parseDarijaAmountStatic(text: String): Double? = AlgerianCurrencyParser.parseFirstAmountDzd(text)
    }
}
