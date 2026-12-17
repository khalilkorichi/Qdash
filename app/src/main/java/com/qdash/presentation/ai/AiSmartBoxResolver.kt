package com.qdash.presentation.ai

import com.qdash.domain.model.Account

/**
 * Pure, stateless single-winner smart box intent classifier.
 * Inspects BOTH user intent and AI reply text so analytical responses never
 * trigger fake transaction drafts or duplicated balance cards.
 */
object AiSmartBoxResolver {

    fun resolve(
        userPrompt: String?,
        aiReply: String,
        accounts: List<Account>,
        parseAmount: (String) -> Double?,
        isSelectedAccount: (String, List<Account>) -> Boolean,
        isRecentActivity: (String) -> Boolean,
        isWalletDistribution: (String) -> Boolean,
        isLowBalanceAlert: (String) -> Boolean
    ): SmartBoxType {
        val promptLower = userPrompt?.trim()?.lowercase().orEmpty()
        val replyLower = aiReply.trim().lowercase()

        val explicitDraftConfirmationInReply = listOf(
            "مسودة معاملة", "معاملة مقترحة", "تأكيد المعاملة", "هل تريد تأكيد",
            "سأقوم بتسجيل", "تم فهم المعاملة", "مسودة مصروف", "مسودة دخل",
            "transaction draft", "proposed transaction", "confirm transaction"
        ).any { replyLower.contains(it) }

        val explicitTransferInReply = listOf(
            "مسودة تحويل", "تحويل مقترح", "تأكيد التحويل", "سأقوم بتحويل",
            "transfer draft", "proposed transfer", "confirm transfer"
        ).any { replyLower.contains(it) }

        val isAnalyticalUserPrompt = promptLower.isNotBlank() && listOf(
            "حلل", "تحليل", "تقرير", "ملخص", "لخص", "لخّص", "نصيحة", "نصائح", "قارن", "مقارنة",
            "كم صرفت", "شحال صرفت", "قداش صرفت", "شحال خسرت", "قداش خسرت", "شحال دخلت",
            "واش صرفت", "وين راحو", "كم أنفقت", "كيفاش نوفر", "كيفاش نخبي", "كيف أوفر", "لماذا", "علاش", "أسباب",
            "analyze", "analysis", "report", "summary", "advice", "compare"
        ).any { promptLower.contains(it) }

        val userWantsTransfer = promptLower.isNotBlank() && !isAnalyticalUserPrompt && listOf(
            "حول ", "حوّل ", "تحويل ", "انقل ", "نقل مبلغ", "ابعث ", "ابعت ", "فيري ", "فيرمون ", "virement ", "transfer "
        ).any { promptLower.contains(it) } && parseAmount(promptLower) != null && accounts.size >= 2

        val isAboutPhrase = promptLower.contains("نصائح حول ") || promptLower.contains("معلومات حول ") || promptLower.contains("سؤال حول ")

        val userWantsRecordTransaction = promptLower.isNotBlank() && !isAnalyticalUserPrompt && !isAboutPhrase && listOf(
            "سجل ", "سجّل ", "قيد ", "قيّد ", "أضف ", "اضف ", "ضيف ", "ضيفلي ", "زيد ", "زيدلي ",
            "شريت ", "اشتريت ", "صرفت ", "دفعت ", "سلكت ", "مديت ", "عطيت ", "خسرت ", "قضيت ", "فليكسيت ",
            "أودعت ", "اودعت ", "استلمت ", "قبضت ", "خلصت ", "تخلصت ", "دخلت ", "دخللي ", "دخلولي ", "دخلتلي ",
            "جاتني ", "وصلتني ", "حط ", "حطلي ", "حطيت ", "نحي ", "نحيلي ", "جبدت ", "خرجت ",
            "add ", "record "
        ).any { promptLower.contains(it) } && parseAmount(promptLower) != null

        if (explicitTransferInReply || (userWantsTransfer && !isAboutPhrase)) {
            return SmartBoxType.TRANSFER_DRAFT
        }
        if (explicitDraftConfirmationInReply || userWantsRecordTransaction) {
            return SmartBoxType.TRANSACTION_DRAFT
        }
        if (promptLower.isNotBlank() && isSelectedAccount(promptLower, accounts)) {
            return SmartBoxType.SELECTED_ACCOUNT
        }
        if ((promptLower.isNotBlank() && isRecentActivity(promptLower)) ||
            (promptLower.isBlank() && isRecentActivity(replyLower))
        ) {
            return SmartBoxType.RECENT_ACTIVITY
        }
        if ((promptLower.isNotBlank() && isWalletDistribution(promptLower)) ||
            (promptLower.isBlank() && isWalletDistribution(replyLower))
        ) {
            return SmartBoxType.WALLET_DISTRIBUTION
        }
        if ((promptLower.isNotBlank() && isLowBalanceAlert(promptLower)) ||
            (promptLower.isBlank() && isLowBalanceAlert(replyLower))
        ) {
            return SmartBoxType.LOW_BALANCE_ALERT
        }

        val strictBalanceMarkers = listOf(
            "كم رصيدي", "شحال رصيدي", "شحال راهو رصيدي", "شحال راه رصيدي", "شحال في رصيدي",
            "قداش رصيدي", "قداش عندي", "شحال عندي", "شحال عندي دراهم", "شحال عندي سوارد",
            "شحال بقالي", "شحال في الكونت", "رصيدي الإجمالي", "إجمالي رصيد",
            "إجمالي أرصدتي", "أرصدتي", "رصيد المحفظة", "رصيد محفظتي", "مجموع أرصدتي",
            "كم في حسابي", "كم في محفظتي", "عرض الأرصدة", "كل حساباتي",
            "my balance", "total balance", "wallet balance", "my accounts"
        )
        if ((promptLower.isNotBlank() && strictBalanceMarkers.any { promptLower.contains(it) }) ||
            (promptLower.isBlank() && listOf("إجمالي رصيد المحفظة", "رصيدك الإجمالي", "مجموع أرصدة").any { replyLower.contains(it) })
        ) {
            return SmartBoxType.WALLET_BALANCE
        }

        return SmartBoxType.NONE
    }
}
