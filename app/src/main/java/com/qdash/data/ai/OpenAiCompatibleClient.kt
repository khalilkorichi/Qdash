package com.qdash.data.ai

import com.qdash.domain.ai.AiModelInfo
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.ChatSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Unified OpenAI-compatible Chat Completions client serving:
 * OpenRouter, OpenCode Zen, NVIDIA NIM, and AgentRouter.
 *
 * Uses only standard, documented request headers and supports SSE streaming,
 * multi-round parallel tool calling, cached compatibility quirks, multimodal
 * `image_url` data URIs, and `<think>` tag stripping.
 */
class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient,
    private val toolExecutor: AiToolExecutor? = null
) {
    private val fastPingClient: OkHttpClient by lazy {
        httpClient.newBuilder().callTimeout(18, TimeUnit.SECONDS).readTimeout(18, TimeUnit.SECONDS).build()
    }
    private val unsupportedToolsModels = ConcurrentHashMap.newKeySet<String>()
    private val unsupportedJsonFormatModels = ConcurrentHashMap.newKeySet<String>()

    private fun modelKey(model: AiModelInfo): String = "${model.provider.name}:${model.apiModelId}"

    suspend fun generateChat(
        apiKey: String,
        model: AiModelInfo,
        systemPrompt: String?,
        history: List<AiChatMessage>,
        userPrompt: String,
        enableTools: Boolean = false,
        jsonMode: Boolean = false,
        maxTokens: Int? = null,
        temperature: Double? = null,
        maxHistoryMessages: Int = 14,
        maxAssistantHistoryChars: Int = 0,
        onToolCreatedTransaction: (() -> Unit)? = null,
        onDatabaseMutated: (() -> Unit)? = null,
        onPartialText: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey, model.provider)
        val sanitized = AiHttpClient.sanitizeHistory(
            history = history,
            userPrompt = userPrompt,
            maxMessages = maxHistoryMessages,
            maxAssistantChars = maxAssistantHistoryChars
        )
        val messages = JSONArray()
        if (!systemPrompt.isNullOrBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        for (msg in sanitized) {
            val role = if (msg.sender == ChatSender.USER) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", msg.message))
        }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))

        val key = modelKey(model)
        val effectiveMaxTokens = maxTokens ?: if (model.supportsThinking) 2048 else 1536
        var useTools = enableTools && model.supportsTools && toolExecutor != null && key !in unsupportedToolsModels
        var useJsonFormat = jsonMode && model.supportsJsonMode && key !in unsupportedJsonFormatModels

        for (round in 0..AiHttpClient.MAX_TOOL_ROUNDS) {
            val includeToolsThisRound = useTools && round < AiHttpClient.MAX_TOOL_ROUNDS
            var emittedAny = false
            val messageObj = executeTurnWithRetry(
                provider = model.provider,
                apiKey = apiKey,
                stream = onPartialText != null,
                buildBody = { streaming ->
                    buildPayload(
                        apiModelId = model.apiModelId,
                        messages = messages,
                        includeTools = includeToolsThisRound && useTools,
                        jsonMode = useJsonFormat,
                        maxTokens = effectiveMaxTokens,
                        temperature = temperature,
                        stream = streaming
                    )
                },
                canRetryWithoutTools = { includeToolsThisRound && useTools },
                disableTools = {
                    useTools = false
                    unsupportedToolsModels.add(key)
                },
                canRetryWithoutJsonFormat = { useJsonFormat },
                disableJsonFormat = {
                    useJsonFormat = false
                    unsupportedJsonFormatModels.add(key)
                },
                onPartialText = onPartialText?.let { cb ->
                    { partial ->
                        emittedAny = true
                        cb(partial)
                    }
                }
            )

            val toolCalls = messageObj.optJSONArray("tool_calls")
            if (toolCalls != null && toolCalls.length() > 0 && toolExecutor != null && round < AiHttpClient.MAX_TOOL_ROUNDS) {
                if (onPartialText != null && emittedAny) onPartialText("")
                messages.put(JSONObject(messageObj.toString()))

                val executed = coroutineScope {
                    (0 until toolCalls.length()).mapNotNull { i ->
                        val toolCall = toolCalls.optJSONObject(i) ?: return@mapNotNull null
                        val fnObj = toolCall.optJSONObject("function") ?: return@mapNotNull null
                        val fnName = fnObj.optNonNullString("name") ?: return@mapNotNull null
                        val callId = toolCall.optNonNullString("id") ?: "call_${round}_$i"
                        val rawArgs = fnObj.optNonNullString("arguments") ?: "{}"
                        val parsedArgs = try {
                            JSONObject(rawArgs)
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        async {
                            val toolResult = toolExecutor.execute(fnName, parsedArgs, onToolCreatedTransaction)
                            if (fnName in AiToolExecutor.MUTATING_TOOLS && toolResult.optString("status") == "success") {
                                onDatabaseMutated?.invoke()
                            }
                            Triple(callId, fnName, toolResult)
                        }
                    }.awaitAll()
                }
                for ((callId, fnName, toolResult) in executed) {
                    messages.put(JSONObject().apply {
                        put("role", "tool")
                        put("tool_call_id", callId)
                        put("name", fnName)
                        put("content", toolResult.toString())
                    })
                }
                continue
            }

            val content = extractVisibleContent(messageObj)
            if (content.isBlank()) {
                throw AiFailureException.AiServiceFailure("تلقيت استجابة فارغة من ${model.provider.displayName}.")
            }
            return@withContext content
        }

        throw AiFailureException.AiServiceFailure("تجاوز المساعد الحد الأقصى لخطوات تنفيذ الأدوات.")
    }

    suspend fun generateVisionJson(
        apiKey: String,
        model: AiModelInfo,
        promptText: String,
        imageBase64: String,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey, model.provider)
        val contentParts = JSONArray().apply {
            put(JSONObject().put("type", "text").put("text", promptText))
            put(JSONObject().apply {
                put("type", "image_url")
                put("image_url", JSONObject().put("url", "data:$mimeType;base64,$imageBase64"))
            })
        }
        val messages = JSONArray().put(
            JSONObject().put("role", "user").put("content", contentParts)
        )
        val payload = buildPayload(
            apiModelId = model.apiModelId,
            messages = messages,
            includeTools = false,
            jsonMode = false,
            maxTokens = if (model.supportsThinking) 2048 else 1024,
            temperature = 0.1,
            stream = false
        )
        val (code, body) = executeRaw(httpClient, model.provider, apiKey, payload)
        if (code !in 200..299) {
            throw AiHttpClient.classifyHttpError(model.provider, code, body)
        }
        val content = extractVisibleContent(extractFirstMessage(JSONObject(body), model.provider))
        content.ifBlank {
            throw AiFailureException.AiServiceFailure("لم يُرجع ${model.provider.displayName} نصاً لتحليل الصورة.")
        }
    }

    suspend fun pingModel(apiKey: String, model: AiModelInfo): Long = withContext(Dispatchers.IO) {
        requireKey(apiKey, model.provider)
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "Reply OK"))
        val payload = buildPayload(
            apiModelId = model.apiModelId,
            messages = messages,
            includeTools = false,
            jsonMode = false,
            maxTokens = if (model.supportsThinking) 256 else 32,
            temperature = 0.0,
            stream = false
        )
        val start = System.currentTimeMillis()
        val (code, body) = executeRaw(fastPingClient, model.provider, apiKey, payload)
        if (code !in 200..299) {
            throw AiHttpClient.classifyHttpError(model.provider, code, body)
        }
        val msg = extractFirstMessage(JSONObject(body), model.provider)
        if (extractVisibleContent(msg).isBlank() && msg.optNonNullString("reasoning").isNullOrBlank()) {
            throw AiFailureException.AiServiceFailure("استجابة فارغة أثناء الفحص.")
        }
        System.currentTimeMillis() - start
    }

    private suspend fun executeTurnWithRetry(
        provider: AiProviderType,
        apiKey: String,
        stream: Boolean,
        buildBody: (Boolean) -> JSONObject,
        canRetryWithoutTools: () -> Boolean,
        disableTools: () -> Unit,
        canRetryWithoutJsonFormat: () -> Boolean,
        disableJsonFormat: () -> Unit,
        onPartialText: ((String) -> Unit)?
    ): JSONObject {
        var useStream = stream
        while (true) {
            if (useStream) {
                when (val outcome = executeStreamTurn(provider, apiKey, buildBody(true), onPartialText)) {
                    is StreamOutcome.Success -> return outcome.message
                    is StreamOutcome.HttpError -> {
                        if (canRetryWithoutTools() && AiHttpClient.isToolsUnsupportedError(outcome.code, outcome.body)) {
                            disableTools()
                            continue
                        }
                        if (canRetryWithoutJsonFormat() && (outcome.code == 400 || outcome.code == 422) && outcome.body.lowercase().contains("response_format")) {
                            disableJsonFormat()
                            continue
                        }
                        if ((outcome.code == 400 || outcome.code == 422) && outcome.body.lowercase().contains("stream")) {
                            useStream = false
                            continue
                        }
                        throw AiHttpClient.classifyHttpError(provider, outcome.code, outcome.body)
                    }
                }
            } else {
                val (code, body) = executeRaw(httpClient, provider, apiKey, buildBody(false))
                if (code in 200..299) {
                    return extractFirstMessage(JSONObject(body), provider)
                }
                if (canRetryWithoutTools() && AiHttpClient.isToolsUnsupportedError(code, body)) {
                    disableTools()
                    continue
                }
                if (canRetryWithoutJsonFormat() && (code == 400 || code == 422) && body.lowercase().contains("response_format")) {
                    disableJsonFormat()
                    continue
                }
                throw AiHttpClient.classifyHttpError(provider, code, body)
            }
        }
    }

    private sealed interface StreamOutcome {
        data class Success(val message: JSONObject) : StreamOutcome
        data class HttpError(val code: Int, val body: String) : StreamOutcome
    }

    private suspend fun executeStreamTurn(
        provider: AiProviderType,
        apiKey: String,
        payload: JSONObject,
        onPartialText: ((String) -> Unit)?
    ): StreamOutcome {
        val request = buildRequest(provider, apiKey, payload, acceptSse = true)
        return try {
            httpClient.newCall(request).awaitResponse().use { response ->
                val code = response.code
                val respBody = response.body
                if (code !in 200..299 || respBody == null) {
                    return StreamOutcome.HttpError(code, respBody?.string().orEmpty())
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/json")) {
                    val msg = extractFirstMessage(JSONObject(respBody.string()), provider)
                    return StreamOutcome.Success(msg)
                }
                val rawContent = StringBuilder()
                val toolCallsByIndex = TreeMap<Int, ToolCallBuilder>()
                var lastVisibleLen = 0
                BufferedReader(InputStreamReader(respBody.byteStream(), Charsets.UTF_8)).use { reader ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = reader.readLine() ?: break
                        val data = AiHttpClient.extractSseData(line) ?: continue
                        val json = try {
                            JSONObject(data)
                        } catch (_: Exception) {
                            continue
                        }
                        val delta = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
                        val deltaContent = delta.opt("content")
                        if (deltaContent is String && deltaContent.isNotEmpty()) {
                            rawContent.append(deltaContent)
                            if (toolCallsByIndex.isEmpty() && onPartialText != null) {
                                val visible = AiHttpClient.stripReasoningTags(rawContent.toString())
                                if (visible.length > lastVisibleLen) {
                                    lastVisibleLen = visible.length
                                    onPartialText(visible)
                                }
                            }
                        }
                        val tcArr = delta.optJSONArray("tool_calls")
                        if (tcArr != null) {
                            for (i in 0 until tcArr.length()) {
                                val tc = tcArr.optJSONObject(i) ?: continue
                                val idx = tc.optInt("index", i)
                                val builder = toolCallsByIndex.getOrPut(idx) { ToolCallBuilder() }
                                tc.optNonNullString("id")?.let { builder.id = it }
                                tc.optJSONObject("function")?.let { fn ->
                                    fn.optNonNullString("name")?.let { builder.name = it }
                                    val argsFrag = fn.opt("arguments")
                                    if (argsFrag is String) builder.arguments.append(argsFrag)
                                }
                            }
                        }
                    }
                }
                val message = JSONObject().put("role", "assistant")
                if (rawContent.isNotEmpty()) message.put("content", rawContent.toString())
                if (toolCallsByIndex.isNotEmpty()) {
                    val arr = JSONArray()
                    for ((_, b) in toolCallsByIndex) {
                        arr.put(JSONObject().apply {
                            put("id", b.id)
                            put("type", "function")
                            put("function", JSONObject().put("name", b.name).put("arguments", b.arguments.toString()))
                        })
                    }
                    message.put("tool_calls", arr)
                }
                StreamOutcome.Success(message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiFailureException) {
            throw e
        } catch (e: IOException) {
            throw AiFailureException.NetworkFailure("فشل الاتصال بخادم ${provider.displayName}: ${e.localizedMessage}", e)
        }
    }

    private class ToolCallBuilder {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private fun buildRequest(
        provider: AiProviderType,
        apiKey: String,
        payload: JSONObject,
        acceptSse: Boolean
    ): Request {
        val url = "${provider.baseUrl}/chat/completions"
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .post(payload.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE))
        if (acceptSse) builder.header("Accept", "text/event-stream")
        if (provider == AiProviderType.OPENROUTER) {
            builder.header("HTTP-Referer", AiHttpClient.OPENROUTER_REFERER)
            builder.header("X-Title", AiHttpClient.OPENROUTER_TITLE)
        }
        return builder.build()
    }

    private suspend fun executeRaw(
        client: OkHttpClient,
        provider: AiProviderType,
        apiKey: String,
        payload: JSONObject
    ): Pair<Int, String> {
        val request = buildRequest(provider, apiKey, payload, acceptSse = false)
        return try {
            client.newCall(request).awaitResponse().use { response ->
                response.code to (response.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw AiFailureException.NetworkFailure(
                "فشل الاتصال بخادم ${provider.displayName}: ${e.localizedMessage}",
                e
            )
        }
    }

    private fun buildPayload(
        apiModelId: String,
        messages: JSONArray,
        includeTools: Boolean,
        jsonMode: Boolean,
        maxTokens: Int,
        temperature: Double?,
        stream: Boolean
    ): JSONObject = JSONObject().apply {
        put("model", apiModelId)
        put("messages", messages)
        put("max_tokens", maxTokens)
        if (stream) put("stream", true)
        if (temperature != null) put("temperature", temperature)
        if (jsonMode) put("response_format", JSONObject().put("type", "json_object"))
        if (includeTools && toolExecutor != null) {
            put("tools", toolExecutor.buildOpenAiToolsJson())
        }
    }

    private fun requireKey(apiKey: String, provider: AiProviderType) {
        if (apiKey.isBlank()) {
            throw AiFailureException.ConfigurationFailure(
                "مفتاح ${provider.displayName} غير مضبوط. أضفه من الإعدادات ← متقدم.",
                provider.displayName
            )
        }
    }

    companion object {
        internal fun extractFirstMessage(responseJson: JSONObject, provider: AiProviderType): JSONObject {
            val choices = responseJson.optJSONArray("choices")
            if (choices == null || choices.length() == 0) {
                throw AiFailureException.AiServiceFailure("لم يتم إنشاء استجابة بواسطة ${provider.displayName}.")
            }
            return choices.getJSONObject(0).optJSONObject("message")
                ?: throw AiFailureException.AiServiceFailure("تلقيت رداً فارغاً من ${provider.displayName}.")
        }

        internal fun extractVisibleContent(messageObj: JSONObject): String {
            val contentRaw = messageObj.opt("content")
            val text = when (contentRaw) {
                null, JSONObject.NULL -> ""
                is String -> contentRaw
                is JSONArray -> buildString {
                    for (i in 0 until contentRaw.length()) {
                        val part = contentRaw.optJSONObject(i) ?: continue
                        if (part.optString("type") == "text") {
                            part.optNonNullString("text")?.let {
                                if (isNotEmpty()) append("\n")
                                append(it)
                            }
                        }
                    }
                }
                else -> contentRaw.toString()
            }
            val cleaned = AiHttpClient.stripReasoningTags(text)
            if (cleaned.equals("null", ignoreCase = true)) return ""
            return cleaned
        }
    }
}
