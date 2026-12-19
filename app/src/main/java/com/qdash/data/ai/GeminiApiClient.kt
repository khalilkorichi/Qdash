package com.qdash.data.ai

import android.util.Base64
import com.qdash.domain.ai.AiModelInfo
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiThinkingLevel
import com.qdash.domain.ai.AlgerianDialectGuide
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.ChatSender
import com.qdash.domain.repository.AiSynthesizedAudio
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Gemini v1beta REST client supporting:
 * - True SSE streaming for both text chat and low-latency PCM TTS (`:streamGenerateContent?alt=sse`)
 * - Gemini 3/4 `thinkingLevel` and Gemini 2.5 `thinkingBudget` (with cached auto-fallback on 400)
 * - Filtering out internal `thought: true` parts from visible responses
 * - Multi-round & parallel function calling while preserving raw `thoughtSignature` parts
 * - Stateless JSON mode, multimodal vision (`inlineData`), fast STT, and single-model latency ping
 */
class GeminiApiClient(
    private val httpClient: OkHttpClient,
    private val toolExecutor: AiToolExecutor? = null
) {
    private val fastPingClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(12, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS).build()
    }
    private val sttFastClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(7, TimeUnit.SECONDS).callTimeout(14, TimeUnit.SECONDS).build()
    }
    private val audioClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(14, TimeUnit.SECONDS).callTimeout(22, TimeUnit.SECONDS).build()
    }
    private val ttsClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(16, TimeUnit.SECONDS).callTimeout(32, TimeUnit.SECONDS).build()
    }
    private val streamVoiceClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(8, TimeUnit.SECONDS).callTimeout(28, TimeUnit.SECONDS).build()
    }
    private val streamPrimaryClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(12, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).build()
    }
    private val streamDeepClient: OkHttpClient by lazy {
        httpClient.newBuilder().readTimeout(30, TimeUnit.SECONDS).callTimeout(55, TimeUnit.SECONDS).build()
    }

    private val unsupportedThinkingModels = ConcurrentHashMap.newKeySet<String>()
    private val unsupportedMinimalModels = ConcurrentHashMap.newKeySet<String>()
    private val unsupportedToolsModels = ConcurrentHashMap.newKeySet<String>()
    private val unsupportedSystemModels = ConcurrentHashMap.newKeySet<String>()

    private fun clientForTimeout(readTimeoutMs: Long?): OkHttpClient = when {
        readTimeoutMs == null -> httpClient
        readTimeoutMs <= 8_000L -> streamVoiceClient
        readTimeoutMs <= 12_000L -> streamPrimaryClient
        readTimeoutMs <= 30_000L -> streamDeepClient
        else -> httpClient
    }

    private data class CompatibilityFlags(
        val thinking: Boolean,
        val downgradeMinimalToLow: Boolean,
        val tools: Boolean,
        val system: Boolean
    )

    suspend fun generateChat(
        apiKey: String,
        model: AiModelInfo,
        systemPrompt: String?,
        history: List<AiChatMessage>,
        userPrompt: String,
        enableTools: Boolean = false,
        jsonMode: Boolean = false,
        maxOutputTokens: Int = 2048,
        temperature: Double? = null,
        maxHistoryMessages: Int = 14,
        maxAssistantHistoryChars: Int = 0,
        readTimeoutMs: Long? = null,
        onToolCreatedTransaction: (() -> Unit)? = null,
        onDatabaseMutated: (() -> Unit)? = null,
        onPartialText: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val sanitized = AiHttpClient.sanitizeHistory(
            history = history,
            userPrompt = userPrompt,
            maxMessages = maxHistoryMessages,
            maxAssistantChars = maxAssistantHistoryChars
        )
        val contents = JSONArray()
        for (msg in sanitized) {
            contents.put(textContent(if (msg.sender == ChatSender.USER) "user" else "model", msg.message))
        }
        contents.put(textContent("user", userPrompt))

        val apiId = model.apiModelId
        var flags = CompatibilityFlags(
            thinking = apiId !in unsupportedThinkingModels,
            downgradeMinimalToLow = apiId in unsupportedMinimalModels,
            tools = enableTools && model.supportsTools && toolExecutor != null && apiId !in unsupportedToolsModels,
            system = !systemPrompt.isNullOrBlank() && apiId !in unsupportedSystemModels
        )
        val activeClient = clientForTimeout(readTimeoutMs)

        for (round in 0..AiHttpClient.MAX_TOOL_ROUNDS) {
            val allowToolsThisRound = round < AiHttpClient.MAX_TOOL_ROUNDS
            var currentFlags = flags

            fun buildForFlags(f: CompatibilityFlags): JSONObject {
                val adjustedContents = if (!f.system && !systemPrompt.isNullOrBlank()) {
                    prependSystemToFirstUser(contents, systemPrompt)
                } else contents
                return buildPayload(
                    contents = adjustedContents,
                    systemPrompt = if (f.system) systemPrompt else null,
                    model = model,
                    includeThinking = f.thinking,
                    downgradeMinimalToLow = f.downgradeMinimalToLow,
                    includeTools = f.tools && allowToolsThisRound,
                    jsonMode = jsonMode,
                    maxOutputTokens = maxOutputTokens,
                    temperature = temperature
                )
            }

            val turnResult: TurnResult = executeTurnWithRetry(
                client = activeClient,
                apiKey = apiKey,
                apiModelId = apiId,
                initialFlags = currentFlags,
                modelUsesMinimal = model.thinkingLevel == AiThinkingLevel.MINIMAL,
                stream = onPartialText != null,
                buildBody = ::buildForFlags,
                onFlagsUpdated = { updated ->
                    currentFlags = updated
                    flags = updated
                },
                onPartialText = onPartialText
            )

            if (turnResult.functionCalls.isNotEmpty() && toolExecutor != null && round < AiHttpClient.MAX_TOOL_ROUNDS) {
                if (onPartialText != null && turnResult.emittedAnyText) {
                    onPartialText("")
                }
                // Preserve exact model content object (including thoughtSignature required by Gemini 3/4)
                val modelTurn = JSONObject(turnResult.modelContent.toString()).apply {
                    if (!has("role")) put("role", "model")
                }
                contents.put(modelTurn)

                val executed = coroutineScope {
                    turnResult.functionCalls.mapNotNull { call ->
                        val fnName = call.optNonNullString("name") ?: return@mapNotNull null
                        val fnArgs = call.optJSONObject("args") ?: JSONObject()
                        val callId = call.optNonNullString("id")
                        async {
                            val toolResult = toolExecutor.execute(fnName, fnArgs, onToolCreatedTransaction)
                            if (fnName in AiToolExecutor.MUTATING_TOOLS && toolResult.optString("status") == "success") {
                                onDatabaseMutated?.invoke()
                            }
                            Triple(fnName, callId, toolResult)
                        }
                    }.awaitAll()
                }
                val responseParts = JSONArray()
                for ((fnName, callId, toolResult) in executed) {
                    responseParts.put(JSONObject().apply {
                        put("functionResponse", JSONObject().apply {
                            put("name", fnName)
                            if (callId != null) put("id", callId)
                            put("response", JSONObject().put("result", toolResult))
                        })
                    })
                }
                contents.put(JSONObject().put("role", "user").put("parts", responseParts))
                continue
            }

            val visibleText = turnResult.visibleText.trim()
            if (visibleText.isEmpty()) {
                throw AiFailureException.AiServiceFailure("تلقيت استجابة فارغة من Google Gemini.")
            }
            return@withContext visibleText
        }

        throw AiFailureException.AiServiceFailure("تجاوز المساعد الحد الأقصى لخطوات تنفيذ الأدوات.")
    }

    private data class TurnResult(
        val modelContent: JSONObject,
        val visibleText: String,
        val functionCalls: List<JSONObject>,
        val emittedAnyText: Boolean
    )

    private suspend fun executeTurnWithRetry(
        client: OkHttpClient,
        apiKey: String,
        apiModelId: String,
        initialFlags: CompatibilityFlags,
        modelUsesMinimal: Boolean,
        stream: Boolean,
        buildBody: (CompatibilityFlags) -> JSONObject,
        onFlagsUpdated: (CompatibilityFlags) -> Unit,
        onPartialText: ((String) -> Unit)?
    ): TurnResult {
        var flags = initialFlags
        var useStream = stream
        while (true) {
            val payload = buildBody(flags)
            if (useStream) {
                when (val outcome = executeStreamTurn(client, apiKey, apiModelId, payload, onPartialText)) {
                    is StreamOutcome.Success -> return outcome.result
                    is StreamOutcome.HttpError -> {
                        val next = nextCompatibilityFlags(apiModelId, flags, modelUsesMinimal, outcome.code, outcome.body)
                        if (next != null) {
                            flags = next
                            onFlagsUpdated(next)
                            continue
                        }
                        if (outcome.code == 400 && outcome.body.lowercase().contains("stream")) {
                            useStream = false
                            continue
                        }
                        throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, outcome.code, outcome.body)
                    }
                }
            } else {
                val (code, body) = executeRaw(client, apiKey, apiModelId, payload)
                if (code in 200..299) {
                    val contentObj = extractFirstCandidateContent(JSONObject(body))
                    val parsed = parseContentParts(contentObj)
                    return TurnResult(contentObj, parsed.text, parsed.functionCalls, emittedAnyText = false)
                }
                val next = nextCompatibilityFlags(apiModelId, flags, modelUsesMinimal, code, body)
                if (next != null) {
                    flags = next
                    onFlagsUpdated(next)
                    continue
                }
                throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, code, body)
            }
        }
    }

    private fun nextCompatibilityFlags(
        apiModelId: String,
        flags: CompatibilityFlags,
        modelUsesMinimal: Boolean,
        code: Int,
        body: String
    ): CompatibilityFlags? {
        if (flags.thinking && modelUsesMinimal && !flags.downgradeMinimalToLow &&
            AiHttpClient.isMinimalThinkingUnsupportedError(code, body)
        ) {
            unsupportedMinimalModels.add(apiModelId)
            return flags.copy(downgradeMinimalToLow = true)
        }
        if (flags.thinking && AiHttpClient.isThinkingUnsupportedError(code, body)) {
            unsupportedThinkingModels.add(apiModelId)
            return flags.copy(thinking = false)
        }
        if (flags.tools && AiHttpClient.isToolsUnsupportedError(code, body)) {
            unsupportedToolsModels.add(apiModelId)
            return flags.copy(tools = false)
        }
        if (flags.system && AiHttpClient.isSystemInstructionUnsupportedError(code, body)) {
            unsupportedSystemModels.add(apiModelId)
            return flags.copy(system = false)
        }
        return null
    }

    private sealed interface StreamOutcome {
        data class Success(val result: TurnResult) : StreamOutcome
        data class HttpError(val code: Int, val body: String) : StreamOutcome
    }

    private suspend fun executeStreamTurn(
        client: OkHttpClient,
        apiKey: String,
        apiModelId: String,
        payload: JSONObject,
        onPartialText: ((String) -> Unit)?
    ): StreamOutcome {
        val url = "${AiProviderType.GEMINI.baseUrl}/models/$apiModelId:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .post(payload.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE))
            .build()

        return try {
            client.newCall(request).awaitResponse().use { response ->
                val code = response.code
                val respBody = response.body
                if (code !in 200..299 || respBody == null) {
                    return StreamOutcome.HttpError(code, respBody?.string().orEmpty())
                }
                val acc = StreamTurnAccumulator()
                var emittedAny = false
                BufferedReader(InputStreamReader(respBody.byteStream(), Charsets.UTF_8)).use { reader ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = reader.readLine() ?: break
                        val data = AiHttpClient.extractSseData(line) ?: continue
                        val eventJson = try {
                            JSONObject(data)
                        } catch (_: Exception) {
                            continue
                        }
                        val grew = acc.appendEvent(eventJson)
                        if (grew && acc.functionCalls.isEmpty() && onPartialText != null) {
                            emittedAny = true
                            onPartialText(acc.visibleText())
                        }
                    }
                }
                if (!acc.sawAnyCandidate) {
                    val blockMsg = acc.blockReason?.let { "تم حجب الرد بسبب سياسة المحتوى ($it)." }
                        ?: "لم يتم إنشاء استجابة بواسطة Google Gemini."
                    throw AiFailureException.AiServiceFailure(blockMsg)
                }
                val modelContent = JSONObject()
                    .put("role", "model")
                    .put("parts", acc.rawParts)
                StreamOutcome.Success(
                    TurnResult(
                        modelContent = modelContent,
                        visibleText = acc.visibleText(),
                        functionCalls = acc.functionCalls,
                        emittedAnyText = emittedAny
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiFailureException) {
            throw e
        } catch (e: IOException) {
            throw AiFailureException.NetworkFailure("فشل الاتصال بخادم Google Gemini: ${e.localizedMessage}", e)
        }
    }

    suspend fun generateVisionJson(
        apiKey: String,
        model: AiModelInfo,
        promptText: String,
        imageBase64: String,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val contents = JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", promptText))
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", mimeType)
                        put("data", imageBase64)
                    }))
                })
            }
        )
        val apiId = model.apiModelId
        val initialFlags = CompatibilityFlags(
            thinking = apiId !in unsupportedThinkingModels,
            downgradeMinimalToLow = apiId in unsupportedMinimalModels,
            tools = false,
            system = false
        )
        val result = executeTurnWithRetry(
            client = httpClient,
            apiKey = apiKey,
            apiModelId = apiId,
            initialFlags = initialFlags,
            modelUsesMinimal = model.thinkingLevel == AiThinkingLevel.MINIMAL,
            stream = false,
            buildBody = { f ->
                buildPayload(
                    contents = contents,
                    systemPrompt = null,
                    model = model,
                    includeThinking = f.thinking,
                    downgradeMinimalToLow = f.downgradeMinimalToLow,
                    includeTools = false,
                    jsonMode = true,
                    maxOutputTokens = 1024,
                    temperature = 0.1
                )
            },
            onFlagsUpdated = {},
            onPartialText = null
        )
        result.visibleText.trim().ifEmpty {
            throw AiFailureException.AiServiceFailure("لم يُرجع النموذج نصاً لتحليل الصورة.")
        }
    }

    suspend fun pingModel(apiKey: String, model: AiModelInfo): Long = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val contents = JSONArray().put(textContent("user", "Reply OK"))
        val payload = buildPayload(
            contents = contents,
            systemPrompt = null,
            model = model,
            includeThinking = false,
            downgradeMinimalToLow = false,
            includeTools = false,
            jsonMode = false,
            maxOutputTokens = 64,
            temperature = 0.0
        )
        val start = System.currentTimeMillis()
        val raw = postGenerate(fastPingClient, apiKey, model.apiModelId, payload)
        val parsed = parseContentParts(extractFirstCandidateContent(JSONObject(raw)))
        if (parsed.text.isBlank()) {
            throw AiFailureException.AiServiceFailure("استجابة فارغة أثناء الفحص.")
        }
        System.currentTimeMillis() - start
    }

    suspend fun transcribeAudio(
        apiKey: String,
        apiModelId: String,
        audioBase64: String,
        mimeType: String,
        thinkingLevel: String? = null,
        thinkingBudget: Int? = null,
        accountHints: List<String> = emptyList(),
        useFastTimeout: Boolean = false
    ): String = transcribeAudioStream(
        apiKey = apiKey,
        apiModelId = apiModelId,
        audioBase64 = audioBase64,
        mimeType = mimeType,
        thinkingLevel = thinkingLevel,
        thinkingBudget = thinkingBudget,
        accountHints = accountHints,
        useFastTimeout = useFastTimeout,
        onPartialTranscript = null
    )

    suspend fun transcribeAudioStream(
        apiKey: String,
        apiModelId: String,
        audioBase64: String,
        mimeType: String,
        thinkingLevel: String? = null,
        thinkingBudget: Int? = null,
        accountHints: List<String> = emptyList(),
        useFastTimeout: Boolean = false,
        onPartialTranscript: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val activeClient = if (useFastTimeout) sttFastClient else audioClient
        val usesMinimal = thinkingLevel.equals("MINIMAL", ignoreCase = true)
        var includeThinking = apiModelId !in unsupportedThinkingModels
        var downgradeMinimalToLow = apiModelId in unsupportedMinimalModels
        var useStream = onPartialTranscript != null

        while (true) {
            val effectiveLevel = when {
                !includeThinking -> null
                usesMinimal && downgradeMinimalToLow -> "LOW"
                else -> thinkingLevel
            }
            val effectiveBudget = if (includeThinking) thinkingBudget else null
            val payload = buildSttPayload(
                audioBase64 = audioBase64,
                mimeType = mimeType,
                accountHints = accountHints,
                thinkingLevel = effectiveLevel,
                thinkingBudget = effectiveBudget
            )

            if (useStream) {
                when (
                    val outcome = executeStreamTurn(
                        client = activeClient,
                        apiKey = apiKey,
                        apiModelId = apiModelId,
                        payload = payload,
                        onPartialText = onPartialTranscript?.let { cb ->
                            { rawPartial ->
                                val cleaned = AlgerianDialectGuide.normalizeAsrTranscript(rawPartial)
                                if (cleaned.isNotEmpty()) cb(cleaned)
                            }
                        }
                    )
                ) {
                    is StreamOutcome.Success -> return@withContext AlgerianDialectGuide.normalizeAsrTranscript(outcome.result.visibleText)
                    is StreamOutcome.HttpError -> {
                        if (includeThinking && usesMinimal && !downgradeMinimalToLow &&
                            AiHttpClient.isMinimalThinkingUnsupportedError(outcome.code, outcome.body)
                        ) {
                            unsupportedMinimalModels.add(apiModelId)
                            downgradeMinimalToLow = true
                            continue
                        }
                        if (includeThinking && AiHttpClient.isThinkingUnsupportedError(outcome.code, outcome.body)) {
                            unsupportedThinkingModels.add(apiModelId)
                            includeThinking = false
                            continue
                        }
                        if (outcome.code == 400 && outcome.body.lowercase().contains("stream")) {
                            useStream = false
                            continue
                        }
                        throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, outcome.code, outcome.body)
                    }
                }
            } else {
                val (code, body) = executeRaw(activeClient, apiKey, apiModelId, payload)
                if (code in 200..299) {
                    val parsed = parseContentParts(extractFirstCandidateContent(JSONObject(body)))
                    return@withContext AlgerianDialectGuide.normalizeAsrTranscript(parsed.text)
                }
                if (includeThinking && usesMinimal && !downgradeMinimalToLow &&
                    AiHttpClient.isMinimalThinkingUnsupportedError(code, body)
                ) {
                    unsupportedMinimalModels.add(apiModelId)
                    downgradeMinimalToLow = true
                    continue
                }
                if (includeThinking && AiHttpClient.isThinkingUnsupportedError(code, body)) {
                    unsupportedThinkingModels.add(apiModelId)
                    includeThinking = false
                    continue
                }
                throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, code, body)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        ""
    }

    suspend fun synthesizeSpeech(
        apiKey: String,
        apiModelId: String,
        text: String,
        voiceName: String = "Kore"
    ): AiSynthesizedAudio = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw AiFailureException.AiServiceFailure("لا يوجد نص قابل للقراءة الصوتية.")
        }
        val payload = buildTtsPayload(cleanText, voiceName)
        val raw = postGenerate(ttsClient, apiKey, apiModelId, payload)
        val content = extractFirstCandidateContent(JSONObject(raw))
        val parts = content.optJSONArray("parts")
            ?: throw AiFailureException.AiServiceFailure("لم يُرجع نموذج الصوت أي بيانات صوتية.")
        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val dataB64 = inline.optNonNullString("data") ?: continue
            val mime = inline.optNonNullString("mimeType") ?: "audio/wav"
            val decoded = Base64.decode(dataB64, Base64.DEFAULT)
            if (decoded.isEmpty()) continue
            val lowerMime = mime.lowercase()
            if (lowerMime.startsWith("audio/l16") || lowerMime.startsWith("audio/pcm")) {
                val sampleRate = extractSampleRate(mime)
                return@withContext AiSynthesizedAudio(pcm16ToWav(decoded, sampleRate, 1), "audio/wav")
            }
            return@withContext AiSynthesizedAudio(decoded, mime)
        }
        throw AiFailureException.AiServiceFailure("لم يحتوي رد Gemini على ملف صوتي قابل للتشغيل.")
    }

    /**
     * Streams TTS audio chunks from `:streamGenerateContent?alt=sse` (typically 24 kHz mono PCM16LE)
     * as soon as they arrive so playback starts in ~300–450 ms instead of waiting for full synthesis.
     * Sends [text] strictly verbatim via [buildTtsPayload].
     */
    suspend fun synthesizeSpeechStream(
        apiKey: String,
        apiModelId: String,
        text: String,
        voiceName: String = "Kore",
        onAudioChunk: suspend (ByteArray, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw AiFailureException.AiServiceFailure("لا يوجد نص قابل للقراءة الصوتية.")
        }
        val payload = buildTtsPayload(cleanText, voiceName)
        val url = "${AiProviderType.GEMINI.baseUrl}/models/$apiModelId:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .post(payload.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE))
            .build()

        try {
            ttsClient.newCall(request).awaitResponse().use { response ->
                val code = response.code
                val respBody = response.body
                if (code !in 200..299 || respBody == null) {
                    throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, code, respBody?.string().orEmpty())
                }
                var emittedChunks = 0
                BufferedReader(InputStreamReader(respBody.byteStream(), Charsets.UTF_8)).use { reader ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = reader.readLine() ?: break
                        val data = AiHttpClient.extractSseData(line) ?: continue
                        val eventJson = try {
                            JSONObject(data)
                        } catch (_: Exception) {
                            continue
                        }
                        val candidates = eventJson.optJSONArray("candidates") ?: continue
                        if (candidates.length() == 0) continue
                        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                        for (i in 0 until parts.length()) {
                            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                            val dataB64 = inline.optNonNullString("data") ?: continue
                            val mime = inline.optNonNullString("mimeType") ?: "audio/l16;rate=24000"
                            val decoded = Base64.decode(dataB64, Base64.DEFAULT)
                            if (decoded.isEmpty()) continue
                            emittedChunks++
                            onAudioChunk(decoded, mime)
                        }
                    }
                }
                if (emittedChunks == 0) {
                    throw AiFailureException.AiServiceFailure("لم يُرجع نموذج الصوت أي بيانات صوتية.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiFailureException) {
            throw e
        } catch (e: IOException) {
            throw AiFailureException.NetworkFailure("فشل الاتصال بخادم Google Gemini: ${e.localizedMessage}", e)
        }
    }

    private suspend fun postGenerate(
        client: OkHttpClient,
        apiKey: String,
        apiModelId: String,
        payload: JSONObject
    ): String {
        val (code, body) = executeRaw(client, apiKey, apiModelId, payload)
        if (code !in 200..299) {
            throw AiHttpClient.classifyHttpError(AiProviderType.GEMINI, code, body)
        }
        return body
    }

    private suspend fun executeRaw(
        client: OkHttpClient,
        apiKey: String,
        apiModelId: String,
        payload: JSONObject
    ): Pair<Int, String> {
        val url = "${AiProviderType.GEMINI.baseUrl}/models/$apiModelId:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .post(payload.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE))
            .build()
        return try {
            client.newCall(request).awaitResponse().use { response ->
                response.code to (response.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw AiFailureException.NetworkFailure("فشل الاتصال بخادم Google Gemini: ${e.localizedMessage}", e)
        }
    }

    private fun buildPayload(
        contents: JSONArray,
        systemPrompt: String?,
        model: AiModelInfo,
        includeThinking: Boolean,
        downgradeMinimalToLow: Boolean,
        includeTools: Boolean,
        jsonMode: Boolean,
        maxOutputTokens: Int,
        temperature: Double?
    ): JSONObject {
        return JSONObject().apply {
            put("contents", contents)
            if (!systemPrompt.isNullOrBlank()) {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            }
            if (includeTools && toolExecutor != null) {
                put("tools", JSONArray().put(JSONObject().put("functionDeclarations", toolExecutor.buildGeminiFunctionDeclarations())))
            }
            val genConfig = JSONObject().apply {
                put("maxOutputTokens", maxOutputTokens)
                if (temperature != null) put("temperature", temperature)
                if (jsonMode) put("responseMimeType", "application/json")
                if (includeThinking) {
                    val effectiveLevel = when {
                        model.thinkingLevel == AiThinkingLevel.MINIMAL && downgradeMinimalToLow -> AiThinkingLevel.LOW
                        else -> model.thinkingLevel
                    }
                    val thinkingObj = when {
                        effectiveLevel != null -> JSONObject().put("thinkingLevel", effectiveLevel.apiValue)
                        model.thinkingBudget != null -> JSONObject().put("thinkingBudget", model.thinkingBudget)
                        else -> null
                    }
                    if (thinkingObj != null) put("thinkingConfig", thinkingObj)
                }
            }
            put("generationConfig", genConfig)
        }
    }

    private fun prependSystemToFirstUser(contents: JSONArray, systemPrompt: String): JSONArray {
        val copy = JSONArray()
        for (i in 0 until contents.length()) {
            val item = JSONObject(contents.getJSONObject(i).toString())
            if (i == 0 && item.optString("role") == "user") {
                val parts = item.optJSONArray("parts") ?: JSONArray()
                val newParts = JSONArray().put(JSONObject().put("text", "$systemPrompt\n\n---\n"))
                for (p in 0 until parts.length()) newParts.put(parts.get(p))
                item.put("parts", newParts)
            }
            copy.put(item)
        }
        return copy
    }

    private fun textContent(role: String, text: String): JSONObject =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun requireKey(apiKey: String) {
        if (apiKey.isBlank()) {
            throw AiFailureException.ConfigurationFailure(
                "مفتاح Google Gemini غير مضبوط.",
                AiProviderType.GEMINI.displayName
            )
        }
    }

    internal data class ParsedGeminiParts(
        val text: String,
        val functionCalls: List<JSONObject>
    )

    internal class StreamTurnAccumulator {
        private val visibleBuilder = StringBuilder()
        val rawParts = JSONArray()
        val functionCalls = mutableListOf<JSONObject>()
        var sawAnyCandidate: Boolean = false
            private set
        var blockReason: String? = null
            private set

        fun appendEvent(eventJson: JSONObject): Boolean {
            val candidates = eventJson.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                blockReason = blockReason ?: eventJson.optJSONObject("promptFeedback")?.optNonNullString("blockReason")
                return false
            }
            sawAnyCandidate = true
            val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return false
            var grew = false
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                rawParts.put(part)
                if (part.optBoolean("thought", false)) continue
                val fc = part.optJSONObject("functionCall")
                if (fc != null) {
                    functionCalls.add(fc)
                }
                // Preserve exact whitespace on token fragments (do NOT use optNonNullString which trims!)
                val rawText = part.opt("text")
                if (rawText is String && rawText.isNotEmpty()) {
                    visibleBuilder.append(rawText)
                    grew = true
                }
            }
            return grew
        }

        fun visibleText(): String = visibleBuilder.toString()
    }

    companion object {
        internal fun extractFirstCandidateContent(responseJson: JSONObject): JSONObject {
            val candidates = responseJson.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                val blockReason = responseJson.optJSONObject("promptFeedback")?.optNonNullString("blockReason")
                val msg = if (blockReason != null) {
                    "تم حجب الرد بسبب سياسة المحتوى ($blockReason)."
                } else {
                    "لم يتم إنشاء استجابة بواسطة Google Gemini."
                }
                throw AiFailureException.AiServiceFailure(msg)
            }
            return candidates.getJSONObject(0).optJSONObject("content")
                ?: throw AiFailureException.AiServiceFailure("تلقيت رداً فارغاً من Google Gemini.")
        }

        /**
         * Extracts all non-thought visible text parts and all function calls,
         * ignoring internal `thought: true` reasoning blocks emitted by Gemini 2.5/3/4.
         */
        internal fun parseContentParts(contentObj: JSONObject): ParsedGeminiParts {
            val parts = contentObj.optJSONArray("parts") ?: return ParsedGeminiParts("", emptyList())
            val textBuilder = StringBuilder()
            val functionCalls = mutableListOf<JSONObject>()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val fc = part.optJSONObject("functionCall")
                if (fc != null) {
                    functionCalls.add(fc)
                }
                val chunk = part.optNonNullString("text")
                if (chunk != null) {
                    if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                    textBuilder.append(chunk)
                }
            }
            return ParsedGeminiParts(textBuilder.toString(), functionCalls)
        }

        private val RATE_REGEX = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

        internal fun buildSttPayload(
            audioBase64: String,
            mimeType: String,
            accountHints: List<String> = emptyList(),
            thinkingLevel: String? = null,
            thinkingBudget: Int? = null
        ): JSONObject {
            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().put("mimeType", mimeType).put("data", audioBase64)
                    )
                )
                .put(
                    JSONObject().put(
                        "text",
                        AlgerianDialectGuide.buildSttPrompt(accountHints)
                    )
                )
            val genConfig = JSONObject()
                .put("temperature", 0.0)
                .put("maxOutputTokens", 256)
            when {
                thinkingLevel != null -> genConfig.put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
                thinkingBudget != null -> genConfig.put("thinkingConfig", JSONObject().put("thinkingBudget", thinkingBudget))
            }
            return JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", genConfig)
        }

        /**
         * Builds the Gemini TTS request payload with the verbatim spoken text only.
         * Never prepend instruction sentences (e.g. "اقرأ النص التالي...") because Gemini TTS
         * models read prompt text verbatim aloud.
         */
        internal fun buildTtsPayload(text: String, voiceName: String = "Kore"): JSONObject {
            val clean = text.trim()
            val resolvedVoice = voiceName.ifBlank { "Kore" }
            val content = JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", clean)))
            return JSONObject()
                .put("contents", JSONArray().put(content))
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", resolvedVoice)
                                )
                            )
                        )
                )
        }

        internal fun extractSampleRate(mimeType: String, defaultRate: Int = 24_000): Int =
            RATE_REGEX.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 8_000..96_000 }
                ?: defaultRate

        internal fun isRawPcmMime(mimeType: String): Boolean {
            val lower = mimeType.lowercase()
            return lower.startsWith("audio/l16") || lower.startsWith("audio/pcm")
        }

        /**
         * Wraps raw little-endian 16-bit PCM bytes into a standard 44-byte RIFF/WAV container
         * so Android MediaPlayer can play `audio/l16` responses uniformly with `audio/wav`.
         */
        internal fun pcm16ToWav(pcmData: ByteArray, sampleRate: Int = 24_000, channels: Int = 1): ByteArray {
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val dataSize = pcmData.size
            val totalDataLen = 36 + dataSize
            val out = ByteArray(44 + dataSize)

            fun putStr(offset: Int, s: String) {
                for (i in s.indices) out[offset + i] = s[i].code.toByte()
            }
            fun putIntLE(offset: Int, v: Int) {
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v shr 8) and 0xFF).toByte()
                out[offset + 2] = ((v shr 16) and 0xFF).toByte()
                out[offset + 3] = ((v shr 24) and 0xFF).toByte()
            }
            fun putShortLE(offset: Int, v: Int) {
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v shr 8) and 0xFF).toByte()
            }

            putStr(0, "RIFF")
            putIntLE(4, totalDataLen)
            putStr(8, "WAVE")
            putStr(12, "fmt ")
            putIntLE(16, 16) // PCM subchunk size
            putShortLE(20, 1) // PCM audio format
            putShortLE(22, channels)
            putIntLE(24, sampleRate)
            putIntLE(28, byteRate)
            putShortLE(32, blockAlign)
            putShortLE(34, bitsPerSample)
            putStr(36, "data")
            putIntLE(40, dataSize)
            System.arraycopy(pcmData, 0, out, 44, dataSize)
            return out
        }
    }
}
