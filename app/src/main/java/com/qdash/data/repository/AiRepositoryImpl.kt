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
import com.qdash.domain.ai.AiSystemPromptBuilder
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
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.ExchangeRateRepository
import com.qdash.domain.repository.NotificationRepository
import com.qdash.domain.repository.ReceiptScanResult
import com.qdash.domain.repository.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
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
            preferencesManager = preferencesManager,
            allowBuiltInFallback = !isTesting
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
    private val keywordMatcher = KeywordMatcher()

    override suspend fun generateResponse(prompt: String, modelId: String): AiResponse {
        val normalized = normalizeDigits(prompt.trim()).lowercase()
        if (shouldInterceptAsDraft(normalized)) {
            buildLocalDraftResponse(prompt.trim(), normalized)?.let { return it }
        }

        if (isTesting) {
            return AiResponse(replyText = mockResponder.respond(prompt))
        }

        val dbContext = withContext(Dispatchers.IO) { dbContextBuilder.build() }
        val systemPrompt = AiSystemPromptBuilder.buildChatPrompt(dbContext, toolsEnabled = false)
        val chain = AiModelCatalog.fallbackChainFor(modelId)
        val reply = executeWithFallback(chain) { model, apiKey ->
            dispatchChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = emptyList(),
                userPrompt = prompt,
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
    ): String {
        val history = getMessagesBySession(sessionTitle).first()
        val isLastAlreadyThisPrompt = history.isNotEmpty() &&
            history.last().sender == ChatSender.USER &&
            history.last().message.trim() == userPrompt.trim()

        val userTimestamp = if (isLastAlreadyThisPrompt) {
            history.last().timestamp
        } else {
            val now = System.currentTimeMillis()
            val lastTs = history.lastOrNull()?.timestamp ?: 0L
            val ts = maxOf(now, lastTs + 1L)
            insertMessage(
                AiChatMessage(
                    sender = ChatSender.USER,
                    message = userPrompt,
                    sessionTitle = sessionTitle,
                    timestamp = ts
                )
            )
            ts
        }

        var toolCreatedTransaction = false
        val rawReply = if (isTesting) {
            mockResponder.respond(userPrompt) { toolCreatedTransaction = true }
        } else {
            val dbContext = withContext(Dispatchers.IO) { dbContextBuilder.build() }
            val chain = AiModelCatalog.fallbackChainFor(modelId)
            executeWithFallback(chain) { model, apiKey ->
                toolCreatedTransaction = false
                val systemPrompt = AiSystemPromptBuilder.buildChatPrompt(
                    dbContext = dbContext,
                    toolsEnabled = model.supportsTools,
                    voiceMode = voiceMode
                )
                dispatchChat(
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    enableTools = model.supportsTools,
                    onToolCreatedTransaction = { toolCreatedTransaction = true }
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
    ): String {
        if (isTesting) {
            return mockResponder.respond(userMessage)
        }
        val preferredModelId = preferencesManager?.selectedAiModel ?: AiModelCatalog.DEFAULT_MODEL_ID
        val chain = AiModelCatalog.fallbackChainFor(preferredModelId)
        return executeWithFallback(chain) { model, apiKey ->
            dispatchChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userMessage,
                enableTools = false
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

    override suspend fun transcribeAudio(audioBase64: String, mimeType: String): Result<String> {
        if (isTesting) return Result.success("كم رصيدي الحالي؟")
        val apiKey = keyResolver.resolveKey(AiProviderType.GEMINI)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure("مفتاح Google Gemini غير مضبوط لتحويل الصوت إلى نص.", AiProviderType.GEMINI.displayName)
            )
        }
        val models = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-2.5-flash-lite")
        var lastErr: Exception? = null
        for (modelId in models) {
            try {
                val transcript = geminiClient.transcribeAudio(apiKey, modelId, audioBase64, mimeType)
                failedAuthFingerprints.remove(AiProviderType.GEMINI)
                return Result.success(transcript)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[AiProviderType.GEMINI] = keyFingerprint(apiKey)
                return Result.failure(e)
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: AiFailureException.AiServiceFailure("تعذّر تحويل التسجيل الصوتي إلى نص."))
    }

    override suspend fun synthesizeSpeech(
        text: String,
        voiceName: String
    ): Result<com.qdash.domain.repository.AiSynthesizedAudio> {
        if (isTesting) return Result.failure(UnsupportedOperationException("TTS disabled in tests"))
        val apiKey = keyResolver.resolveKey(AiProviderType.GEMINI)
        if (apiKey.isBlank()) {
            return Result.failure(
                AiFailureException.ConfigurationFailure("مفتاح Google Gemini غير مضبوط لتوليد الصوت.", AiProviderType.GEMINI.displayName)
            )
        }
        val models = listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview")
        var lastErr: Exception? = null
        for (modelId in models) {
            try {
                val audio = geminiClient.synthesizeSpeech(apiKey, modelId, text, voiceName)
                failedAuthFingerprints.remove(AiProviderType.GEMINI)
                return Result.success(audio)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[AiProviderType.GEMINI] = keyFingerprint(apiKey)
                return Result.failure(e)
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: AiFailureException.AiServiceFailure("تعذّر توليد الرد الصوتي حالياً."))
    }

    override fun getProviderKeySources(): Map<AiProviderType, AiKeySource> = keyResolver.allKeySources()

    override fun clearProviderAuthCache() {
        failedAuthFingerprints.clear()
    }

    private suspend fun dispatchChat(
        apiKey: String,
        model: AiModelInfo,
        systemPrompt: String?,
        history: List<AiChatMessage>,
        userPrompt: String,
        enableTools: Boolean,
        jsonMode: Boolean = false,
        temperature: Double? = null,
        onToolCreatedTransaction: (() -> Unit)? = null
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
                temperature = temperature,
                onToolCreatedTransaction = onToolCreatedTransaction
            )
            else -> openAiClient.generateChat(
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                enableTools = enableTools,
                jsonMode = jsonMode,
                temperature = temperature,
                onToolCreatedTransaction = onToolCreatedTransaction
            )
        }
    }

    /**
     * Tries each candidate model in order with:
     * - Skipping providers with empty keys
     * - Skipping cached auth-failed providers on fallback (index > 0), while still allowing explicit retry of index 0
     * - Skipping remaining candidates of a provider immediately once it throws AuthFailure in this call
     * - Never swallowing CancellationException
     */
    private suspend fun <T> executeWithFallback(
        chain: List<AiModelInfo>,
        block: suspend (AiModelInfo, String) -> T
    ): T {
        val skippedProvidersThisCall = HashSet<AiProviderType>()
        var lastException: Exception? = null

        for ((index, model) in chain.withIndex()) {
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

            try {
                val result = block(model, apiKey)
                failedAuthFingerprints.remove(model.provider)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailureException.AuthFailure) {
                failedAuthFingerprints[model.provider] = keyFingerprint(apiKey)
                skippedProvidersThisCall.add(model.provider)
                lastException = e
                AiHttpClient.logWarning("AiRepository", "Auth failed for ${model.provider.displayName} (${model.id}): ${e.message}")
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

    private fun shouldInterceptAsDraft(normalized: String): Boolean {
        if (normalized.contains("suggestnewcategory") || normalized.contains("\"categoryid\"") || normalized.contains("json")) {
            return false
        }
        if (normalized.contains("سجل المعاملات") || normalized.contains("سجل الإنفاق") || normalized.contains("سجل العمليات")) {
            return false
        }
        return DRAFT_COMMAND_PREFIX.containsMatchIn(normalized) && NUMBER_REGEX.containsMatchIn(normalized)
    }

    private suspend fun buildLocalDraftResponse(originalPrompt: String, normalized: String): AiResponse? {
        val amount = NUMBER_REGEX.find(normalized)?.value?.replace(',', '.')?.toDoubleOrNull()
        if (amount == null || !amount.isFinite() || amount <= 0.0) return null

        val isIncome = normalized.contains("دخل") || normalized.contains("مدخول") ||
            normalized.contains("راتب") || normalized.contains("شهرية") || normalized.contains("income")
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
        return AiResponse(
            replyText = "لقد قمت بإنشاء مسودة لمعاملة بقيمة **$amount دج**. هل تريد تأكيد تسجيلها؟",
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

    private fun isAuthKnownFailed(provider: AiProviderType, key: String): Boolean =
        failedAuthFingerprints[provider] == keyFingerprint(key)

    companion object {
        private val DRAFT_COMMAND_PREFIX = Regex("^(?:أضف|اضف|إضافة|سجّل|سجل|add|insert|record)\\s+")
        private val NUMBER_REGEX = Regex("\\d+(?:[.,]\\d+)?")
    }
}

class AiAllProvidersFailedException(message: String) : Exception(message)
