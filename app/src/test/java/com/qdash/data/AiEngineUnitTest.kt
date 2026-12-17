package com.qdash.data

import com.qdash.data.ai.AiHttpClient
import com.qdash.data.ai.AiToolExecutor
import com.qdash.data.ai.GeminiApiClient
import com.qdash.data.ai.OpenAiCompatibleClient
import com.qdash.data.ai.optNonNullString
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.ChatSender
import com.qdash.domain.model.DailyFinancialAggregate
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.TransactionRepository
import com.qdash.domain.usecase.transaction.BulkEditParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineUnitTest {

    @Test
    fun catalog_hasUniqueIds_allProviders_andValidMigrations() {
        val all = AiModelCatalog.ALL_MODELS
        assertEquals(50, all.size)
        val ids = all.map { it.id }
        assertEquals("Catalog IDs must be unique", ids.size, ids.toSet().size)
        assertEquals(AiProviderType.entries.toSet(), all.map { it.provider }.toSet())

        assertEquals("gemini-4-hydrogen-high", AiModelCatalog.migrateLegacyModelId("gemini-3.6-flash-high"))
        assertEquals("gemini-3.8-flash", AiModelCatalog.migrateLegacyModelId("gemini-2.5-pro"))
        assertEquals("openrouter/free", AiModelCatalog.migrateLegacyModelId("nvidia/llama-nemotron-embed-vl-1b-v2:free"))
        assertEquals("opencode/deepseek-v4.1-flash-free", AiModelCatalog.migrateLegacyModelId("opencode/deepseek-v4-flash-free"))
        assertEquals("z-ai/glm-5.3:free", AiModelCatalog.migrateLegacyModelId("glm-5.1"))
        assertEquals(AiModelCatalog.DEFAULT_MODEL_ID, AiModelCatalog.migrateLegacyModelId(null))
        assertEquals(AiModelCatalog.DEFAULT_MODEL_ID, AiModelCatalog.migrateLegacyModelId("   "))
        assertEquals(AiModelCatalog.DEFAULT_MODEL_ID, AiModelCatalog.migrateLegacyModelId("non-existent-model"))
    }

    @Test
    fun catalog_routesProvidersWithoutCollision_andDeduplicatesFallbacks() {
        val orModel = AiModelCatalog.resolveModel("nvidia/nemotron-3.5-lightning:free")
        assertEquals(AiProviderType.OPENROUTER, orModel.provider)
        assertEquals("nvidia/nemotron-3.5-lightning:free", orModel.apiModelId)

        val nimModel = AiModelCatalog.resolveModel("nvidia-nim/nvidia/nemotron-3.5-lightning-30b-a3b")
        assertEquals(AiProviderType.NVIDIA, nimModel.provider)
        assertEquals("nvidia/nemotron-3.5-lightning-30b-a3b", nimModel.apiModelId)

        val ocModel = AiModelCatalog.resolveModel("opencode/deepseek-v4.1-flash-free")
        assertEquals(AiProviderType.OPENCODE, ocModel.provider)
        assertEquals("deepseek-v4.1-flash-free", ocModel.apiModelId)

        val arModel = AiModelCatalog.resolveModel("agentrouter/glm-5.3")
        assertEquals(AiProviderType.AGENTROUTER, arModel.provider)
        assertEquals("glm-5.3", arModel.apiModelId)

        // Selecting gemini-4-hydrogen-high must NOT duplicate (GEMINI, gemini-4-hydrogen) in the fallback chain
        val chain = AiModelCatalog.fallbackChainFor("gemini-4-hydrogen-high")
        val keys = chain.map { it.provider to it.apiModelId }
        assertEquals(keys.size, keys.toSet().size)
        assertEquals("gemini-4-hydrogen-high", chain.first().id)

        val fastChain = AiModelCatalog.fallbackChainFor(null, fast = true)
        assertEquals(AiModelCatalog.DEFAULT_FAST_MODEL_ID, fastChain.first().id)
        assertEquals(fastChain.size, fastChain.map { it.provider to it.apiModelId }.toSet().size)

        val visionChain = AiModelCatalog.visionFallbackChain("gemini-4-hydrogen")
        assertTrue(visionChain.all { it.supportsVision })
        assertEquals(visionChain.size, visionChain.map { it.provider to it.apiModelId }.toSet().size)
    }

    @Test
    fun geminiParseContentParts_skipsThoughts_andExtractsParallelFunctionCalls() {
        val content = JSONObject().put(
            "parts",
            JSONArray()
                .put(JSONObject().put("thought", true).put("text", "internal reasoning"))
                .put(JSONObject().put("text", "سأتحقق من الحسابات."))
                .put(
                    JSONObject()
                        .put("thoughtSignature", "sig-abc")
                        .put("functionCall", JSONObject().put("name", "get_accounts").put("args", JSONObject()))
                )
                .put(
                    JSONObject()
                        .put("functionCall", JSONObject().put("name", "get_categories").put("args", JSONObject()))
                )
                .put(JSONObject().put("text", "لحظة من فضلك."))
        )

        val parsed = GeminiApiClient.parseContentParts(content)
        assertEquals("سأتحقق من الحسابات.\nلحظة من فضلك.", parsed.text)
        assertFalse(parsed.text.contains("internal reasoning"))
        assertEquals(2, parsed.functionCalls.size)
        assertEquals("get_accounts", parsed.functionCalls[0].getString("name"))
        assertEquals("get_categories", parsed.functionCalls[1].getString("name"))
    }

    @Test
    fun openAiExtractVisibleContent_handlesNullThinkTagsAndArrays() {
        assertEquals("", OpenAiCompatibleClient.extractVisibleContent(JSONObject()))
        assertEquals("", OpenAiCompatibleClient.extractVisibleContent(JSONObject().put("content", JSONObject.NULL)))
        assertEquals("", OpenAiCompatibleClient.extractVisibleContent(JSONObject().put("content", "null")))
        assertEquals(
            "رصيدك 5000 دج",
            OpenAiCompatibleClient.extractVisibleContent(
                JSONObject().put("content", "<think>secret plan</think>\nرصيدك 5000 دج")
            )
        )
        assertEquals(
            "مقدمة",
            OpenAiCompatibleClient.extractVisibleContent(
                JSONObject().put("content", "مقدمة<think>truncated")
            )
        )
        val arrayMsg = JSONObject().put(
            "content",
            JSONArray()
                .put(JSONObject().put("type", "reasoning").put("text", "hidden"))
                .put(JSONObject().put("type", "text").put("text", "السطر الأول"))
                .put(JSONObject().put("type", "text").put("text", "السطر الثاني"))
        )
        assertEquals("السطر الأول\nالسطر الثاني", OpenAiCompatibleClient.extractVisibleContent(arrayMsg))
    }

    @Test
    fun httpClient_sanitizeHistory_optNonNull_extractJson_andClassifyErrors() {
        val rawHistory = listOf(
            AiChatMessage(sender = ChatSender.AI, message = "leading bot", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.USER, message = "مرحبا", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.USER, message = "كم رصيدي؟", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.AI, message = "   ", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.AI, message = "5000 دج", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.AI, message = "بالتفصيل", sessionTitle = "s"),
            AiChatMessage(sender = ChatSender.USER, message = "السؤال الجديد", sessionTitle = "s")
        )
        val sanitized = AiHttpClient.sanitizeHistory(rawHistory, userPrompt = "السؤال الجديد")
        assertEquals(2, sanitized.size)
        assertEquals(ChatSender.USER, sanitized[0].sender)
        assertEquals("مرحبا\n\nكم رصيدي؟", sanitized[0].message)
        assertEquals(ChatSender.AI, sanitized[1].sender)
        assertEquals("5000 دج\n\nبالتفصيل", sanitized[1].message)

        val json = JSONObject("""{"a": null, "b": "null", "c": "  ", "d": "قيمة"}""")
        assertNull(json.optNonNullString("a"))
        assertNull(json.optNonNullString("b"))
        assertNull(json.optNonNullString("c"))
        assertNull(json.optNonNullString("missing"))
        assertEquals("قيمة", json.optNonNullString("d"))

        val fenced = "<think>ok</think>\n```json\n{\"amount\": 250}\n```"
        assertEquals("""{"amount": 250}""", AiHttpClient.extractJsonBlock(fenced))

        val authErr = AiHttpClient.classifyHttpError(AiProviderType.OPENCODE, 401, """{"error":{"message":"api_key_expired"}}""")
        assertTrue(authErr is AiFailureException.AuthFailure)
        val rateErr = AiHttpClient.classifyHttpError(AiProviderType.GEMINI, 429, """{"error":{"message":"quota exceeded"}}""")
        assertTrue(rateErr is AiFailureException.RateLimitFailure)
        val billingErr = AiHttpClient.classifyHttpError(AiProviderType.OPENROUTER, 402, """{"error":{"message":"credits"}}""")
        assertTrue(billingErr is AiFailureException.RateLimitFailure)
        val notFound = AiHttpClient.classifyHttpError(AiProviderType.GEMINI, 404, """{"error":{"message":"not found"}}""")
        assertTrue(notFound is AiFailureException.AiServiceFailure)
    }

    @Test
    fun toolExecutor_validatesInputs_andBuildsConsistentSchemas() = runBlocking {
        val insertedTxs = mutableListOf<Transaction>()
        val categories = mutableListOf(
            Category(id = 1, name = "طعام", type = CategoryType.EXPENSE, icon = "food", color = "#FF0000")
        )
        val accounts = listOf(
            Account(id = 10, name = "كاش", type = AccountType.CASH, balance = 10_000.0, color = "#00FF00", icon = "cash", isDefault = true),
            Account(id = 20, name = "CCP", type = AccountType.CCP, balance = 25_000.0, color = "#0000FF", icon = "ccp")
        )

        val txRepo = object : TransactionRepository {
            override fun getAllTransactions(): Flow<List<Transaction>> = flowOf(insertedTxs.toList())
            override fun getTransactionsByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(emptyList())
            override fun searchTransactions(query: String): Flow<List<Transaction>> = flowOf(emptyList())
            override fun getTransactionsByDateRange(startDate: Long, endDate: Long): Flow<List<Transaction>> = flowOf(emptyList())
            override fun getRecentTransactions(limit: Int): Flow<List<Transaction>> = flowOf(emptyList())
            override suspend fun getTransactionById(id: Long): Transaction? = insertedTxs.firstOrNull { it.id == id }
            override suspend fun insertTransaction(transaction: Transaction): Long {
                val id = (insertedTxs.size + 100).toLong()
                insertedTxs.add(transaction.copy(id = id))
                return id
            }
            override suspend fun updateTransaction(transaction: Transaction) {}
            override suspend fun deleteTransaction(transaction: Transaction) {}
            override suspend fun deleteTransactionById(id: Long) { insertedTxs.removeAll { it.id == id } }
            override suspend fun isTransactionAlreadyInserted(type: TransactionType, note: String, startDate: Long, endDate: Long) = false
            override fun getDailyFinancialAggregatesForRange(startDate: Long, endDate: Long): Flow<List<DailyFinancialAggregate>> = flowOf(emptyList())
            override suspend fun deleteTransactionsBulk(ids: List<Long>) {}
            override suspend fun updateTransactionsCategoryBulk(ids: List<Long>, newCategoryId: Long) {}
            override suspend fun bulkEditTransactions(params: BulkEditParams): Result<Int> = Result.success(0)
            override suspend fun getPeakTransactionHours(): List<Int> = emptyList()
        }
        val accRepo = object : AccountRepository {
            override fun getAllAccounts(): Flow<List<Account>> = flowOf(accounts)
            override fun getArchivedAccounts(): Flow<List<Account>> = flowOf(emptyList())
            override fun getActiveAccounts(): Flow<List<Account>> = flowOf(accounts)
            override suspend fun getAccountById(id: Long): Account? = accounts.firstOrNull { it.id == id }
            override suspend fun insertAccount(account: Account): Long = 0
            override suspend fun updateAccount(account: Account) {}
            override suspend fun deleteAccount(account: Account) {}
            override suspend fun archiveAccount(id: Long) {}
            override suspend fun unarchiveAccount(id: Long) {}
            override suspend fun deactivateAccount(id: Long) {}
            override suspend fun activateAccount(id: Long) {}
            override suspend fun setDefaultAccount(id: Long) {}
            override suspend fun getTransactionCountForAccount(id: Long): Int = 0
        }
        val catRepo = object : CategoryRepository {
            override fun getAllCategories(): Flow<List<Category>> = flowOf(categories.toList())
            override fun getRootCategories(): Flow<List<Category>> = flowOf(categories.toList())
            override fun getSubcategories(parentId: Long): Flow<List<Category>> = flowOf(emptyList())
            override fun searchCategories(query: String): Flow<List<Category>> = flowOf(emptyList())
            override suspend fun getCategoryById(id: Long): Category? = categories.firstOrNull { it.id == id }
            override suspend fun getTransactionCountForCategory(id: Long): Int = 0
            override suspend fun insertCategory(category: Category): Long {
                val id = (categories.size + 1).toLong()
                categories.add(category.copy(id = id))
                return id
            }
            override suspend fun insertCategories(categories: List<Category>) {}
            override suspend fun updateCategory(category: Category) {}
            override suspend fun deleteCategory(category: Category) {}
            override suspend fun deleteSubcategoriesForParent(parentId: Long) {}
            override suspend fun mergeCategories(sourceCategoryId: Long, targetCategoryId: Long) {}
            override suspend fun moveCategory(categoryId: Long, newParentId: Long?) {}
        }

        val executor = AiToolExecutor(txRepo, accRepo, catRepo)
        val geminiSchemas = executor.buildGeminiFunctionDeclarations()
        val openAiSchemas = executor.buildOpenAiToolsJson()
        assertEquals(7, geminiSchemas.length())
        assertEquals(7, openAiSchemas.length())
        for (i in 0 until openAiSchemas.length()) {
            val params = openAiSchemas.getJSONObject(i).getJSONObject("function").getJSONObject("parameters")
            assertEquals("object", params.getString("type"))
        }

        // Negative amount
        val negRes = executor.execute("create_transaction", JSONObject().put("amount", -50).put("type", "EXPENSE"))
        assertEquals("error", negRes.optString("status"))

        // Transfer without toAccountId
        val badTransfer = executor.execute("create_transaction", JSONObject().put("amount", 1000).put("type", "TRANSFER").put("accountId", 10))
        assertEquals("error", badTransfer.optString("status"))

        // Transfer to same account
        val sameTransfer = executor.execute("create_transaction", JSONObject().put("amount", 1000).put("type", "TRANSFER").put("accountId", 10).put("toAccountId", 10))
        assertEquals("error", sameTransfer.optString("status"))

        // Duplicate category guarded
        val dupCat = executor.execute("create_category", JSONObject().put("name", "طعام").put("type", "EXPENSE"))
        assertEquals("success", dupCat.getString("status"))
        assertTrue(dupCat.getBoolean("alreadyExisted"))
        assertEquals(1, categories.size)

        // Delete missing transaction
        val delMissing = executor.execute("delete_transaction", JSONObject().put("id", 9999))
        assertEquals("error", delMissing.optString("status"))

        // Valid expense
        var callbackCount = 0
        val okRes = executor.execute(
            "create_transaction",
            JSONObject().put("amount", 350).put("type", "EXPENSE").put("note", "قهوة"),
            onToolCreatedTransaction = { callbackCount++ }
        )
        assertEquals("success", okRes.getString("status"))
        assertEquals(350.0, okRes.getDouble("amount"), 0.01)
        assertEquals("خمسة وثلاثين ألف سنتيم", okRes.getString("amountCentimesWords"))
        assertEquals(1, callbackCount)
        assertEquals(1, insertedTxs.size)
        assertNotNull(insertedTxs.first().categoryId)
    }
}
