package com.qdash.data.ai

import com.qdash.core.utils.AmountConversionEngine
import com.qdash.core.utils.FormatterUtils
import com.qdash.data.categorization.AlgerianKeywordDictionary
import com.qdash.data.categorization.KeywordMatcher
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionKind
import com.qdash.domain.model.TransactionType
import com.qdash.domain.repository.AccountRepository
import com.qdash.domain.repository.CategoryRepository
import com.qdash.domain.repository.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Unified tool schema builder (Gemini + OpenAI-compatible) and safe local tool executor.
 */
class AiToolExecutor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository
) {
    private val keywordMatcher = KeywordMatcher()

    private val cachedGeminiDeclarations: JSONArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        JSONArray().apply {
            for (spec in TOOL_SPECS) {
                put(JSONObject().apply {
                    put("name", spec.name)
                    put("description", spec.description)
                    if (spec.properties.isNotEmpty()) {
                        put("parameters", buildSchema(spec, uppercaseTypes = true))
                    }
                })
            }
        }
    }

    private val cachedOpenAiTools: JSONArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        JSONArray().apply {
            for (spec in TOOL_SPECS) {
                put(JSONObject().apply {
                    put("type", "function")
                    put("function", JSONObject().apply {
                        put("name", spec.name)
                        put("description", spec.description)
                        // Always include an explicit object schema for strict OpenAI-compatible gateways
                        put("parameters", buildSchema(spec, uppercaseTypes = false))
                    })
                })
            }
        }
    }

    fun buildGeminiFunctionDeclarations(): JSONArray = cachedGeminiDeclarations

    fun buildOpenAiToolsJson(): JSONArray = cachedOpenAiTools

    suspend fun execute(
        name: String,
        args: JSONObject,
        onToolCreatedTransaction: (() -> Unit)? = null
    ): JSONObject {
        return try {
            when (name) {
                "get_accounts" -> handleGetAccounts()
                "get_transactions" -> handleGetTransactions(args)
                "get_categories" -> handleGetCategories()
                "create_transaction" -> handleCreateTransaction(args, onToolCreatedTransaction)
                "create_category" -> handleCreateCategory(args)
                "update_transaction" -> handleUpdateTransaction(args)
                "delete_transaction" -> handleDeleteTransaction(args)
                else -> errorJson("Unknown tool call: $name")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorJson(e.message ?: "Unknown tool execution error")
        }
    }

    private suspend fun handleGetAccounts(): JSONObject {
        val accounts = accountRepository.getAllAccounts().first().filter { !it.isArchived }
        val array = JSONArray()
        for (acc in accounts) {
            array.put(JSONObject().apply {
                put("id", acc.id)
                put("name", acc.name)
                put("balance", acc.balance)
                put("currency", acc.currency)
                if (isDzdCurrency(acc.currency)) {
                    put("balanceCentimesWords", colloquialSigned(acc.balance))
                }
                put("type", acc.type.name)
                put("isDefault", acc.isDefault)
                put("isActive", acc.isActive)
            })
        }
        return JSONObject().put("status", "success").put("accounts", array)
    }

    private suspend fun handleGetTransactions(args: JSONObject): JSONObject {
        val limit = args.optInt("limit", 25).coerceIn(1, 100)
        val typeFilter = args.optNonNullString("type")?.uppercase(Locale.US)
        val days = args.optInt("days", 0).coerceIn(0, 3650)
        val cutoff = if (days > 0) System.currentTimeMillis() - days * 86_400_000L else 0L

        val (categories, accounts, all) = coroutineScope {
            val catDef = async { categoryRepository.getAllCategories().first().associateBy { it.id } }
            val accDef = async { accountRepository.getAllAccounts().first().associateBy { it.id } }
            val txDef = async { transactionRepository.getAllTransactions().first() }
            Triple(catDef.await(), accDef.await(), txDef.await())
        }
        val filtered = all
            .asSequence()
            .filter { cutoff == 0L || it.date >= cutoff }
            .filter { typeFilter == null || it.type.name == typeFilter }
            .sortedByDescending { it.date }
            .toList()

        val totalAmount = filtered.sumOf { it.amount }
        val array = JSONArray()
        for (tr in filtered.take(limit)) {
            array.put(JSONObject().apply {
                put("id", tr.id)
                put("amount", tr.amount)
                put("type", tr.type.name)
                put("accountId", tr.accountId)
                put("accountName", accounts[tr.accountId]?.name ?: "")
                put("currency", accounts[tr.accountId]?.currency ?: "DZD")
                put("categoryId", tr.categoryId ?: JSONObject.NULL)
                put("categoryName", categories[tr.categoryId]?.name ?: "")
                put("note", tr.note ?: "")
                put("date", FormatterUtils.formatIsoDateTime(tr.date, '-').substring(0, 10))
            })
        }
        return JSONObject()
            .put("status", "success")
            .put("totalMatchingCount", filtered.size)
            .put("returnedCount", array.length())
            .put("totalMatchingAmount", totalAmount)
            .put("transactions", array)
    }

    private suspend fun handleGetCategories(): JSONObject {
        val categories = categoryRepository.getAllCategories().first()
        val catMap = categories.associateBy { it.id }
        val array = JSONArray()
        for (cat in categories) {
            array.put(JSONObject().apply {
                put("id", cat.id)
                put("name", cat.name)
                put("type", cat.type.name)
                if (cat.parentId != null) {
                    put("parentId", cat.parentId)
                    put("parentName", catMap[cat.parentId]?.name ?: "")
                }
            })
        }
        return JSONObject().put("status", "success").put("categories", array)
    }

    private suspend fun handleCreateTransaction(
        args: JSONObject,
        onToolCreatedTransaction: (() -> Unit)?
    ): JSONObject {
        val amount = args.optDouble("amount", Double.NaN)
        if (!amount.isFinite() || amount <= 0.0) {
            return errorJson("Amount must be a positive number.")
        }
        val typeStr = args.optNonNullString("type")?.uppercase(Locale.US)
            ?: return errorJson("Missing required field: type.")
        val txType = try {
            TransactionType.valueOf(typeStr)
        } catch (_: IllegalArgumentException) {
            return errorJson("Invalid transaction type: $typeStr")
        }

        val rawCategoryId = args.optNullableLong("categoryId") ?: -1L
        val rawAccountId = args.optNullableLong("accountId") ?: -1L
        val rawToAccountId = args.optNullableLong("toAccountId")
        val note = args.optNonNullString("note")
        val txDate = parseOptionalDate(args.optNonNullString("date")) ?: System.currentTimeMillis()

        val accounts = accountRepository.getAllAccounts().first()
        val activeAccounts = accounts.filter { !it.isArchived }
        val resolvedAccount = accounts.firstOrNull { it.id == rawAccountId }
            ?: activeAccounts.firstOrNull { it.isDefault }
            ?: activeAccounts.firstOrNull()
            ?: accounts.firstOrNull()
            ?: return errorJson("No accounts found to record transaction.")

        val resolvedToAccountId = if (txType == TransactionType.TRANSFER) {
            val dest = accounts.firstOrNull { it.id == rawToAccountId }
                ?: return errorJson("Transfers require a valid toAccountId.")
            if (dest.id == resolvedAccount.id) {
                return errorJson("Source and destination accounts must be different.")
            }
            dest.id
        } else {
            null
        }

        val categories = categoryRepository.getAllCategories().first()
        val typedCategories = categories.filter { it.type.name == txType.name }
        val resolvedCategoryId = if (txType == TransactionType.TRANSFER) {
            null
        } else {
            typedCategories.firstOrNull { it.id == rawCategoryId }?.id
                ?: note?.let { n -> matchCategoryByDictionary(n, txType.name, typedCategories) }
                ?: categories.firstOrNull { it.id == rawCategoryId }?.id
                ?: typedCategories.firstOrNull()?.id
        }

        val newTransaction = Transaction(
            amount = amount,
            type = txType,
            categoryId = resolvedCategoryId,
            accountId = resolvedAccount.id,
            toAccountId = resolvedToAccountId,
            note = note,
            isDebit = txType != TransactionType.INCOME,
            date = txDate,
            occurredAt = System.currentTimeMillis()
        )
        val id = transactionRepository.insertTransaction(newTransaction)
        onToolCreatedTransaction?.invoke()
        return JSONObject()
            .put("status", "success")
            .put("insertedId", id)
            .put("amount", amount)
            .put("currency", resolvedAccount.currency)
            .apply {
                if (isDzdCurrency(resolvedAccount.currency)) {
                    put("amountCentimesWords", colloquialSigned(amount))
                }
            }
            .put("accountName", resolvedAccount.name)
            .put("categoryName", categories.firstOrNull { it.id == resolvedCategoryId }?.name ?: JSONObject.NULL)
    }

    private suspend fun handleCreateCategory(args: JSONObject): JSONObject {
        val catName = args.optNonNullString("name")
            ?: return errorJson("Category name must not be blank.")
        val typeStr = args.optNonNullString("type")?.uppercase(Locale.US)
            ?: return errorJson("Missing required field: type.")
        val catType = try {
            CategoryType.valueOf(typeStr)
        } catch (_: IllegalArgumentException) {
            return errorJson("Invalid category type: $typeStr")
        }
        val parentId = args.optNullableLong("parentId")

        val existing = categoryRepository.getAllCategories().first().firstOrNull {
            it.type == catType && it.name.trim().equals(catName, ignoreCase = true)
        }
        if (existing != null) {
            return JSONObject()
                .put("status", "success")
                .put("insertedId", existing.id)
                .put("alreadyExisted", true)
        }

        val id = categoryRepository.insertCategory(
            Category(
                name = catName,
                type = catType,
                icon = "category",
                color = "#6C63FF",
                parentId = parentId
            )
        )
        return JSONObject().put("status", "success").put("insertedId", id)
    }

    private suspend fun handleUpdateTransaction(args: JSONObject): JSONObject {
        val id = args.optNullableLong("id") ?: return errorJson("Missing required field: id.")
        val existing = transactionRepository.getTransactionById(id)
            ?: return errorJson("Transaction not found with ID: $id")

        val amount = if (args.has("amount") && !args.isNull("amount")) {
            val v = args.optDouble("amount", Double.NaN)
            if (!v.isFinite() || v <= 0.0) return errorJson("Amount must be a positive number.")
            v
        } else existing.amount

        val newType = args.optNonNullString("type")?.uppercase(Locale.US)?.let {
            try { TransactionType.valueOf(it) } catch (_: IllegalArgumentException) {
                return errorJson("Invalid transaction type: $it")
            }
        } ?: existing.type

        val newKind = if (newType != existing.type) {
            when (newType) {
                TransactionType.INCOME -> TransactionKind.INCOME
                TransactionType.EXPENSE -> TransactionKind.EXPENSE
                TransactionType.TRANSFER -> TransactionKind.TRANSFER
            }
        } else existing.kind
        val newIsDebit = if (newType != existing.type) newType != TransactionType.INCOME else existing.isDebit

        val categoryId = if (args.has("categoryId")) args.optNullableLong("categoryId") else existing.categoryId
        val accountId = args.optNullableLong("accountId") ?: existing.accountId
        if (accountId != existing.accountId) {
            val exists = accountRepository.getAllAccounts().first().any { it.id == accountId }
            if (!exists) return errorJson("Account not found with ID: $accountId")
        }
        val note = if (args.has("note")) args.optNonNullString("note") else existing.note

        transactionRepository.updateTransaction(
            existing.copy(
                amount = amount,
                type = newType,
                kind = newKind,
                isDebit = newIsDebit,
                categoryId = categoryId,
                accountId = accountId,
                note = note
            )
        )
        val updatedAcc = accountRepository.getAllAccounts().first().firstOrNull { it.id == accountId }
        val updatedCurrency = updatedAcc?.currency ?: "DZD"
        return JSONObject()
            .put("status", "success")
            .put("updatedId", id)
            .put("amount", amount)
            .put("currency", updatedCurrency)
            .apply {
                if (isDzdCurrency(updatedCurrency)) {
                    put("amountCentimesWords", colloquialSigned(amount))
                }
            }
    }

    private suspend fun handleDeleteTransaction(args: JSONObject): JSONObject {
        val id = args.optNullableLong("id") ?: return errorJson("Missing required field: id.")
        val existing = transactionRepository.getTransactionById(id)
            ?: return errorJson("Transaction not found with ID: $id")
        transactionRepository.deleteTransactionById(existing.id)
        return JSONObject().put("status", "success").put("deletedId", id)
    }

    private fun matchCategoryByDictionary(
        note: String,
        txTypeName: String,
        typedCategories: List<Category>
    ): Long? {
        val kwMatch = AlgerianKeywordDictionary.findMatchingCategory(keywordMatcher.normalize(note), txTypeName)
            ?: return null
        val targets = listOfNotNull(
            kwMatch.seededSubcategoryTarget,
            kwMatch.subcategoryName,
            kwMatch.seededCategoryTarget,
            kwMatch.categoryName
        )
        return typedCategories.firstOrNull { cat ->
            targets.any { t -> cat.name.equals(t, ignoreCase = true) || cat.name.contains(t) }
        }?.id
    }

    private fun parseOptionalDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(raw)?.time
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key) ?: return null
        return when (value) {
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull()
            else -> null
        }
    }

    private fun isDzdCurrency(currency: String?): Boolean {
        val c = currency?.trim().orEmpty()
        return c.isEmpty() || c.equals("DZD", ignoreCase = true) || c.equals("DA", ignoreCase = true) || c == "دج" || c == "د.ج"
    }

    private fun colloquialSigned(amountDzd: Double): String {
        val words = AmountConversionEngine.getAlgerianColloquialWords(kotlin.math.abs(amountDzd))
        return if (amountDzd < 0.0 && words != "صفر سنتيم") "ناقص $words" else words
    }

    private fun errorJson(message: String): JSONObject =
        JSONObject().put("status", "error").put("message", message)

    private fun buildSchema(spec: ToolSpec, uppercaseTypes: Boolean): JSONObject {
        fun t(raw: String) = if (uppercaseTypes) raw.uppercase(Locale.US) else raw.lowercase(Locale.US)
        val props = JSONObject()
        for ((propName, prop) in spec.properties) {
            props.put(propName, JSONObject().apply {
                put("type", t(prop.type))
                if (prop.description.isNotBlank()) put("description", prop.description)
                if (prop.enumValues != null) put("enum", JSONArray(prop.enumValues))
            })
        }
        return JSONObject().apply {
            put("type", t("object"))
            put("properties", props)
            if (spec.required.isNotEmpty()) put("required", JSONArray(spec.required))
        }
    }

    private data class PropSpec(
        val type: String,
        val description: String = "",
        val enumValues: List<String>? = null
    )

    private data class ToolSpec(
        val name: String,
        val description: String,
        val properties: Map<String, PropSpec> = emptyMap(),
        val required: List<String> = emptyList()
    )

    companion object {
        val MUTATING_TOOLS: Set<String> = setOf(
            "create_transaction",
            "create_category",
            "update_transaction",
            "delete_transaction"
        )

        private val TOOL_SPECS = listOf(
            ToolSpec(
                name = "get_accounts",
                description = "Retrieves all non-archived accounts including ids, names, balances, currencies, and types."
            ),
            ToolSpec(
                name = "get_transactions",
                description = "Retrieves recent transactions sorted newest first, with optional limit, type, and days filter.",
                properties = mapOf(
                    "limit" to PropSpec("integer", "Maximum transactions to return (1-100, default 25)."),
                    "type" to PropSpec("string", "Optional filter.", listOf("EXPENSE", "INCOME", "TRANSFER")),
                    "days" to PropSpec("integer", "Optional lookback window in days (e.g. 1 for today, 7 for week, 30 for month).")
                )
            ),
            ToolSpec(
                name = "get_categories",
                description = "Retrieves all transaction categories and subcategories with their ids and parent info."
            ),
            ToolSpec(
                name = "create_transaction",
                description = "Adds a new expense, income, or transfer transaction. For TRANSFER, toAccountId is required.",
                properties = mapOf(
                    "amount" to PropSpec("number", "Positive transaction amount in the account's base currency (DZD dinars for Algerian accounts, NEVER centimes; e.g. 50 ألف سنتيم = 500, مليون = 10000)."),
                    "type" to PropSpec("string", "Transaction type.", listOf("EXPENSE", "INCOME", "TRANSFER")),
                    "categoryId" to PropSpec("integer", "Category ID (optional for TRANSFER)."),
                    "accountId" to PropSpec("integer", "Source/primary account ID."),
                    "toAccountId" to PropSpec("integer", "Destination account ID (required when type is TRANSFER)."),
                    "note" to PropSpec("string", "Optional description or merchant note."),
                    "date" to PropSpec("string", "Optional date in YYYY-MM-DD format (defaults to today).")
                ),
                required = listOf("amount", "type", "accountId")
            ),
            ToolSpec(
                name = "create_category",
                description = "Creates a new category or subcategory only when no suitable existing category exists.",
                properties = mapOf(
                    "name" to PropSpec("string", "Category name."),
                    "type" to PropSpec("string", "Category type.", listOf("EXPENSE", "INCOME")),
                    "parentId" to PropSpec("integer", "Optional parent category ID.")
                ),
                required = listOf("name", "type")
            ),
            ToolSpec(
                name = "update_transaction",
                description = "Updates an existing transaction by ID.",
                properties = mapOf(
                    "id" to PropSpec("integer", "Transaction ID."),
                    "amount" to PropSpec("number", "New positive amount in the account's base currency (DZD dinars for Algerian accounts, NEVER centimes)."),
                    "type" to PropSpec("string", "New type.", listOf("EXPENSE", "INCOME", "TRANSFER")),
                    "categoryId" to PropSpec("integer", "New category ID."),
                    "accountId" to PropSpec("integer", "New account ID."),
                    "note" to PropSpec("string", "New note.")
                ),
                required = listOf("id")
            ),
            ToolSpec(
                name = "delete_transaction",
                description = "Deletes an existing transaction by ID (use only when explicitly asked by the user).",
                properties = mapOf(
                    "id" to PropSpec("integer", "Transaction ID to delete.")
                ),
                required = listOf("id")
            )
        )
    }
}
