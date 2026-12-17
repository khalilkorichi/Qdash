package com.qdash.presentation.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.core.preferences.PreferencesManager
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.AiVoiceState
import com.qdash.domain.model.ChatSender
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.AiRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.SavingRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.ai.EvaluateLowBalanceAlertsUseCase
import com.qdash.domain.usecase.ai.GetQuickImpactPreviewUseCase
import com.qdash.domain.usecase.ai.GetRecentActivitySummaryUseCase
import com.qdash.domain.usecase.ai.GetWalletDistributionUseCase
import com.qdash.domain.usecase.transfer.TransferBetweenAccountsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AiChatViewModel(
    internal val aiRepository: AiRepository,
    internal val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    internal val preferencesManager: PreferencesManager,
    private val getRecentActivitySummaryUseCase: GetRecentActivitySummaryUseCase,
    private val getWalletDistributionUseCase: GetWalletDistributionUseCase,
    internal val evaluateLowBalanceAlertsUseCase: EvaluateLowBalanceAlertsUseCase,
    private val getQuickImpactPreviewUseCase: GetQuickImpactPreviewUseCase,
    internal val transferBetweenAccountsUseCase: TransferBetweenAccountsUseCase,
    private val savingRepository: SavingRepository
) : ViewModel() {

    internal val _uiState = MutableStateFlow(AiChatUiState())
    val uiState: StateFlow<AiChatUiState> = _uiState.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    internal val pendingDraftIds = mutableSetOf<String>()

    private val parser = AiChatReplyParser(
        transactionRepository = transactionRepository,
        savingRepository = savingRepository,
        getRecentActivitySummaryUseCase = getRecentActivitySummaryUseCase,
        getWalletDistributionUseCase = getWalletDistributionUseCase,
        evaluateLowBalanceAlertsUseCase = evaluateLowBalanceAlertsUseCase,
        getQuickImpactPreviewUseCase = getQuickImpactPreviewUseCase
    )

    internal val _voiceState = MutableStateFlow<AiVoiceState>(AiVoiceState.Idle)
    val voiceState: StateFlow<AiVoiceState> = _voiceState.asStateFlow()

    internal val _voiceText = MutableStateFlow("")
    val voiceText: StateFlow<String> = _voiceText.asStateFlow()

    internal var messagesCollectJob: Job? = null
    internal var sendMessageJob: Job? = null
    private var refreshCatalogJob: Job? = null
    private val modelTestJobs = mutableMapOf<String, Job>()
    private var didRestoreLastSession = false

    init {
        viewModelScope.launch {
            val initialSuggestions = aiRepository.getInitialSuggestions()
            _uiState.update { it.copy(suggestions = initialSuggestions) }
        }
        viewModelScope.launch {
            aiRepository.getAllSessionSummaries().collectLatest { summaries ->
                val titles = summaries.map { it.title }
                _uiState.update { it.copy(sessionSummaries = summaries, sessions = titles) }
                if (!didRestoreLastSession) {
                    didRestoreLastSession = true
                    val saved = preferencesManager.lastActiveAiSessionTitle
                    if (saved.isNotBlank() && saved in titles && _uiState.value.currentSessionTitle == NEW_SESSION_TITLE) {
                        _uiState.update { it.copy(currentSessionTitle = saved) }
                        loadSessionMessages(saved)
                    } else if (saved.isNotBlank() && saved !in titles) {
                        preferencesManager.lastActiveAiSessionTitle = ""
                    }
                }
            }
        }
        viewModelScope.launch {
            accountRepository.getAllAccounts().collectLatest { accountList ->
                _uiState.update { it.copy(accounts = accountList) }
            }
        }
        viewModelScope.launch {
            categoryRepository.getAllCategories().collectLatest { categoryList ->
                _uiState.update { it.copy(categories = categoryList) }
            }
        }
        viewModelScope.launch {
            preferencesManager.selectedAiModelFlow.collectLatest { modelId ->
                _uiState.update { it.copy(selectedModelId = modelId) }
            }
        }

        val keySources = aiRepository.getProviderKeySources()
        val initialAvailability = AiModelCatalog.ALL_MODELS.associate { model ->
            val src = keySources[model.provider] ?: AiKeySource.MISSING
            model.id to if (src == AiKeySource.MISSING) AiModelAvailability.REQUIRES_KEY else AiModelAvailability.UNKNOWN
        }
        val initialStatuses = AiProviderType.entries.associateWith { provider ->
            if ((keySources[provider] ?: AiKeySource.MISSING) == AiKeySource.MISSING) AiProviderStatus.NO_KEY
            else AiProviderStatus.UNKNOWN
        }
        _uiState.update {
            it.copy(
                selectedModelId = preferencesManager.selectedAiModel,
                providerKeySources = keySources,
                providerStatuses = initialStatuses,
                modelAvailability = initialAvailability,
                voiceAutoContinue = preferencesManager.voiceAutoContinue,
                voiceName = preferencesManager.voiceName,
                voiceSpeed = preferencesManager.voiceSpeed,
                voicePreferCloudHd = preferencesManager.voicePreferCloudHd,
                voicePreferCloudStt = preferencesManager.voicePreferCloudStt
            )
        }

        loadSessionMessages(NEW_SESSION_TITLE)
        generateProactiveInsights()
    }

    fun selectModel(modelId: String) {
        preferencesManager.selectedAiModel = modelId
        _uiState.update { it.copy(selectedModelId = preferencesManager.selectedAiModel, error = null) }
    }

    /**
     * Zero-quota catalog refresh via read-only GET /models endpoints.
     */
    fun checkModelAvailability() {
        refreshCatalogJob?.cancel()
        refreshCatalogJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingModels = true) }
            try {
                val result = aiRepository.fetchCatalogStatus()
                _uiState.update { state ->
                    state.copy(
                        isRefreshingModels = false,
                        providerStatuses = result.providerStatuses,
                        providerKeySources = result.keySources,
                        modelAvailability = state.modelAvailability + result.modelAvailability
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshingModels = false) }
            }
        }
    }

    /**
     * Probes a single exact model with no fallback and reports latency on success.
     */
    fun testSingleModel(modelId: String) {
        modelTestJobs[modelId]?.cancel()
        modelTestJobs[modelId] = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(modelAvailability = state.modelAvailability + (modelId to AiModelAvailability.CHECKING))
            }
            val result = aiRepository.testModel(modelId)
            val model = AiModelCatalog.resolveModel(modelId)
            _uiState.update { state ->
                result.fold(
                    onSuccess = { latency ->
                        state.copy(
                            modelAvailability = state.modelAvailability + (modelId to AiModelAvailability.AVAILABLE),
                            modelLatencyMs = state.modelLatencyMs + (modelId to latency),
                            providerStatuses = state.providerStatuses + (model.provider to AiProviderStatus.CONNECTED)
                        )
                    },
                    onFailure = { err ->
                        val nextStatus = when (err) {
                            is AiFailureException.AuthFailure -> AiModelAvailability.AUTH_ERROR
                            is AiFailureException.ConfigurationFailure -> AiModelAvailability.REQUIRES_KEY
                            else -> AiModelAvailability.UNAVAILABLE
                        }
                        val nextProviderStatus = when (err) {
                            is AiFailureException.AuthFailure -> AiProviderStatus.AUTH_ERROR
                            is AiFailureException.ConfigurationFailure -> AiProviderStatus.NO_KEY
                            else -> state.providerStatuses[model.provider] ?: AiProviderStatus.UNKNOWN
                        }
                        state.copy(
                            modelAvailability = state.modelAvailability + (modelId to nextStatus),
                            providerStatuses = state.providerStatuses + (model.provider to nextProviderStatus)
                        )
                    }
                )
            }
        }
    }

    fun selectSession(sessionTitle: String) {
        sendMessageJob?.cancel()
        sendMessageJob = null
        didRestoreLastSession = true
        preferencesManager.lastActiveAiSessionTitle = if (sessionTitle == NEW_SESSION_TITLE) "" else sessionTitle
        _uiState.update {
            it.copy(
                currentSessionTitle = sessionTitle,
                isLoading = false,
                isAiTyping = false,
                error = null,
                lastFailedText = null
            )
        }
        loadSessionMessages(sessionTitle)
    }

    fun createNewSession() {
        selectSession(NEW_SESSION_TITLE)
    }

    fun deleteSession(sessionTitle: String) {
        viewModelScope.launch {
            if (_uiState.value.currentSessionTitle == sessionTitle) {
                sendMessageJob?.cancel()
                sendMessageJob = null
            }
            aiRepository.deleteSession(sessionTitle)
            if (preferencesManager.lastActiveAiSessionTitle == sessionTitle) {
                preferencesManager.lastActiveAiSessionTitle = ""
            }
            if (_uiState.value.currentSessionTitle == sessionTitle) {
                createNewSession()
            }
        }
    }

    internal fun loadSessionMessages(sessionTitle: String) {
        messagesCollectJob?.cancel()
        messagesCollectJob = viewModelScope.launch {
            if (sessionTitle == NEW_SESSION_TITLE) {
                _uiState.update { it.copy(messages = emptyList()) }
                return@launch
            }

            combine(
                aiRepository.getMessagesBySession(sessionTitle),
                accountRepository.getAllAccounts(),
                categoryRepository.getAllCategories()
            ) { dbMessages, accounts, categories ->
                Triple(dbMessages, accounts, categories)
            }.distinctUntilChanged().collectLatest { (dbMessages, accounts, categories) ->
                val previousById = _uiState.value.messages.associateBy { it.id }
                val categoriesById = categories.associateBy { it.id }
                val accountsById = accounts.associateBy { it.id }
                var lastUserPrompt: String? = null
                var turnSmartBoxAssigned = false

                val uiMessages = dbMessages.map { msg ->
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
                        prev.draftTransaction == null &&
                        prev.transferDraftState == null &&
                        prev.walletSnapshot == null &&
                        prev.recentActivitySummary == null &&
                        prev.walletDistributionSuggestion == null &&
                        prev.lowBalanceAlertState == null &&
                        prev.selectedAccountDetailsState == null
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
                _uiState.update { it.copy(messages = uiMessages) }
            }
        }
    }

    internal fun generateProactiveInsights() {
        viewModelScope.launch {
            try {
                val transactions = transactionRepository.getAllTransactions().first()
                val categories = categoryRepository.getAllCategories().first()
                val insights = AiInsightsHelper.computeInsights(transactions, categories)
                _uiState.update { it.copy(proactiveInsights = insights) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore non-fatal insight refresh error
            }
        }
    }

    fun toggleMiniChat() {
        _uiState.update { it.copy(isMiniChatOpen = !it.isMiniChatOpen) }
    }

    fun setInputText(text: String) {
        _inputText.value = text
    }

    fun selectSuggestion(suggestion: String) {
        _inputText.value = suggestion
        sendMessage(suggestion)
    }

    fun stopGenerating() {
        sendMessageJob?.cancel()
        sendMessageJob = null
        _uiState.update { it.copy(isLoading = false, isAiTyping = false) }
    }

    fun sendMessage(
        text: String = _inputText.value,
        voiceMode: Boolean = false,
        onReplyReady: ((String) -> Unit)? = null,
        onError: ((AiErrorState) -> Unit)? = null
    ) {
        val trimmedText = text.trim()
        if (trimmedText.isEmpty() || _uiState.value.isLoading) return

        didRestoreLastSession = true
        _inputText.value = ""
        _uiState.update {
            it.copy(isLoading = true, isAiTyping = true, error = null, lastFailedText = null)
        }

        val activeModelId = _uiState.value.selectedModelId
        sendMessageJob = viewModelScope.launch {
            var sessionTitle = _uiState.value.currentSessionTitle
            if (sessionTitle == NEW_SESSION_TITLE) {
                val existingTitles = runCatching { aiRepository.getAllSessionTitles().first() }
                    .getOrDefault(_uiState.value.sessions)
                sessionTitle = buildUniqueSessionTitle(trimmedText, existingTitles)
                preferencesManager.lastActiveAiSessionTitle = sessionTitle
                _uiState.update { it.copy(currentSessionTitle = sessionTitle) }
                loadSessionMessages(sessionTitle)
            } else {
                preferencesManager.lastActiveAiSessionTitle = sessionTitle
            }

            try {
                val reply = aiRepository.generateAiResponse(sessionTitle, trimmedText, activeModelId, voiceMode = voiceMode)
                if (_uiState.value.currentSessionTitle == sessionTitle) {
                    _uiState.update { state ->
                        val model = AiModelCatalog.resolveModel(activeModelId)
                        state.copy(
                            isLoading = false,
                            isAiTyping = false,
                            providerStatuses = state.providerStatuses + (model.provider to AiProviderStatus.CONNECTED)
                        )
                    }
                    onReplyReady?.invoke(reply)
                }
                generateProactiveInsights()
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isLoading = false, isAiTyping = false) }
                throw e
            } catch (e: Exception) {
                val errorState = e.toAiErrorState()
                if (_uiState.value.currentSessionTitle == sessionTitle) {
                    val model = AiModelCatalog.resolveModel(activeModelId)
                    _uiState.update { state ->
                        val nextAvail = when (errorState.type) {
                            AiErrorType.AUTH_ERROR -> state.modelAvailability + (activeModelId to AiModelAvailability.AUTH_ERROR)
                            AiErrorType.CONFIG_ERROR -> state.modelAvailability + (activeModelId to AiModelAvailability.REQUIRES_KEY)
                            AiErrorType.AI_ERROR -> state.modelAvailability + (activeModelId to AiModelAvailability.UNAVAILABLE)
                            else -> state.modelAvailability
                        }
                        val nextProv = if (errorState.type == AiErrorType.AUTH_ERROR) {
                            state.providerStatuses + (model.provider to AiProviderStatus.AUTH_ERROR)
                        } else state.providerStatuses
                        state.copy(
                            isLoading = false,
                            isAiTyping = false,
                            modelAvailability = nextAvail,
                            providerStatuses = nextProv,
                            error = errorState,
                            lastFailedText = trimmedText
                        )
                    }
                    onError?.invoke(errorState)
                }
            }
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            val title = _uiState.value.currentSessionTitle
            sendMessageJob?.cancel()
            sendMessageJob = null
            if (title != NEW_SESSION_TITLE) {
                aiRepository.clearHistory(title)
            }
            createNewSession()
        }
    }

    fun retryLastMessage() {
        val lastText = _uiState.value.lastFailedText
        if (!lastText.isNullOrBlank()) sendMessage(lastText)
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null, lastFailedText = null) }
    }

    companion object {
        const val NEW_SESSION_TITLE = "محادثة جديدة"

        internal fun buildUniqueSessionTitle(prompt: String, existingSessions: List<String>): String =
            AiSessionTitleFormatter.buildUnique(prompt, existingSessions, NEW_SESSION_TITLE)
    }
}
