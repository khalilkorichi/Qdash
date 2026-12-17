package com.qdash.data.ai

import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.ChatSender
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object AiHttpClient {
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    const val USER_AGENT = "Qdash-Android/1.0"
    const val OPENROUTER_REFERER = "https://github.com/khalilkorichi/Qdash"
    const val OPENROUTER_TITLE = "Qdash"
    const val MAX_TOOL_ROUNDS = 5

    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>\\s*", RegexOption.IGNORE_CASE)
    private val UNCLOSED_THINK_REGEX = Regex("<think>[\\s\\S]*$", RegexOption.IGNORE_CASE)
    private val CODE_FENCE_REGEX = Regex("^```(?:json)?\\s*|\\s*```$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val lastWarmUpByOrigin = ConcurrentHashMap<String, Long>()
    private const val WARMUP_TTL_MS = 180_000L

    fun createDefaultClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addresses = Dns.SYSTEM.lookup(hostname)
                    val ipv4 = addresses.filter { it is Inet4Address }
                    return ipv4.ifEmpty { addresses }
                }
            })
            .build()
    }

    /**
     * Pre-warms DNS, TCP, and TLS/HTTP2 sockets for [originUrl] with a zero-quota HEAD request
     * (no API key sent), throttled to at most once every 3 minutes per origin.
     */
    fun warmUpOrigin(client: OkHttpClient, originUrl: String) {
        val now = System.currentTimeMillis()
        val prev = lastWarmUpByOrigin[originUrl]
        if (prev != null && now - prev < WARMUP_TTL_MS) return
        if (prev == null) {
            if (lastWarmUpByOrigin.putIfAbsent(originUrl, now) != null) return
        } else {
            if (!lastWarmUpByOrigin.replace(originUrl, prev, now)) return
        }
        try {
            val req = Request.Builder()
                .url(originUrl)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    lastWarmUpByOrigin.remove(originUrl, now)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.close()
                }
            })
        } catch (_: Throwable) {
            lastWarmUpByOrigin.remove(originUrl, now)
        }
    }

    fun extractSseData(line: String): String? {
        if (!line.startsWith("data:")) return null
        val data = line.substring(5).trim()
        if (data.isEmpty() || data == "[DONE]") return null
        return data
    }

    fun classifyHttpError(provider: AiProviderType, code: Int, body: String): AiFailureException {
        val providerLabel = provider.displayName
        val detail = extractErrorMessage(body)
        val detailLower = detail.lowercase()
        return when (code) {
            401, 403 -> {
                val expiredHint = if (detailLower.contains("expired") || detailLower.contains("user not found") || detailLower.contains("invalid")) {
                    "مفتاح $providerLabel منتهي الصلاحية أو غير صالح."
                } else {
                    "تعذّر التحقق من مفتاح $providerLabel (رمز $code)."
                }
                AiFailureException.AuthFailure(
                    message = "$expiredHint يمكنك إضافة مفتاحك الخاص من الإعدادات ← متقدم.",
                    providerName = providerLabel,
                    httpCode = code
                )
            }
            402 -> AiFailureException.RateLimitFailure(
                message = "هذا النموذج على $providerLabel يتطلب رصيداً مدفوعاً. اختر نموذجاً مجانياً أو أضف مفتاحك الخاص.",
                httpCode = 402,
                isBillingIssue = true
            )
            429 -> {
                val isZeroQuota = detailLower.contains("check your plan") || detailLower.contains("billing") || detailLower.contains("quota")
                val msg = if (isZeroQuota) {
                    "تم بلوغ الحد اليومي أو يتطلب النموذج خطة مدفوعة على $providerLabel."
                } else {
                    "تجاوز معدل الطلبات المؤقت على $providerLabel. حاول بعد لحظات."
                }
                AiFailureException.RateLimitFailure(message = msg, httpCode = 429, isBillingIssue = isZeroQuota)
            }
            503, 529 -> AiFailureException.RateLimitFailure(
                message = "الخادم يشهد ضغطاً مؤقتاً على $providerLabel. جارٍ تجربة بديل أو حاول مجدداً.",
                httpCode = code
            )
            404 -> AiFailureException.AiServiceFailure(
                message = "النموذج غير متوفر حالياً على $providerLabel (404).",
                httpCode = 404
            )
            else -> AiFailureException.AiServiceFailure(
                message = "فشل استجابة $providerLabel (رمز $code)${if (detail.isNotBlank()) ": ${detail.take(180)}" else ""}",
                httpCode = code
            )
        }
    }

    fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        return try {
            val json = JSONObject(body)
            val errObj = json.optJSONObject("error")
            errObj?.optNonNullString("message")
                ?: json.optNonNullString("message")
                ?: json.optNonNullString("detail")
                ?: body.take(200)
        } catch (_: Exception) {
            body.take(200)
        }
    }

    fun isMinimalThinkingUnsupportedError(code: Int, body: String): Boolean {
        if (code != 400 && code != 422) return false
        val lower = body.lowercase()
        return lower.contains("minimal") && lower.contains("thinking") &&
            (lower.contains("not support") || lower.contains("unsupported") || lower.contains("invalid"))
    }

    fun isThinkingUnsupportedError(code: Int, body: String): Boolean {
        if (code != 400 && code != 422) return false
        val lower = body.lowercase()
        return lower.contains("thinking") && (lower.contains("not support") || lower.contains("unsupported") || lower.contains("unknown") || lower.contains("invalid"))
    }

    fun isToolsUnsupportedError(code: Int, body: String): Boolean {
        if (code != 400 && code != 422) return false
        val lower = body.lowercase()
        return (lower.contains("tool") || lower.contains("function")) &&
            (lower.contains("not support") || lower.contains("unsupported") || lower.contains("not enabled") || lower.contains("cannot use"))
    }

    fun isSystemInstructionUnsupportedError(code: Int, body: String): Boolean {
        if (code != 400 && code != 422) return false
        val lower = body.lowercase()
        return lower.contains("developer instruction") || (lower.contains("system") && lower.contains("not enabled"))
    }

    fun stripReasoningTags(text: String): String {
        val withoutClosed = THINK_BLOCK_REGEX.replace(text, "")
        return UNCLOSED_THINK_REGEX.replace(withoutClosed, "").trim()
    }

    fun extractJsonBlock(raw: String, isArray: Boolean = false): String? {
        val cleaned = CODE_FENCE_REGEX.replace(stripReasoningTags(raw), "").trim()
        val open = if (isArray) '[' else '{'
        val close = if (isArray) ']' else '}'
        val start = cleaned.indexOf(open)
        val end = cleaned.lastIndexOf(close)
        if (start < 0 || end <= start) return null
        return cleaned.substring(start, end + 1)
    }

    /**
     * Normalizes conversation history for strict alternating-role APIs:
     * - Drops trailing duplicate of the current prompt
     * - Removes blank messages
     * - Strips leading assistant messages (Gemini requires starting with 'user')
     * - Merges consecutive messages of the same sender
     * - Trims to the most recent [maxMessages] turns
     */
    fun sanitizeHistory(
        history: List<AiChatMessage>,
        userPrompt: String,
        maxMessages: Int = 14,
        maxAssistantChars: Int = 0
    ): List<AiChatMessage> {
        val trimmedPrompt = userPrompt.trim()
        val recent = history
            .filter { it.message.isNotBlank() }
            .takeLast(maxMessages + 1)
            .let { list ->
                if (list.isNotEmpty() && list.last().sender == ChatSender.USER && list.last().message.trim() == trimmedPrompt) {
                    list.dropLast(1)
                } else {
                    list.takeLast(maxMessages)
                }
            }

        val merged = mutableListOf<AiChatMessage>()
        for (rawMsg in recent) {
            if (merged.isEmpty() && rawMsg.sender == ChatSender.AI) continue
            val msg = if (maxAssistantChars > 0 && rawMsg.sender == ChatSender.AI && rawMsg.message.length > maxAssistantChars) {
                rawMsg.copy(message = rawMsg.message.take(maxAssistantChars).trimEnd() + "…")
            } else {
                rawMsg
            }
            val last = merged.lastOrNull()
            if (last != null && last.sender == msg.sender) {
                merged[merged.lastIndex] = last.copy(message = "${last.message.trim()}\n\n${msg.message.trim()}")
            } else {
                merged.add(msg)
            }
        }
        // Avoid ending history with USER right before appending the new USER prompt
        if (merged.lastOrNull()?.sender == ChatSender.USER) {
            merged.removeAt(merged.lastIndex)
        }
        return merged
    }

    fun logWarning(tag: String, message: String) {
        try {
            android.util.Log.w(tag, message)
        } catch (_: Throwable) {
            println("$tag: $message")
        }
    }
}

internal suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        try {
            cancel()
        } catch (_: Throwable) {
            // Ignore cancellation cleanup errors
        }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) {
                cont.resumeWithException(e)
            }
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isCancelled) {
                response.close()
                return
            }
            cont.resume(response)
        }
    })
}

/**
 * Android's org.json.JSONObject.optString returns the literal string "null" when a key is JSON null.
 * This helper safely returns null for missing, null, or blank string values.
 */
fun JSONObject.optNonNullString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key) ?: return null
    if (value === JSONObject.NULL) return null
    val str = value.toString().trim()
    return str.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
}
