package com.qdash.data.ai

import com.qdash.data.local.dao.SalaryDistributionDao
import com.qdash.data.local.entities.SalaryDistributionEntity
import com.qdash.data.local.entities.SalaryEnvelopeEntity
import com.qdash.data.repository.TtsAudioLruCache
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiSpeechTextFormatter
import com.qdash.domain.ai.AiSystemPromptBuilder
import com.qdash.domain.ai.AiThinkingLevel
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.BudgetGoal
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.ChatSender
import com.qdash.domain.model.DailyFinancialAggregate
import com.qdash.domain.model.Debt
import com.qdash.domain.model.DebtPayment
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.AiSynthesizedAudio
import com.qdash.domain.repository.BudgetGoalRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.DebtRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.transaction.BulkEditParams
import com.qdash.presentation.ai.components.AiVoiceSpeaker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AiLatencyOptimizationTest {

    @Test
    fun speechFormatter_extractReadySentences_handlesArabicDecimalsAndTail() {
        val (empty, tail0) = AiSpeechTextFormatter.extractReadySentences("   ", isFirst = true)
        assertTrue(empty.isEmpty())
        assertEquals("   ", tail0)

        val stream = "رصيدك الحالي 1250.50 دينار جزائري. هل تريد تفاصيل الحسابات؟ سأساعدك الآن"
        val (ready, tail) = AiSpeechTextFormatter.extractReadySentences(stream, isFirst = true)
        assertEquals(
            listOf("رصيدك الحالي 1250.50 دينار جزائري.", "هل تريد تفاصيل الحسابات؟"),
            ready
        )
        assertEquals("سأساعدك الآن", tail.trim())

        // Long single sentence without period splits cleanly on Arabic comma for fast TTFA
        val runOn = "لقد أنفقت هذا الشهر مبلغاً جيداً على البقالة، ويمكنك توفير المزيد خلال الأسبوع القادم إذا التزمت بالميزانية اليومية"
        val (commaReady, commaTail) = AiSpeechTextFormatter.extractReadySentences(runOn, isFirst = true, commaSplitChars = 80)
        assertEquals(1, commaReady.size)
        assertTrue(commaReady[0].endsWith("،"))
        assertTrue(commaTail.trim().startsWith("ويمكنك"))
    }

    @Test
    fun speechFormatter_splitForStreaming_keepsLeadingChunkShort() {
        val text = "رصيدك الحالي 5000 دينار جزائري. صرفت اليوم 350 ديناراً على القهوة. " +
            "مصروفك الشهري لا يزال ضمن الحد المسموح به بشكل ممتاز. هل تريد إضافة معاملة جديدة الآن؟"
        val chunks = AiSpeechTextFormatter.splitForStreaming(text, firstChunkMaxChars = 85, nextChunkMaxChars = 180)
        assertTrue(chunks.size >= 2)
        assertTrue("First chunk should be short: ${chunks[0].length}", chunks[0].length <= 85)
    }

    @Test
    fun httpClient_sseParsing_minimalThinkingDetection_andHistoryTrimming() {
        assertNull(AiHttpClient.extractSseData(": keep-alive"))
        assertNull(AiHttpClient.extractSseData("event: message"))
        assertNull(AiHttpClient.extractSseData("data:   "))
        assertNull(AiHttpClient.extractSseData("data: [DONE]"))
        assertEquals("""{"ok":1}""", AiHttpClient.extractSseData("""data: {"ok":1}"""))

        assertTrue(
            AiHttpClient.isMinimalThinkingUnsupportedError(
                400,
                """{"error":{"message":"Thinking level MINIMAL is not supported for this model."}}"""
            )
        )
        assertFalse(AiHttpClient.isMinimalThinkingUnsupportedError(400, """{"error":{"message":"Invalid JSON"}}"""))

        val history = listOf(
            AiChatMessage(sender = ChatSender.USER, message = "س1", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.AI, message = "أ".repeat(500), sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.USER, message = "س2", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.AI, message = "ج2", sessionTitle = "s")
        )
        val trimmed = AiHttpClient.sanitizeHistory(history, "س3", maxMessages = 4, maxAssistantChars = 100)
        assertEquals(4, trimmed.size)
        assertTrue(trimmed[1].message.length <= 101)
        assertTrue(trimmed[1].message.endsWith("…"))
        assertEquals("ج2", trimmed[3].message)
    }

    @Test
    fun geminiStreamAccumulator_preservesSpacesSkipsThoughtsAndKeepsSignatures() {
        val acc = GeminiApiClient.StreamTurnAccumulator()
        val ev1 = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("thought", true).put("text", "secret "))
                    )
                )
            )
        )
        val ev2 = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "مرحباً "))
                    )
                )
            )
        )
        val ev3 = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", "بك!"))
                            .put(
                                JSONObject()
                                    .put("thoughtSignature", "sig-xyz")
                                    .put("functionCall", JSONObject().put("name", "get_accounts").put("args", JSONObject()))
                            )
                    )
                )
            )
        )

        assertFalse(acc.appendEvent(ev1))
        assertTrue(acc.appendEvent(ev2))
        assertEquals("مرحباً ", acc.visibleText())
        assertTrue(acc.appendEvent(ev3))
        assertEquals("مرحباً بك!", acc.visibleText())
        assertTrue(acc.sawAnyCandidate)
        assertEquals(1, acc.functionCalls.size)
        assertEquals(4, acc.rawParts.length())
        assertEquals("sig-xyz", acc.rawParts.getJSONObject(3).getString("thoughtSignature"))

        val blocked = GeminiApiClient.StreamTurnAccumulator()
        blocked.appendEvent(JSONObject().put("promptFeedback", JSONObject().put("blockReason", "SAFETY")))
        assertFalse(blocked.sawAnyCandidate)
        assertEquals("SAFETY", blocked.blockReason)
    }

    @Test
    fun voiceSpeaker_stripWavHeaderIfPcm_roundTripsMono16BitWav() {
        val pcm = byteArrayOf(0x10, 0x20, 0x30, 0x40, -0x01, 0x7F, 0x00, 0x01)
        val wav = GeminiApiClient.pcm16ToWav(pcm, sampleRate = 24_000, channels = 1)
        val parsed = AiVoiceSpeaker.stripWavHeaderIfPcm(wav)
        assertNotNull(parsed)
        assertEquals(24_000, parsed!!.first)
        assertEquals(44, parsed.second)
        assertEquals(pcm.size, parsed.third)
        assertArrayEquals(pcm, wav.copyOfRange(parsed.second, parsed.second + parsed.third))

        // Stereo WAV rejected (AudioTrack is configured mono)
        val stereoWav = GeminiApiClient.pcm16ToWav(pcm, sampleRate = 24_000, channels = 2)
        assertNull(AiVoiceSpeaker.stripWavHeaderIfPcm(stereoWav))
        assertNull(AiVoiceSpeaker.stripWavHeaderIfPcm(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun ttsAudioLruCache_evictsByEntryCountAndByteBudget() {
        val cache = TtsAudioLruCache(maxEntries = 2, maxTotalBytes = 10)
        val k1 = TtsAudioLruCache.keyOf(" Kore ", "مرحبا ")
        assertEquals(TtsAudioLruCache.keyOf("kore", "مرحبا"), k1)

        cache.put("a", AiSynthesizedAudio(ByteArray(4), "audio/wav"))
        cache.put("b", AiSynthesizedAudio(ByteArray(4), "audio/wav"))
        assertEquals(2, cache.size())
        assertEquals(8, cache.totalBytes())

        // Touch "a" so "b" becomes least-recently-used
        assertNotNull(cache.get("a"))
        cache.put("c", AiSynthesizedAudio(ByteArray(4), "audio/wav"))
        assertNull(cache.get("b"))
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("c"))

        // Byte budget eviction: inserting 8 bytes forces eviction of "a" (4 bytes) keeping "c" (4) out too -> only "d"
        cache.put("d", AiSynthesizedAudio(ByteArray(8), "audio/wav"))
        assertEquals(1, cache.size())
        assertEquals(8, cache.totalBytes())
        assertNotNull(cache.get("d"))

        // Oversized entry ignored
        cache.put("huge", AiSynthesizedAudio(ByteArray(12), "audio/wav"))
        assertNull(cache.get("huge"))
        assertEquals(1, cache.size())
    }

    @Test
    fun catalog_defaultsAndFastVoiceChain() {
        assertEquals("gemini-3.5-flash-lite", AiModelCatalog.DEFAULT_MODEL_ID)
        assertEquals(AiThinkingLevel.MINIMAL, AiModelCatalog.findById("gemini-3.1-flash-lite")?.thinkingLevel)
        assertEquals(AiThinkingLevel.LOW, AiModelCatalog.findById("gemini-flash-latest")?.thinkingLevel)
        assertEquals(AiThinkingLevel.LOW, AiModelCatalog.findById("gemini-flash-lite-latest")?.thinkingLevel)

        // Heavy Gemini thinking model moves behind fast Lite models in voice mode
        val voiceFromHydrogen = AiModelCatalog.fastVoiceChain("gemini-4-hydrogen")
        assertEquals("gemini-3.5-flash-lite", voiceFromHydrogen.first().id)
        assertTrue(voiceFromHydrogen.any { it.apiModelId == "gemini-4-hydrogen" })
        assertEquals(voiceFromHydrogen.size, voiceFromHydrogen.map { it.provider to it.apiModelId }.toSet().size)

        // Non-Gemini explicit model stays primary
        val voiceFromOpenRouter = AiModelCatalog.fastVoiceChain("openrouter/free")
        assertEquals("openrouter/free", voiceFromOpenRouter.first().id)
        assertEquals(AiProviderType.OPENROUTER, voiceFromOpenRouter.first().provider)
    }

    @Test
    fun systemPromptBuilder_omitsMarkdownRuleInVoiceMode() {
        val textPrompt = AiSystemPromptBuilder.buildChatPrompt("سياق", toolsEnabled = true, voiceMode = false)
        assertTrue(textPrompt.contains("عناوين فرعية"))
        assertTrue(textPrompt.contains("مليون = 10,000 دج"))

        val voicePrompt = AiSystemPromptBuilder.buildChatPrompt("سياق", toolsEnabled = true, voiceMode = true)
        assertFalse(voicePrompt.contains("عناوين فرعية"))
        assertTrue(voicePrompt.contains("ممنوع تماماً استخدام Markdown"))
        assertTrue(voicePrompt.contains("ابدأ الجملة الأولى بالإجابة المباشرة"))
    }

    @Test
    fun dbContextBuilder_compactVsFull_exactTotals_andTtlCache() = runBlocking {
        var fakeNow = 1_700_000_000_000L
        val txQueries = AtomicInteger(0)

        val accounts = listOf(
            Account(1, "كاش", AccountType.CASH, 10_000.0, color = "#000", icon = "c", isDefault = true),
            Account(2, "CCP", AccountType.CCP, 5_000.0, color = "#000", icon = "c")
        )
        val categories = listOf(
            Category(1, "طعام", CategoryType.EXPENSE, "f", "#000"),
            Category(2, "قهوة", CategoryType.EXPENSE, "f", "#000", parentId = 1),
            Category(3, "راتب", CategoryType.INCOME, "s", "#000")
        )
        val txs = listOf(
            Transaction(1, 200.0, TransactionType.EXPENSE, 2, 1, note = "إسبريسو", date = fakeNow),
            Transaction(2, 1_500.0, TransactionType.EXPENSE, 1, 1, note = "غداء", date = fakeNow - 1_000),
            Transaction(3, 50_000.0, TransactionType.INCOME, 3, 2, note = "شهرية", date = fakeNow - 2_000)
        )

        val builder = AiDatabaseContextBuilder(
            salaryDistributionDao = emptySalaryDao(),
            transactionRepository = simpleTxRepo(txs) { txQueries.incrementAndGet() },
            accountRepository = simpleAccRepo(accounts),
            categoryRepository = simpleCatRepo(categories),
            budgetGoalRepository = emptyBudgetRepo(),
            debtRepository = emptyDebtRepo(),
            clockMs = { fakeNow }
        )

        val compact = builder.build(compact = true)
        assertTrue(compact.contains("15000.0 DZD"))
        assertTrue(compact.contains("مصاريف=1700.0"))
        assertTrue(compact.contains("دخل=50000.0"))
        assertTrue(compact.contains("محجوبة للاختصار"))
        assertEquals(1, txQueries.get())

        // Cache hit within 8s TTL
        fakeNow += 3_000L
        assertEquals(compact, builder.build(compact = true))
        assertEquals(1, txQueries.get())

        // Full mode uses compact id:name format and misses compact cache
        val full = builder.build(compact = false)
        assertTrue(full.contains("1:طعام"))
        assertTrue(full.contains("2:طعام>قهوة"))
        assertTrue(full.contains("3:راتب"))
        assertEquals(2, txQueries.get())

        // Invalidate forces rebuild
        builder.invalidate()
        builder.build(compact = true)
        assertEquals(3, txQueries.get())

        // needsFullContext heuristic
        assertFalse(AiDatabaseContextBuilder.needsFullContext("كم رصيدي الحالي؟"))
        assertTrue(AiDatabaseContextBuilder.needsFullContext("أضف مصروف 500 دج قهوة"))
        assertTrue(AiDatabaseContextBuilder.needsFullContext("شريت خبز ب 100 دج"))
        assertTrue(AiDatabaseContextBuilder.needsFullContext("سلكت الضو بخمسين ألف"))

        // Voice-mode colloquial centime hints
        val withCentimes = builder.build(compact = true, includeColloquialCentimes = true)
        assertTrue(withCentimes.contains("مليون ونص سنتيم"))
        assertTrue(withCentimes.contains("مية وسبعين ألف سنتيم"))
    }

    private fun simpleTxRepo(list: List<Transaction>, onRead: () -> Unit) = object : TransactionRepository {
        override fun getAllTransactions(): Flow<List<Transaction>> { onRead(); return flowOf(list) }
        override fun getTransactionsByAccount(accountId: Long) = flowOf(emptyList<Transaction>())
        override fun searchTransactions(query: String) = flowOf(emptyList<Transaction>())
        override fun getTransactionsByDateRange(startDate: Long, endDate: Long) = flowOf(emptyList<Transaction>())
        override fun getRecentTransactions(limit: Int) = flowOf(emptyList<Transaction>())
        override suspend fun getTransactionById(id: Long): Transaction? = null
        override suspend fun insertTransaction(transaction: Transaction) = 0L
        override suspend fun updateTransaction(transaction: Transaction) {}
        override suspend fun deleteTransaction(transaction: Transaction) {}
        override suspend fun deleteTransactionById(id: Long) {}
        override suspend fun isTransactionAlreadyInserted(type: TransactionType, note: String, startDate: Long, endDate: Long) = false
        override fun getDailyFinancialAggregatesForRange(startDate: Long, endDate: Long) = flowOf(emptyList<DailyFinancialAggregate>())
        override suspend fun deleteTransactionsBulk(ids: List<Long>) {}
        override suspend fun updateTransactionsCategoryBulk(ids: List<Long>, newCategoryId: Long) {}
        override suspend fun bulkEditTransactions(params: BulkEditParams) = Result.success(0)
        override suspend fun getPeakTransactionHours() = emptyList<Int>()
    }

    private fun simpleAccRepo(list: List<Account>) = object : AccountRepository {
        override fun getAllAccounts() = flowOf(list)
        override fun getArchivedAccounts() = flowOf(emptyList<Account>())
        override fun getActiveAccounts() = flowOf(list)
        override suspend fun getAccountById(id: Long): Account? = null
        override suspend fun insertAccount(account: Account) = 0L
        override suspend fun updateAccount(account: Account) {}
        override suspend fun deleteAccount(account: Account) {}
        override suspend fun archiveAccount(id: Long) {}
        override suspend fun unarchiveAccount(id: Long) {}
        override suspend fun deactivateAccount(id: Long) {}
        override suspend fun activateAccount(id: Long) {}
        override suspend fun setDefaultAccount(id: Long) {}
        override suspend fun getTransactionCountForAccount(id: Long) = 0
    }

    private fun simpleCatRepo(list: List<Category>) = object : CategoryRepository {
        override fun getAllCategories() = flowOf(list)
        override fun getRootCategories() = flowOf(list)
        override fun getSubcategories(parentId: Long) = flowOf(emptyList<Category>())
        override fun searchCategories(query: String) = flowOf(emptyList<Category>())
        override suspend fun getCategoryById(id: Long): Category? = null
        override suspend fun getTransactionCountForCategory(id: Long) = 0
        override suspend fun insertCategory(category: Category) = 0L
        override suspend fun insertCategories(categories: List<Category>) {}
        override suspend fun updateCategory(category: Category) {}
        override suspend fun deleteCategory(category: Category) {}
        override suspend fun deleteSubcategoriesForParent(parentId: Long) {}
        override suspend fun mergeCategories(sourceCategoryId: Long, targetCategoryId: Long) {}
        override suspend fun moveCategory(categoryId: Long, newParentId: Long?) {}
    }

    private fun emptyBudgetRepo() = object : BudgetGoalRepository {
        override fun getAllBudgetGoals() = flowOf(emptyList<BudgetGoal>())
        override fun getActiveBudgetGoals() = flowOf(emptyList<BudgetGoal>())
        override suspend fun getBudgetGoalById(id: Long): BudgetGoal? = null
        override suspend fun insertBudgetGoal(budgetGoal: BudgetGoal) = 0L
        override suspend fun updateBudgetGoal(budgetGoal: BudgetGoal) {}
        override suspend fun deleteBudgetGoal(budgetGoal: BudgetGoal) {}
        override suspend fun updateSpentAmount(id: Long, spentAmount: Double) {}
    }

    private fun emptyDebtRepo() = object : DebtRepository {
        override fun getAllDebts() = flowOf(emptyList<Debt>())
        override fun getActiveDebts() = flowOf(emptyList<Debt>())
        override suspend fun getDebtById(id: Long): Debt? = null
        override suspend fun insertDebt(debt: Debt) = 0L
        override suspend fun updateDebt(debt: Debt) {}
        override suspend fun deleteDebt(debt: Debt) {}
        override fun getAllPayments() = flowOf(emptyList<DebtPayment>())
        override fun getPaymentsForDebt(debtId: Long) = flowOf(emptyList<DebtPayment>())
        override suspend fun getPaymentById(id: Long): DebtPayment? = null
        override suspend fun insertPayment(payment: DebtPayment) = 0L
        override suspend fun deletePayment(payment: DebtPayment) {}
        override suspend fun deletePaymentsForDebt(debtId: Long) {}
    }

    private fun emptySalaryDao() = object : SalaryDistributionDao {
        override fun getDistributionForSalary(salaryId: Long) = flowOf<SalaryDistributionEntity?>(null)
        override suspend fun getDistributionForSalaryOnce(salaryId: Long): SalaryDistributionEntity? = null
        override suspend fun insertDistribution(distribution: SalaryDistributionEntity) = 0L
        override suspend fun updateDistribution(distribution: SalaryDistributionEntity) {}
        override suspend fun deleteDistribution(id: Long) {}
        override suspend fun getAllDistributionsOnce() = emptyList<SalaryDistributionEntity>()
        override suspend fun getAllEnvelopesOnce() = emptyList<SalaryEnvelopeEntity>()
        override fun getEnvelopesForDistribution(distributionId: Long) = flowOf(emptyList<SalaryEnvelopeEntity>())
        override suspend fun getEnvelopesForDistributionOnce(distributionId: Long) = emptyList<SalaryEnvelopeEntity>()
        override suspend fun insertEnvelopes(envelopes: List<SalaryEnvelopeEntity>) {}
        override suspend fun updateEnvelope(envelope: SalaryEnvelopeEntity) {}
        override suspend fun deleteEnvelopesForDistribution(distributionId: Long) {}
        override suspend fun updateLinkedCategories(envelopeId: Long, categoryIds: String) {}
        override suspend fun insertEnvelope(envelope: SalaryEnvelopeEntity) = 0L
        override suspend fun updateEnvelopes(envelopes: List<SalaryEnvelopeEntity>) {}
    }
}
