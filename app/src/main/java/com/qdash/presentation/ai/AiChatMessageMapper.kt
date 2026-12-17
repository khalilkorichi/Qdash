package com.qdash.presentation.ai

import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.ChatSender
import com.qdash.domain.model.AiChatMessage as DomainChatMessage

/**
 * Maps persisted Room chat rows into UI messages while preserving unchanged instances and
 * active inline draft edits so Compose skips unnecessary recompositions.
 */
internal object AiChatMessageMapper {

    suspend fun map(
        dbMessages: List<DomainChatMessage>,
        previousMessages: List<AiChatMessage>,
        accounts: List<Account>,
        categories: List<Category>,
        parser: AiChatReplyParser
    ): List<AiChatMessage> {
        val previousById = previousMessages.associateBy { it.id }
        val categoriesById = categories.associateBy { it.id }
        val accountsById = accounts.associateBy { it.id }
        var lastUserPrompt: String? = null
        var turnSmartBoxAssigned = false

        return dbMessages.map { msg ->
            val isAiMessage = msg.sender == ChatSender.AI
            if (!isAiMessage) {
                lastUserPrompt = msg.message
                turnSmartBoxAssigned = false
            }

            val msgIdStr = msg.id.toString()
            val prev = previousById[msgIdStr]
            val rawMessage = msg.message
            val formattedText = if (rawMessage.contains("[NEXT]")) {
                rawMessage.replace("[NEXT]", "\n\n").trim()
            } else {
                rawMessage.trim()
            }

            if (!isAiMessage && prev != null && prev.isUser && prev.timestamp == msg.timestamp && prev.text == formattedText) {
                return@map prev
            }

            val boxType = if (isAiMessage && !turnSmartBoxAssigned) {
                parser.resolveSmartBoxType(lastUserPrompt, rawMessage, accounts)
            } else SmartBoxType.NONE

            val isDraftConfirmed = msg.draftStatus == "CONFIRMED"
            val isDraftCancelled = msg.draftStatus == "CANCELLED"

            if (isAiMessage && boxType == SmartBoxType.NONE && prev != null && !prev.isUser &&
                prev.timestamp == msg.timestamp &&
                prev.isConfirmed == isDraftConfirmed &&
                prev.isCancelled == isDraftCancelled &&
                prev.text == formattedText &&
                !prev.hasSmartAiContent()
            ) {
                return@map prev
            }

            val draftTx = if (boxType == SmartBoxType.TRANSACTION_DRAFT) {
                parser.parseDraftTransactionFromText(rawMessage, accounts, categories)
                    ?: lastUserPrompt?.let { parser.parseDraftTransactionFromText(it, accounts, categories) }
            } else null

            val transferDraft = if (boxType == SmartBoxType.TRANSFER_DRAFT) {
                parser.parseTransferDraftFromText(rawMessage, accounts)
                    ?: lastUserPrompt?.let { parser.parseTransferDraftFromText(it, accounts) }
            } else null

            val walletSnapshot = if (boxType == SmartBoxType.WALLET_BALANCE) parser.buildWalletSnapshot(accounts) else null
            val recentActivity = if (boxType == SmartBoxType.RECENT_ACTIVITY) parser.getRecentActivitySummary() else null
            val walletDistribution = if (boxType == SmartBoxType.WALLET_DISTRIBUTION) parser.getWalletDistributionSuggestion() else null
            val lowBalanceAlert = if (boxType == SmartBoxType.LOW_BALANCE_ALERT) parser.evaluateLowBalanceAlerts() else null
            val selectedAccountDetails = if (boxType == SmartBoxType.SELECTED_ACCOUNT) {
                parser.buildSelectedAccountDetails(lastUserPrompt ?: rawMessage, accounts)
            } else null

            val quickImpactPreview = if (isAiMessage && draftTx != null && !isDraftConfirmed && !isDraftCancelled) {
                parser.getQuickImpactPreview(draftTx.amount, draftTx.type, draftTx.categoryId, draftTx.accountId)
                    .takeIf { it.budgetLimit != null || it.goalName != null || it.debtName != null }
            } else null

            if (draftTx != null || transferDraft != null || walletSnapshot != null ||
                recentActivity != null || walletDistribution != null ||
                lowBalanceAlert != null || selectedAccountDetails != null
            ) {
                turnSmartBoxAssigned = true
            }

            val keepEdits = prev != null && !isDraftConfirmed && !isDraftCancelled
            val resolvedCategoryId = (if (keepEdits) prev.editedCategoryId else null) ?: draftTx?.categoryId
            val resolvedAccountId = (if (keepEdits) prev.editedAccountId else null) ?: draftTx?.accountId
            AiChatMessage(
                id = msgIdStr,
                text = formattedText,
                isUser = !isAiMessage,
                timestamp = msg.timestamp,
                draftTransaction = draftTx,
                editedAmount = if (keepEdits) prev.editedAmount else null,
                editedType = if (keepEdits) prev.editedType else null,
                editedNote = if (keepEdits) prev.editedNote else null,
                editedCategoryId = if (keepEdits) prev.editedCategoryId else null,
                editedAccountId = if (keepEdits) prev.editedAccountId else null,
                categoryName = resolvedCategoryId?.let { categoriesById[it]?.name } ?: "غير محدد",
                accountName = resolvedAccountId?.let { accountsById[it]?.name } ?: "غير محدد",
                isConfirmed = isDraftConfirmed,
                isCancelled = isDraftCancelled,
                walletSnapshot = walletSnapshot,
                recentActivitySummary = recentActivity,
                walletDistributionSuggestion = walletDistribution,
                lowBalanceAlertState = lowBalanceAlert,
                transferDraftState = transferDraft,
                selectedAccountDetailsState = selectedAccountDetails,
                quickImpactPreviewState = quickImpactPreview,
                editedTransferAmount = if (keepEdits) prev.editedTransferAmount else null,
                editedTransferFromAccountId = if (keepEdits) prev.editedTransferFromAccountId else null,
                editedTransferToAccountId = if (keepEdits) prev.editedTransferToAccountId else null,
                editedTransferNote = if (keepEdits) prev.editedTransferNote else null,
                transferFromAccountName = transferDraft?.fromAccountId?.let { accountsById[it]?.name } ?: "غير محدد",
                transferToAccountName = transferDraft?.toAccountId?.let { accountsById[it]?.name } ?: "غير محدد",
                isTransferConfirmed = isDraftConfirmed,
                isTransferCancelled = isDraftCancelled,
                editedLowBalanceLimit = prev?.editedLowBalanceLimit
            )
        }
    }
}
