package com.qdash.data.repository

import com.qdash.core.preferences.PreferencesManager
import com.qdash.data.ai.AiApiKeyResolver
import com.qdash.data.ai.AiCatalogService
import com.qdash.data.ai.AiDatabaseContextBuilder
import com.qdash.data.ai.AiHttpClient
import com.qdash.data.ai.AiMockResponder
import com.qdash.data.ai.AiToolExecutor
import com.qdash.data.ai.GeminiApiClient
import com.qdash.data.ai.OpenAiCompatibleClient
import com.qdash.data.ai.optNonNullString
import com.qdash.data.categorization.AlgerianKeywordDictionary
import com.qdash.data.categorization.KeywordMatcher
import com.qdash.data.local.dao.AiChatDao
import com.qdash.data.local.dao.SalaryDistributionDao
import com.qdash.domain.ai.AiCatalogRefreshResult
import com.qdash.domain.ai.AiChatSessionSummary
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelAvailability
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiModelInfo
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.ai.AiSystemPromptBuilder
import com.qdash.domain.ai.AiThinkingLevel
import com.qdash.domain.ai.AiVoiceDialectStyle
import com.qdash.domain.ai.AlgerianCurrencyParser
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.ChatSender
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.model.toDomain
import com.qdash.domain.model.toEntity
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.AiRepository
import com.qdash.domain.repository.AiResponse
import com.qdash.domain.repository.AiSynthesizedAudio
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.ExchangeRateRepository
import com.qdash.domain.repository.NotificationRepository
import com.qdash.domain.repository.ReceiptScanResult
import com.qdash.domain.repository.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

class AiRepositoryImpl(
    private val salaryDistributionDao: SalaryDistributionDao,
    private val aiChatDao: AiChatDao,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetGoalRepository: BudgetGoalRepository,
    private val debtRepository: DebtRepository,
    private val notificationRepository: NotificationRepository,
    private val geminiApiKey: String,
    private val openRouterApiKey: String,
    private val nvidiaApiKey: String,
    private val isTesting: Boolean = false,
    private val preferencesManager: PreferencesManager? = null,
    private val exchangeRateRepository: ExchangeRateRepository? = null,
    customHttpClient: OkHttpClient? = null
) : AiRepository {

    private val okHttpClient: OkHttpClient by lazy {
        customHttpClient ?: AiHttpClient.createDefaultClient()
    }

    private val keyResolver: AiApiKeyResolver by lazy {
        AiApiKeyResolver(
            buildConfigGeminiKey = geminiApiKey,
            buildConfigOpenRouterKey = openRouterApiKey,
            buildConfigNvidiaKey = nvidiaApiKey,
            preferencesManager = preferencesManager
        )
    }

    private val toolExecutor: AiToolExecutor by lazy {
        AiToolExecutor(transactionRepository, accountRepository, categoryRepository)
    }

    private val dbContextBuilder: AiDatabaseContextBuilder by lazy {
        AiDatabaseContextBuilder(
            salaryDistributionDao = salaryDistributionDao,
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            categoryRepository = categoryRepository,
            budgetGoalRepository = budgetGoalRepository,
            debtRepository = debtRepository,
            exchangeRateRepository = exchangeRateRepository
        )
    }

    private val geminiClient: GeminiApiClient by lazy { GeminiApiClient(okHttpClient, toolExecutor) }
    private val openAiClient: OpenAiCompatibleClient by lazy { OpenAiCompatibleClient(okHttpClient, toolExecutor) }
    private val catalogService: AiCatalogService by lazy { AiCatalogService(okHttpClient, keyResolver) }
    private val mockResponder: AiMockResponder by lazy {
        AiMockResponder(accountRepository, categoryRepository, budgetGoalRepository, transactionRepository)
    }

    /**
     * Tracks provider API key fingerprints (length + hashCode, never plaintext) that returned 401/403.
     * Automatically invalidated as soon as the user enters a different key in Settings.
     */
    private val failedAuthFingerprints = ConcurrentHashMap<AiProviderType, String>()
    private val degradedModelsUntil = ConcurrentHashMap<String, Long>()
    private val ttsCache = TtsAudioLruCache(maxEntries = 32, maxTotalBytes = 6 * 1024 * 1024)
    private val keywordMatcher = KeywordMatcher()

    override fun warmUp(modelId: String?) {
        if (isTesting) return
        AiHttpClient.warmUpOrigin(okHttpClient, GEMINI_ORIGIN)
        val provider = modelId?.let { AiModelCatalog.resolveModel(it).provider }
        if (provider != null && provider != AiProviderType.GEMINI) {
            providerOrigin(provider)?.let { AiHttpClient.warmUpOrigin(okHttpClient, it) }
        }
    }

    override suspend fun warmUpVoiceContext() {
        if (isTesting) return
        warmUp(preferencesManager?.selectedAiModel)
        withContext(Dispatchers.IO) {
            runCatching {
                dbContextBuilder.build(compact = true, includeColloquialCentimes = true)
            }
        }
    }

    override fun invalidateContextCache() {
        dbContextBuilder.invalidate()
    }

    override suspend fun generateResponse(prompt: String, modelId: String): AiResponse {
        val normalized = normalizeDigits(prompt.trim()).lowercase()
        if (shouldInterceptAsDraft(prompt.trim(), normalized)) {
            buildLocalDraftResponse(prompt.trim(), normalized)?.let { return it }
        }

        if (isTesting) {
            return AiResponse(replyText = mockResponder.respond(prompt))
        }

        val compact = !AiDatabaseContextBuilder.needsFullContext(prompt)
        val dbContext = withContext(Dispatchers.IO) { dbContextBuilder.build(compact = compact) }
        val systemPrompt = AiSystemPromptBuilder.buildChatPrompt(dbContext, toolsEnabled = false)
        val chain = AiModelCatalog.fallbackChainFor(modelId)
        val promptForModel = AlgerianCurrencyParser.annotatePromptForModel(prompt)
        val reply = executeWithFallback(chain) { model, apiKey ->
            dispatchChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = emptyList(),
                userPrompt = promptForModel,
                enableTools = false
            )
        }
        return AiResponse(replyText = reply)
    }

    override suspend fun generateStructuredJson(
        prompt: String,
        systemPrompt: String?,
        preferredModelId: String?
    ): String {
        if (isTesting) {
            return mockResponder.respond(prompt)
        }
        val fastModel = preferredModelId ?: AiModelCatalog.DEFAULT_FAST_MODEL_ID
        val chain = AiModelCatalog.fallbackChainFor(fastModel, fast = true)
        return executeWithFallback(chain) { model, apiKey ->
            dispatchChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt ?: "أرجع كائن JSON صالح فقط بدون أي نص إضافي أو علامات Markdown.",
                history = emptyList(),
                userPrompt = prompt,
                enableTools = false,
                jsonMode = true,
                maxOutputTokens = 1024,
                temperature = 0.2
            )
        }
    }

    override suspend fun getInitialSuggestions(): List<String> = listOf(
        "كم رصيدي الإجمالي؟ 💳",
        "أضف مصروف 500 دج بقالة 🛒",
        "كم صرفت اليوم؟ 💸",
        "حلل مصاريفي هذا الشهر 📊"
    )

    override fun getMessagesBySession(sessionTitle: String): Flow<List<AiChatMessage>> =
        aiChatDao.getMessagesBySession(sessionTitle).map { list -> list.map { it.toDomain() } }

    override suspend fun insertMessage(message: AiChatMessage): Long =
        aiChatDao.insertMessage(message.toEntity())

    override suspend fun updateDraftStatus(id: Long, status: String) {
        aiChatDao.updateDraftStatus(id, status)
    }

    override suspend fun clearHistory(sessionTitle: String) {
        aiChatDao.clearHistory(sessionTitle)
    }

    override suspend fun generateAiResponse(
        sessionTitle: String,
        userPrompt: String,
        modelId: String
    ): String = generateAiResponse(sessionTitle, userPrompt, modelId, voiceMode = false)

    override suspend fun generateAiResponse(
        sessionTitle: String,
        userPrompt: String,
        modelId: String,
        voiceMode: Boolean
    ): String = generateAiResponseInternal(
        sessionTitle = sessionTitle,
        userPrompt = userPrompt,
        modelId = modelId,
        voiceMode = voiceMode,
        isNewSession = false,
        onPartialText = null
    )

    override suspend fun generateAiResponseStream(
        sessionTitle: String,
        userPrompt: String,
        modelId: String,
        voiceMode: Boolean,
        isNewSession: Boolean,
        onPartialText: (String) -> Unit
    ): String = generateAiResponseInternal(
        sessionTitle = sessionTitle,
        userPrompt = userPrompt,
        modelId = modelId,
        voiceMode = voiceMode,
        isNewSession = isNewSession,
        onPartialText = onPartialText
    )

    private suspend fun generateAiResponseInternal(
        sessionTitle: String,
        userPrompt: String,
        modelId: String,
        voiceMode: Boolean,
        isNewSession: Boolean,
        onPartialText: ((String) -> Unit)?
    ): String {
        val compactContext = !AiDatabaseContextBuilder.needsFullContext(userPrompt)
        val (history, userTimestamp, prefetchedDbContext) = coroutineScope {
            val dbContextDef = if (!isTesting) {
                async(Dispatchers.IO) {
                    dbContextBuilder.build(
                        compact = compactContext,
                        includeColloquialCentimes = voiceMode
                    )
                }
            } else null

            val existingHistory = if (isNewSession) emptyList() else getMessagesBySession(sessionTitle).first()
            val isLastAlreadyThisPrompt = existingHistory.isNotEmpty() &&
                existingHistory.last().sender == ChatSender.USER &&
                existingHistory.last().message.trim() == userPrompt.trim()

            val ts = if (isLastAlreadyThisPrompt) {
                existingHistory.last().timestamp
            } else {
                val now = System.currentTimeMillis()
                val lastTs = existingHistory.lastOrNull()?.timestamp ?: 0L
                val nextTs = maxOf(now, lastTs + 1L)
                insertMessage(
                    AiChatMessage(
                        sender = ChatSender.USER,
                        message = userPrompt,
                        sessionTitle = sessionTitle,
                        timestamp = nextTs
                    )
                )
                nextTs
            }
            Triple(existingHistory, ts, dbContextDef?.await().orEmpty())
        }

        var toolCreatedTransaction = false
        val rawReply = if (isTesting) {
            mockResponder.respond(userPrompt) { toolCreatedTransaction = true }.also {
                if (it.isNotEmpty()) onPartialText?.invoke(it)
            }
        } else {
            val chain = if (voiceMode) {
                AiModelCatalog.fastVoiceChain(modelId)
            } else {
                AiModelCatalog.fallbackChainFor(modelId)
            }
            val maxHistory = if (voiceMode) 6 else 10
            val maxAssistantChars = if (voiceMode) 360 else 700
            val maxTokens = if (voiceMode) 512 else 2048
            val spokenCurrencyMode = AiSpokenCurrencyMode.fromKey(preferencesManager?.voiceCurrencyMode)
            val voiceDialectStyle = AiVoiceDialectStyle.fromKey(preferencesManager?.voiceDialectStyle)
            val promptForModel = AlgerianCurrencyParser.annotatePromptForModel(userPrompt)
            var emittedFromPreviousAttempt = false
            executeWithFallbackAware(chain) { model, apiKey, hasMoreCandidates ->
                if (emittedFromPreviousAttempt && onPartialText != null) {
                    onPartialText("")
                    emittedFromPreviousAttempt = false
                }
                toolCreatedTransaction = false
                val systemPrompt = AiSystemPromptBuilder.buildChatPrompt(
                    dbContext = prefetchedDbContext,
                    toolsEnabled = model.supportsTools,
                    voiceMode = voiceMode,
                    spokenCurrencyMode = spokenCurrencyMode,
                    voiceDialectStyle = voiceDialectStyle
                )
                val readTimeoutMs = when {
                    voiceMode && hasMoreCandidates -> 8_000L
                    model.thinkingLevel == AiThinkingLevel.HIGH -> 30_000L
                    hasMoreCandidates -> 12_000L
                    else -> null
                }
                dispatchChat(
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = promptForModel,
                    enableTools = model.supportsTools,
                    maxOutputTokens = maxTokens,
                    maxHistoryMessages = maxHistory,
                    maxAssistantHistoryChars = maxAssistantChars,
                    readTimeoutMs = readTimeoutMs,
                    onToolCreatedTransaction = { toolCreatedTransaction = true },
                    onDatabaseMutated = { dbContextBuilder.invalidate() },
                    onPartialText = onPartialText?.let { cb ->
                        { partial ->
                            emittedFromPreviousAttempt = partial.isNotEmpty()
                            cb(partial)
                        }
                    }
                )
            }
        }

        val unifiedReply = rawReply
            .split("[NEXT]")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
            .ifBlank { rawReply.trim() }

        if (unifiedReply.isNotEmpty()) {
            val replyTimestamp = maxOf(System.currentTimeMillis(), userTimestamp + 1L)
            insertMessage(
                AiChatMessage(
                    sender = ChatSender.AI,
                    message = unifiedReply,
                    sessionTitle = sessionTitle,
                    timestamp = replyTimestamp,
                    draftStatus = if (toolCreatedTransaction) "CONFIRMED" else null
                )
            )
        }

        return unifiedReply
    }

    override fun getAllSessionTitles(): Flow<List<String>> = aiChatDao.getAllSessionTitles()

    override fun getAllSessionSummaries(): Flow<List<AiChatSessionSummary>> =
        aiChatDao.getAllSessionSummaries().map { rows ->
            rows.map { row ->
                AiChatSessionSummary(
                    title = row.sessionTitle,
                    lastMessage = row.lastMessage,
                    lastTimestamp = row.lastTimestamp,
                    messageCount = row.messageCount
                )
            }
        }

    override suspend fun renameSession(oldTitle: String, newTitle: String) {
        if (oldTitle.isBlank() || newTitle.isBlank() || oldTitle == newTitle) return
        aiChatDao.renameSession(oldTitle, newTitle)
    }

    override suspend fun deleteSession(sessionTitle: String) {
        aiChatDao.deleteSession(sessionTitle)
    }

    override suspend fun deleteAllSessions() {
        aiChatDao.deleteAllSessions()
    }

    override suspend fun sendCardMessage(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String
    ): String = sendCardMessageInternal(systemPrompt, history, userMessage, onPartialText = null)

    override suspend fun sendCardMessageStream(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
        onPartialText: (String) -> Unit
    ): String = sendCardMessageInternal(systemPrompt, history, userMessage, onPartialText = onPartialText)

    private suspend fun sendCardMessageInternal(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
        onPartialText: ((String) -> Unit)?
    ): String {
        if (isTesting) {
            return mockResponder.respond(userMessage).also {
                if (it.isNotEmpty()) onPartialText?.invoke(it)
            }
        }
        val preferredModelId = preferencesManager?.selectedAiModel ?: AiModelCatalog.DEFAULT_MODEL_ID
        val chain = AiModelCatalog.fallbackChainFor(preferredModelId)
        var emittedPrev = false
        val cardPromptForModel = AlgerianCurrencyParser.annotatePromptForModel(userMessage)
        return executeWithFallbackAware(chain) { model, apiKey, hasMore ->
            if (emittedPrev && onPartialText != null) {
                onPartialText("")
                emittedPrev = false
            }
            dispatchChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = cardPromptForModel,
                enableTools = false,
                maxHistoryMessages = 8,
                maxAssistantHistoryChars = 600,
                readTimeoutMs = if (model.thinkingLevel == AiThinkingLevel.HIGH) 30_000L else if (hasMore) 12_000L else null,
                onPartialText = onPartialText?.let { cb ->
                    { partial ->
                        emittedPrev = partial.isNotEmpty()
                        cb(partial)
                    }
                }
            )
        }
    }

    override suspend fun scanReceipt(
        imageBase64: String,
        mimeType: String,
        availableCategoryNames: List<String>
    ): ReceiptScanResult? = scanReceiptDetailed(imageBase64, mimeType, availableCategoryNames).getOrNull()

    override suspend fun scanReceiptDetailed(
        imageBase64: String,
        mimeType: String,
        availableCategoryNames: List<String>
    ): Result<ReceiptScanResult> {
        if (imageBase64.isBlank()) {
            return Result.failure(IllegalArgumentException("صورة الفاتورة فارغة."))
        }
        val categoriesHint = if (availableCategoryNames.isNotEmpty()) {
            availableCategoryNames.take(60).joinToString("، ")
        } else {
            "طعام، تسوق، فواتير، نقل، صحة، أخرى"
        }
        val promptText = """
            اقرأ صورة الفاتورة أو الإيصال واستخرج المعلومات المالية بدقة (المبلغ الإجمالي النهائي للدفع بالدينار الجزائري إن وُجد).
            أرجع كائن JSON خام فقط بدون أي شرح أو علامات Markdown بهذا الشكل تماماً:
            {"amount": 1250.0, "merchant": "اسم المتجر أو وصف مختصر بالعربية", "category": "أقرب فئة من القائمة", "summary": "ملخص من سطر واحد"}
            قائمة الفئات المتاحة: $categoriesHint
            إذا لم تجد مبلغاً واضحاً ضع amount = 0.
        """.trimIndent()

        val preferred = preferencesManager?.selectedAiModel
        val chain = AiModelCatalog.visionFallbackChain(preferred)

        return try {
            val rawText = executeWithFallback(chain) { model, apiKey ->
                when (model.provider) {
                    AiProviderType.GEMINI -> geminiClient.generateVisionJson(apiKey, model, promptText, imageBase64, mimeType)
                    else -> openAiClient.generateVisionJson(apiKey, model, promptText, imageBase64, mimeType)
                }
            }
            val cleanJson = AiHttpClient.extractJsonBlock(rawText, isArray = false)
                ?: return Result.failure(AiFailureException.AiServiceFailure("تعذّر قراءة بيانات واضحة من هذه الصورة."))
            val parsed = JSONObject(cleanJson)
            val amount = parseFlexibleAmount(parsed)
            val merchant = parsed.optNonNullString("merchant")
            val category = parsed.optNonNullString("category")
            val summary = parsed.optNonNullString("summary")
            if (amount == null && merchant == null && category == null) {
                return Result.failure(AiFailureException.AiServiceFailure("لم يتم العثور على مبلغ أو اسم متجر واضح في الفاتورة."))
            }
            Result.success(
                ReceiptScanResult(
                    amount = amount,
                    merchantOrNote = merchant,
                    suggestedCategoryName = category,
                    rawSummary = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun fetchCatalogStatus(): AiCatalogRefreshResult {
        val raw = catalogService.fetchCatalogStatus()
        val adjustedStatuses = raw.providerStatuses.toMutableMap()
        val adjustedModels = raw.modelAvailability.toMutableMap()
        for (provider in AiProviderType.entries) {
            val key = keyResolver.resolveKey(provider)
            if (key.isNotBlank() && isAuthKnownFailed(provider, key)) {
                adjustedStatuses[provider] = AiProviderStatus.AUTH_ERROR
                AiModelCatalog.modelsForProvider(provider).forEach { m ->
                    adjustedModels[m.id] = AiModelAvailability.AUTH_ERROR
                }
            }
        }
        return raw.copy(
            providerStatuses = adjustedStatuses,
            modelAvailability = adjustedModels
        )
    }

    override suspend fun testModel(modelId: String): Result<Long> {
        val model = AiModelCatalog.resolveModel(modelId)
        val apiKey = keyResolver.resolveKey(model.provider)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure(
                    "مفتاح ${model.provider.displayName} غير مضبوط.",
                    model.provider.displayName
                )
            )
        }
        return try {
            val latency = when (model.provider) {
                AiProviderType.GEMINI -> geminiClient.pingModel(apiKey, model)
                else -> openAiClient.pingModel(apiKey, model)
            }
            failedAuthFingerprints.remove(model.provider)
            Result.success(latency)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiFailureException.AuthFailure) {
            failedAuthFingerprints[model.provider] = keyFingerprint(apiKey)
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun transcribeAudio(audioBase64: String, mimeType: String): Result<String> =
        transcribeAudioStream(audioBase64, mimeType, emptyList(), null)

    override suspend fun transcribeAudioStream(
        audioBase64: String,
        mimeType: String,
        accountHints: List<String>,
        onPartialTranscript: ((String) -> Unit)?
    ): Result<String> {
        if (isTesting) {
            val sample = "كم رصيدي الحالي؟"
            onPartialTranscript?.invoke(sample)
            return Result.success(sample)
        }
        val apiKey = keyResolver.resolveKey(AiProviderType.GEMINI)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure("مفتاح Google Gemini غير مضبوط لتحويل الصوت إلى نص.", AiProviderType.GEMINI.displayName)
            )
        }
        val ordered = orderedSttCandidates()
        var lastErr: Exception? = null
        for ((idx, candidate) in ordered.withIndex()) {
            val (modelId, thinkingLevel, thinkingBudget) = candidate
            val hasMore = idx < ordered.lastIndex
            try {
                val transcript = geminiClient.transcribeAudioStream(
                    apiKey = apiKey,
                    apiModelId = modelId,
                    audioBase64 = audioBase64,
                    mimeType = mimeType,
                    thinkingLevel = thinkingLevel,
                    thinkingBudget = thinkingBudget,
                    accountHints = accountHints,
                    useFastTimeout = hasMore,
                    onPartialTranscript = onPartialTranscript
                )
                failedAuthFingerprints.remove(AiProviderType.GEMINI)
                degradedModelsUntil.remove("STT:$modelId")
                return Result.success(transcript)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[AiProviderType.GEMINI] = keyFingerprint(apiKey)
                return Result.failure(e)
            } catch (e: AiFailureException.RateLimitFailure) {
                degradedModelsUntil["STT:$modelId"] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                lastErr = e
            } catch (e: AiFailureException.NetworkFailure) {
                if (e.cause is SocketTimeoutException) {
                    degradedModelsUntil["STT:$modelId"] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                }
                lastErr = e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: AiFailureException.AiServiceFailure("تعذّر تحويل التسجيل الصوتي إلى نص."))
    }

    override suspend fun synthesizeSpeech(
        text: String,
        voiceName: String
    ): Result<AiSynthesizedAudio> {
        if (isTesting) return Result.failure(UnsupportedOperationException("TTS disabled in tests"))
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(AiFailureException.AiServiceFailure("لا يوجد نص قابل للقراءة الصوتية."))
        }
        val cacheKey = TtsAudioLruCache.keyOf(voiceName, cleanText)
        ttsCache.get(cacheKey)?.let { return Result.success(it) }

        val apiKey = keyResolver.resolveKey(AiProviderType.GEMINI)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure("مفتاح Google Gemini غير مضبوط لتوليد الصوت.", AiProviderType.GEMINI.displayName)
            )
        }
        var lastErr: Exception? = null
        for (modelId in orderedTtsModels()) {
            try {
                val audio = geminiClient.synthesizeSpeech(apiKey, modelId, cleanText, voiceName)
                failedAuthFingerprints.remove(AiProviderType.GEMINI)
                degradedModelsUntil.remove("TTS:$modelId")
                ttsCache.put(cacheKey, audio)
                return Result.success(audio)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[AiProviderType.GEMINI] = keyFingerprint(apiKey)
                return Result.failure(e)
            } catch (e: AiFailureException.RateLimitFailure) {
                degradedModelsUntil["TTS:$modelId"] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                lastErr = e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: AiFailureException.AiServiceFailure("تعذّر توليد الرد الصوتي حالياً."))
    }

    override suspend fun synthesizeSpeechStream(
        text: String,
        voiceName: String,
        onAudioChunk: suspend (bytes: ByteArray, mimeType: String) -> Unit
    ): Result<Unit> {
        if (isTesting) return Result.failure(UnsupportedOperationException("TTS disabled in tests"))
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(AiFailureException.AiServiceFailure("لا يوجد نص قابل للقراءة الصوتية."))
        }
        val cacheKey = TtsAudioLruCache.keyOf(voiceName, cleanText)
        ttsCache.get(cacheKey)?.let { cached ->
            onAudioChunk(cached.bytes, cached.mimeType)
            return Result.success(Unit)
        }

        val apiKey = keyResolver.resolveKey(AiProviderType.GEMINI)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure("مفتاح Google Gemini غير مضبوط لتوليد الصوت.", AiProviderType.GEMINI.displayName)
            )
        }
        var lastErr: Exception? = null
        for (modelId in orderedTtsModels()) {
            var emittedAny = false
            val capture = ByteArrayOutputStream(32 * 1024)
            var canCache = true
            var firstMime = ""
            var pcmSampleRate = 24_000
            var allPcm = true
            try {
                geminiClient.synthesizeSpeechStream(apiKey, modelId, cleanText, voiceName) { bytes, mime ->
                    if (!emittedAny) {
                        firstMime = mime
                        allPcm = GeminiApiClient.isRawPcmMime(mime)
                        if (allPcm) pcmSampleRate = GeminiApiClient.extractSampleRate(mime)
                    } else if (allPcm && !GeminiApiClient.isRawPcmMime(mime)) {
                        allPcm = false
                        canCache = false
                    }
                    emittedAny = true
                    if (canCache && capture.size() + bytes.size <= MAX_CACHED_TTS_ENTRY_BYTES) {
                        capture.write(bytes)
                    } else {
                        canCache = false
                    }
                    onAudioChunk(bytes, mime)
                }
                failedAuthFingerprints.remove(AiProviderType.GEMINI)
                degradedModelsUntil.remove("TTS:$modelId")
                if (canCache && capture.size() > 0) {
                    val raw = capture.toByteArray()
                    val cached = if (allPcm) {
                        AiSynthesizedAudio(GeminiApiClient.pcm16ToWav(raw, pcmSampleRate, 1), "audio/wav")
                    } else {
                        AiSynthesizedAudio(raw, firstMime.ifBlank { "audio/wav" })
                    }
                    ttsCache.put(cacheKey, cached)
                }
                return Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[AiProviderType.GEMINI] = keyFingerprint(apiKey)
                return Result.failure(e)
            } catch (e: AiFailureException.RateLimitFailure) {
                degradedModelsUntil["TTS:$modelId"] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                if (emittedAny) return Result.success(Unit)
                lastErr = e
            } catch (e: Exception) {
                if (emittedAny) return Result.success(Unit)
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: AiFailureException.AiServiceFailure("تعذّر توليد الرد الصوتي حالياً."))
    }

    override fun getProviderKeySources(): Map<AiProviderType, AiKeySource> = keyResolver.allKeySources()

    override fun clearProviderAuthCache() {
        failedAuthFingerprints.clear()
        degradedModelsUntil.clear()
    }

    private suspend fun dispatchChat(
        apiKey: String,
        model: AiModelInfo,
        systemPrompt: String?,
        history: List<AiChatMessage>,
        userPrompt: String,
        enableTools: Boolean,
        jsonMode: Boolean = false,
        maxOutputTokens: Int = 2048,
        temperature: Double? = null,
        maxHistoryMessages: Int = 14,
        maxAssistantHistoryChars: Int = 0,
        readTimeoutMs: Long? = null,
        onToolCreatedTransaction: (() -> Unit)? = null,
        onDatabaseMutated: (() -> Unit)? = null,
        onPartialText: ((String) -> Unit)? = null
    ): String {
        return when (model.provider) {
            AiProviderType.GEMINI -> geminiClient.generateChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                enableTools = enableTools,
                jsonMode = jsonMode,
                maxOutputTokens = maxOutputTokens,
                temperature = temperature,
                maxHistoryMessages = maxHistoryMessages,
                maxAssistantHistoryChars = maxAssistantHistoryChars,
                readTimeoutMs = readTimeoutMs,
                onToolCreatedTransaction = onToolCreatedTransaction,
                onDatabaseMutated = onDatabaseMutated,
                onPartialText = onPartialText
            )
            else -> openAiClient.generateChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                enableTools = enableTools,
                jsonMode = jsonMode,
                maxTokens = maxOutputTokens,
                temperature = temperature,
                maxHistoryMessages = maxHistoryMessages,
                maxAssistantHistoryChars = maxAssistantHistoryChars,
                onToolCreatedTransaction = onToolCreatedTransaction,
                onDatabaseMutated = onDatabaseMutated,
                onPartialText = onPartialText
            )
        }
    }

    private suspend fun <T> executeWithFallback(
        chain: List<AiModelInfo>,
        block: suspend (AiModelInfo, String) -> T
    ): T = executeWithFallbackAware(chain) { model, apiKey, _ -> block(model, apiKey) }

    /**
     * Tries each candidate model in order with:
     * - Deferring recently rate-limited/timed-out models behind healthy fallbacks for 90s
     * - Skipping providers with empty keys
     * - Skipping cached auth-failed providers on fallback (index > 0), while still allowing explicit retry of index 0
     * - Skipping remaining candidates of a provider immediately once it throws AuthFailure in this call
     * - Never swallowing CancellationException
     */
    private suspend fun <T> executeWithFallbackAware(
        chain: List<AiModelInfo>,
        block: suspend (AiModelInfo, String, Boolean) -> T
    ): T {
        val now = System.currentTimeMillis()
        val (healthy, degraded) = chain.partition { model ->
            val until = degradedModelsUntil[degradedKey(model)]
            until == null || now >= until
        }
        val ordered = if (healthy.isNotEmpty()) healthy + degraded else chain

        val skippedProvidersThisCall = HashSet<AiProviderType>()
        var lastException: Exception? = null

        for ((index, model) in ordered.withIndex()) {
            if (model.provider in skippedProvidersThisCall) continue
            val apiKey = keyResolver.resolveKey(model.provider)
            if (apiKey.isBlank()) {
                if (index == 0) {
                    lastException = AiFailureException.ConfigurationFailure(
                        "مفتاح ${model.provider.displayName} غير مضبوط. جارٍ تجربة مزود بديل أو أضف مفتاحك من الإعدادات.",
                        model.provider.displayName
                    )
                }
                skippedProvidersThisCall.add(model.provider)
                continue
            }
            if (index > 0 && isAuthKnownFailed(model.provider, apiKey)) {
                skippedProvidersThisCall.add(model.provider)
                continue
            }

            val hasMore = ordered.drop(index + 1).any { it.provider !in skippedProvidersThisCall }
            try {
                val result = block(model, apiKey, hasMore)
                failedAuthFingerprints.remove(model.provider)
                degradedModelsUntil.remove(degradedKey(model))
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[model.provider] = keyFingerprint(apiKey)
                skippedProvidersThisCall.add(model.provider)
                lastException = e
                AiHttpClient.logWarning("AiRepository", "Auth failed for ${model.provider.displayName} (${model.id}): ${e.message}")
            } catch (e: AiFailureException.RateLimitFailure) {
                degradedModelsUntil[degradedKey(model)] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                lastException = e
                AiHttpClient.logWarning("AiRepository", "Model ${model.id} rate-limited/overloaded (cooldown 90s): ${e.message}")
            } catch (e: AiFailureException.NetworkFailure) {
                if (e.cause is SocketTimeoutException) {
                    degradedModelsUntil[degradedKey(model)] = System.currentTimeMillis() + DEGRADED_COOLDOWN_MS
                }
                lastException = e
                AiHttpClient.logWarning("AiRepository", "Model ${model.id} network/timeout: ${e.message}")
            } catch (e: AiFailureException) {
                lastException = e
                AiHttpClient.logWarning("AiRepository", "Model ${model.id} failed: ${e.message}")
            } catch (e: Exception) {
                lastException = AiFailureException.AiServiceFailure(
                    "فشل النموذج ${model.name}: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                    e
                )
                AiHttpClient.logWarning("AiRepository", "Unexpected error on ${model.id}: ${e.message}")
            }
        }

        throw lastException ?: AiFailureException.ConfigurationFailure(
            "لا يوجد مزود ذكاء اصطناعي متاح حالياً. تحقق من اتصال الإنترنت أو أضف مفتاح API من الإعدادات ← متقدم."
        )
    }

    private fun shouldInterceptAsDraft(originalPrompt: String, normalized: String): Boolean {
        if (normalized.contains("suggestnewcategory") || normalized.contains("\"categoryid\"") || normalized.contains("json")) {
            return false
        }
        if (normalized.contains("سجل المعاملات") || normalized.contains("سجل الإنفاق") || normalized.contains("سجل العمليات")) {
            return false
        }
        return DRAFT_COMMAND_PREFIX.containsMatchIn(normalized) &&
            (AlgerianCurrencyParser.parseFirstAmountDzd(originalPrompt) != null || NUMBER_REGEX.containsMatchIn(normalized))
    }

    private suspend fun buildLocalDraftResponse(originalPrompt: String, normalized: String): AiResponse? {
        val amount = AlgerianCurrencyParser.parseFirstAmountDzd(originalPrompt)
            ?: NUMBER_REGEX.find(normalized)?.value?.replace(',', '.')?.toDoubleOrNull()
        if (amount == null || !amount.isFinite() || amount <= 0.0) return null

        val isIncome = normalized.contains("دخل") || normalized.contains("مدخول") ||
            normalized.contains("راتب") || normalized.contains("شهرية") ||
            normalized.contains("رابال") || normalized.contains("منحة") ||
            normalized.contains("بريم") || normalized.contains("خلصوني") ||
            normalized.contains("تخلصت") || normalized.contains("جاتني") ||
            normalized.contains("وصلتني") || normalized.contains("income")
        val txType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE

        val accounts = accountRepository.getAllAccounts().first()
        val categories = categoryRepository.getAllCategories().first()
        val typedCategories = categories.filter { it.type.name == txType.name }

        val account = accounts.firstOrNull { !it.isArchived && it.isDefault }
            ?: accounts.firstOrNull { !it.isArchived }
            ?: accounts.firstOrNull()
            ?: return AiResponse(replyText = "ليس لديك أي حسابات مسجلة حالياً لإضافة المعاملة إليها. يرجى إنشاء حساب أولاً.")

        val kwMatch = AlgerianKeywordDictionary.findMatchingCategory(keywordMatcher.normalize(originalPrompt), txType.name)
        val matchedCategory = kwMatch?.let { kw ->
            val targets = listOfNotNull(kw.seededSubcategoryTarget, kw.subcategoryName, kw.seededCategoryTarget, kw.categoryName)
            typedCategories.firstOrNull { cat -> targets.any { t -> cat.name.equals(t, ignoreCase = true) || cat.name.contains(t) } }
        }
        val finalCategory = matchedCategory ?: typedCategories.firstOrNull() ?: categories.firstOrNull()

        val draft = Transaction(
            amount = amount,
            type = txType,
            categoryId = finalCategory?.id,
            accountId = account.id,
            note = originalPrompt,
            isDebit = txType != TransactionType.INCOME,
            date = System.currentTimeMillis(),
            occurredAt = System.currentTimeMillis()
        )
        val formattedDzd = AlgerianCurrencyParser.formatDzdCompact(amount)
        val colloquial = com.qdash.core.utils.AmountConversionEngine.getAlgerianColloquialWords(amount)
        val isDzdAccount = account.currency.isBlank() || account.currency.equals("DZD", ignoreCase = true) || account.currency == "دج"
        val amountLabel = if (isDzdAccount && amount >= 1.0) "**$formattedDzd** ($colloquial)" else "**$formattedDzd**"
        return AiResponse(
            replyText = "لقد قمت بإنشاء مسودة لمعاملة بقيمة $amountLabel. هل تريد تأكيد تسجيلها؟",
            draftTransaction = draft,
            categoryName = finalCategory?.name ?: "غير محدد",
            accountName = account.name
        )
    }

    private fun parseFlexibleAmount(json: JSONObject): Double? {
        val raw = json.opt("amount") ?: return null
        val parsed = when (raw) {
            is Number -> raw.toDouble()
            is String -> normalizeDigits(raw)
                .replace(" ", "")
                .replace(",", ".")
                .let { NUMBER_REGEX.find(it)?.value?.toDoubleOrNull() }
            else -> null
        }
        return parsed?.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun keyFingerprint(key: String): String = "${key.length}:${key.hashCode()}"

    private fun degradedKey(model: AiModelInfo): String = "${model.provider.name}:${model.apiModelId}"

    private fun orderedSttCandidates(): List<Triple<String, String?, Int?>> {
        val now = System.currentTimeMillis()
        val (healthy, degraded) = STT_CANDIDATES.partition { (id, _, _) ->
            val until = degradedModelsUntil["STT:$id"]
            until == null || now >= until
        }
        return if (healthy.isNotEmpty()) healthy + degraded else STT_CANDIDATES
    }

    private fun orderedTtsModels(): List<String> {
        val now = System.currentTimeMillis()
        val (healthy, degraded) = TTS_MODEL_ORDER.partition { id ->
            val until = degradedModelsUntil["TTS:$id"]
            until == null || now >= until
        }
        return if (healthy.isNotEmpty()) healthy + degraded else TTS_MODEL_ORDER
    }

    private fun providerOrigin(provider: AiProviderType): String? = when (provider) {
        AiProviderType.GEMINI -> GEMINI_ORIGIN
        AiProviderType.OPENROUTER -> "https://openrouter.ai/"
        AiProviderType.OPENCODE -> "https://opencode.ai/"
        AiProviderType.NVIDIA -> "https://integrate.api.nvidia.com/"
        AiProviderType.AGENTROUTER -> "https://agentrouter.org/"
    }

    private fun isAuthKnownFailed(provider: AiProviderType, key: String): Boolean =
        failedAuthFingerprints[provider] == keyFingerprint(key)

    companion object {
        private const val GEMINI_ORIGIN = "https://generativelanguage.googleapis.com/"
        private const val DEGRADED_COOLDOWN_MS = 90_000L
        private const val MAX_CACHED_TTS_ENTRY_BYTES = 1_048_576
        // Zero/minimal-thinking STT order: 3.5 Flash-Lite (MINIMAL -> auto LOW if needed) for best
        // Algerian Darja + MSA accuracy, backed by zero-thinking 2.5 Flash-Lite and 3.1 Flash-Lite.
        private val STT_CANDIDATES = listOf(
            Triple("gemini-3.5-flash-lite", "MINIMAL" as String?, null as Int?),
            Triple("gemini-2.5-flash-lite", null as String?, 0 as Int?),
            Triple("gemini-3.1-flash-lite", "MINIMAL" as String?, null as Int?)
        )
        private val TTS_MODEL_ORDER = listOf(
            "gemini-3.8-flash-lite-tts",
            "gemini-3.8-flash-tts",
            "gemini-3.1-flash-tts-preview"
        )
        private val DRAFT_COMMAND_PREFIX = Regex("^(?:أضف(?:\\s+لي)?|اضف(?:\\s+لي)?|إضافة|ضيفلي|ضيف|سجّل(?:\\s+لي)?|سجل(?:\\s+لي)?|قيّد|قيد|زيدلي|زيد|حطلي|حط|نحيلي|نحي|أنفقت|انفقت|أريد\\s+(?:تسجيل|إضافة)|add|insert|record)\\s+")
        private val NUMBER_REGEX = Regex("\\d+(?:[.,]\\d+)?")
    }
}

/**
 * Thread-safe in-memory LRU cache for synthesized TTS audio keyed by `(voiceName, text)`.
 * Bound by both entry count and total byte size so repeated replies play in 0 ms.
 */
internal class TtsAudioLruCache(
    private val maxEntries: Int = 16,
    private val maxTotalBytes: Int = 4 * 1024 * 1024
) {
    private val map = LinkedHashMap<String, AiSynthesizedAudio>(maxEntries + 1, 0.75f, true)
    private var currentBytes = 0

    @Synchronized
    fun get(key: String): AiSynthesizedAudio? = map[key]

    @Synchronized
    fun put(key: String, audio: AiSynthesizedAudio) {
        val size = audio.bytes.size
        if (size <= 0 || size > maxTotalBytes) return
        map.remove(key)?.let { currentBytes -= it.bytes.size }
        map[key] = audio
        currentBytes += size
        val iter = map.entries.iterator()
        while ((map.size > maxEntries || currentBytes > maxTotalBytes) && iter.hasNext()) {
            val eldest = iter.next()
            currentBytes -= eldest.value.bytes.size
            iter.remove()
        }
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun totalBytes(): Int = currentBytes

    companion object {
        fun keyOf(voiceName: String, text: String): String =
            "${voiceName.trim().lowercase()}\u0000${text.trim()}"
    }
}

class AiAllProvidersFailedException(message: String) : Exception(message)
