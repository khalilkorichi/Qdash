package com.qdash.data.ai

import com.qdash.domain.ai.AiModelInfo
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.ChatSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Unified OpenAI-compatible Chat Completions client serving:
 * OpenRouter, OpenCode Zen, NVIDIA NIM, and AgentRouter.
 *
 * Uses only standard, documented request headers and supports multi-round parallel tool calling,
 * JSON extraction, multimodal `image_url` data URIs, and `<think>` tag stripping.
 */
class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient,
    private val toolExecutor: AiToolExecutor? = null
) {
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
        onToolCreatedTransaction: (() -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey, model.provider)
        val sanitized = AiHttpClient.sanitizeHistory(history, userPrompt)
        val messages = JSONArray()
        if (!systemPrompt.isNullOrBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        for (msg in sanitized) {
            val role = if (msg.sender == ChatSender.USER) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", msg.message))
        }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))

        val effectiveMaxTokens = maxTokens ?: if (model.supportsThinking) 4096 else 2048
        var useTools = enableTools && model.supportsTools && toolExecutor != null
        var useJsonFormat = jsonMode && model.supportsJsonMode

        for (round in 0..AiHttpClient.MAX_TOOL_ROUNDS) {
            val includeToolsThisRound = useTools && round < AiHttpClient.MAX_TOOL_ROUNDS
            val responseJson = postWithRetry(
                provider = model.provider,
                apiKey = apiKey,
                buildBody = {
                    buildPayload(
                        apiModelId = model.apiModelId,
                        messages = messages,
                        includeTools = includeToolsThisRound && useTools,
                        jsonMode = useJsonFormat,
                        maxTokens = effectiveMaxTokens,
                        temperature = temperature
                    )
                },
                canRetryWithoutTools = { includeToolsThisRound && useTools },
                disableTools = { useTools = false },
                canRetryWithoutJsonFormat = { useJsonFormat },
                disableJsonFormat = { useJsonFormat = false }
            )

            val messageObj = extractFirstMessage(responseJson, model.provider)
            val toolCalls = messageObj.optJSONArray("tool_calls")

            if (toolCalls != null && toolCalls.length() > 0 && toolExecutor != null && round < AiHttpClient.MAX_TOOL_ROUNDS) {
                messages.put(JSONObject(messageObj.toString()))
                for (i in 0 until toolCalls.length()) {
                    val toolCall = toolCalls.optJSONObject(i) ?: continue
                    val fnObj = toolCall.optJSONObject("function") ?: continue
                    val fnName = fnObj.optNonNullString("name") ?: continue
                    val callId = toolCall.optNonNullString("id") ?: "call_${round}_$i"
                    val rawArgs = fnObj.optNonNullString("arguments") ?: "{}"
                    val parsedArgs = try {
                        JSONObject(rawArgs)
                    } catch (_: Exception) {
                        JSONObject()
                    }
                    val toolResult = toolExecutor.execute(fnName, parsedArgs, onToolCreatedTransaction)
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
            temperature = 0.1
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
        val fastClient = httpClient.newBuilder()
            .callTimeout(18, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "Reply OK"))
        val payload = buildPayload(
            apiModelId = model.apiModelId,
            messages = messages,
            includeTools = false,
            jsonMode = false,
            maxTokens = if (model.supportsThinking) 256 else 32,
            temperature = 0.0
        )
        val start = System.currentTimeMillis()
        val (code, body) = executeRaw(fastClient, model.provider, apiKey, payload)
        if (code !in 200..299) {
            throw AiHttpClient.classifyHttpError(model.provider, code, body)
        }
        val msg = extractFirstMessage(JSONObject(body), model.provider)
        if (extractVisibleContent(msg).isBlank() && msg.optNonNullString("reasoning").isNullOrBlank()) {
            throw AiFailureException.AiServiceFailure("استجابة فارغة أثناء الفحص.")
        }
        System.currentTimeMillis() - start
    }

    private suspend fun postWithRetry(
        provider: AiProviderType,
        apiKey: String,
        buildBody: () -> JSONObject,
        canRetryWithoutTools: () -> Boolean,
        disableTools: () -> Unit,
        canRetryWithoutJsonFormat: () -> Boolean,
        disableJsonFormat: () -> Unit
    ): JSONObject {
        while (true) {
            val (code, body) = executeRaw(httpClient, provider, apiKey, buildBody())
            if (code in 200..299) {
                return JSONObject(body)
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

    private suspend fun executeRaw(
        client: OkHttpClient,
        provider: AiProviderType,
        apiKey: String,
        payload: JSONObject
    ): Pair<Int, String> {
        val url = "${provider.baseUrl}/chat/completions"
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .post(payload.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE))

        if (provider == AiProviderType.OPENROUTER) {
            builder.header("HTTP-Referer", AiHttpClient.OPENROUTER_REFERER)
            builder.header("X-Title", AiHttpClient.OPENROUTER_TITLE)
        }

        return try {
            client.newCall(builder.build()).awaitResponse().use { response ->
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
        temperature: Double?
    ): JSONObject = JSONObject().apply {
        put("model", apiModelId)
        put("messages", messages)
        put("max_tokens", maxTokens)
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
