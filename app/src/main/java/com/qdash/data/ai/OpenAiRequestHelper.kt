package com.qdash.data.ai

import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.ChatSender
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

fun buildOpenAiRequestBody(
    systemPrompt: String,
    history: List<AiChatMessage>,
    userMessage: String,
    model: String,
    maxTokens: Int = 2048
): RequestBody {
    val messagesArray = JSONArray()
    if (systemPrompt.isNotBlank()) {
        messagesArray.put(JSONObject().put("role", "system").put("content", systemPrompt))
    }
    for (msg in AiHttpClient.sanitizeHistory(history, userMessage)) {
        val role = if (msg.sender == ChatSender.USER) "user" else "assistant"
        messagesArray.put(JSONObject().put("role", role).put("content", msg.message))
    }
    messagesArray.put(JSONObject().put("role", "user").put("content", userMessage))
    val json = JSONObject().apply {
        put("model", model)
        put("messages", messagesArray)
        put("max_tokens", maxTokens)
    }
    return json.toString().toRequestBody(AiHttpClient.JSON_MEDIA_TYPE)
}

fun parseOpenAiResponse(response: Response): String {
    return response.use { res ->
        val body = res.body?.string() ?: throw IOException("Empty response body")
        if (!res.isSuccessful) throw IOException("HTTP ${res.code}: $body")
        val json = JSONObject(body)
        val choices = json.optJSONArray("choices") ?: throw IOException("No choices generated in response")
        if (choices.length() == 0) throw IOException("Empty choices array")
        val messageObj = choices.getJSONObject(0).optJSONObject("message")
            ?: throw IOException("Missing message in response")
        val content = OpenAiCompatibleClient.extractVisibleContent(messageObj)
        if (content.isBlank()) throw IOException("Empty content in response")
        content
    }
}
