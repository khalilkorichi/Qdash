package com.qdash.domain.repository

import com.qdash.domain.ai.AiCatalogRefreshResult
import com.qdash.domain.ai.AiChatSessionSummary
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AiResponse(
    val replyText: String,
    val draftTransaction: Transaction? = null,
    val categoryName: String? = null,
    val accountName: String? = null
)

data class ReceiptScanResult(
    val amount: Double? = null,
    val merchantOrNote: String? = null,
    val suggestedCategoryName: String? = null,
    val rawSummary: String? = null
)

data class AiSynthesizedAudio(
    val bytes: ByteArray,
    val mimeType: String
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is AiSynthesizedAudio && mimeType == other.mimeType && bytes.contentEquals(other.bytes))
    override fun hashCode(): Int = 31 * mimeType.hashCode() + bytes.contentHashCode()
}

interface AiRepository {
    suspend fun generateResponse(prompt: String, modelId: String): AiResponse
    suspend fun getInitialSuggestions(): List<String>

    fun getMessagesBySession(sessionTitle: String): Flow<List<AiChatMessage>>
    suspend fun insertMessage(message: AiChatMessage): Long
    suspend fun updateDraftStatus(id: Long, status: String) {}
    suspend fun clearHistory(sessionTitle: String)
    suspend fun generateAiResponse(sessionTitle: String, userPrompt: String, modelId: String): String

    suspend fun generateAiResponse(
        sessionTitle: String,
        userPrompt: String,
        modelId: String,
        voiceMode: Boolean
    ): String = generateAiResponse(sessionTitle, userPrompt, modelId)

    suspend fun generateAiResponseStream(
        sessionTitle: String,
        userPrompt: String,
        modelId: String,
        voiceMode: Boolean = false,
        isNewSession: Boolean = false,
        onPartialText: (String) -> Unit
    ): String = generateAiResponse(sessionTitle, userPrompt, modelId, voiceMode).also {
        if (it.isNotEmpty()) onPartialText(it)
    }

    fun getAllSessionTitles(): Flow<List<String>>

    fun getAllSessionSummaries(): Flow<List<AiChatSessionSummary>> =
        getAllSessionTitles().map { titles ->
            titles.map { AiChatSessionSummary(title = it, lastMessage = "", lastTimestamp = 0L, messageCount = 0) }
        }

    suspend fun renameSession(oldTitle: String, newTitle: String) {}
    suspend fun deleteSession(sessionTitle: String)
    suspend fun deleteAllSessions() {}
    suspend fun sendCardMessage(systemPrompt: String, history: List<AiChatMessage>, userMessage: String): String

    suspend fun sendCardMessageStream(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
        onPartialText: (String) -> Unit
    ): String = sendCardMessage(systemPrompt, history, userMessage).also {
        if (it.isNotEmpty()) onPartialText(it)
    }

    /**
     * Isolated, stateless JSON completion for background tasks (Home insights, categorization).
     * Never injects chat history, database context, tools, or draft-transaction interception.
     */
    suspend fun generateStructuredJson(
        prompt: String,
        systemPrompt: String? = null,
        preferredModelId: String? = null
    ): String = generateResponse(prompt, preferredModelId ?: "gemini-3.5-flash-lite").replyText

    suspend fun scanReceipt(
        imageBase64: String,
        mimeType: String = "image/jpeg",
        availableCategoryNames: List<String> = emptyList()
    ): ReceiptScanResult? = null

    suspend fun scanReceiptDetailed(
        imageBase64: String,
        mimeType: String = "image/jpeg",
        availableCategoryNames: List<String> = emptyList()
    ): Result<ReceiptScanResult> {
        val result = scanReceipt(imageBase64, mimeType, availableCategoryNames)
        return if (result != null) Result.success(result)
        else Result.failure(IllegalStateException("تعذّر استخراج بيانات الفاتورة"))
    }

    /**
     * Zero-quota provider & catalog status discovery via GET /models endpoints.
     */
    suspend fun fetchCatalogStatus(): AiCatalogRefreshResult = AiCatalogRefreshResult(
        providerStatuses = emptyMap(),
        modelAvailability = emptyMap(),
        keySources = getProviderKeySources()
    )

    /**
     * Probes a single exact model with a minimal prompt (no fallback, no tools, no DB context).
     * Returns round-trip latency in milliseconds on success.
     */
    suspend fun testModel(modelId: String): Result<Long> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun transcribeAudio(
        audioBase64: String,
        mimeType: String = "audio/mp4"
    ): Result<String> = Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun transcribeAudioStream(
        audioBase64: String,
        mimeType: String = "audio/mp4",
        accountHints: List<String> = emptyList(),
        onPartialTranscript: ((String) -> Unit)? = null
    ): Result<String> = transcribeAudio(audioBase64, mimeType).onSuccess { text ->
        if (text.isNotBlank()) onPartialTranscript?.invoke(text)
    }

    suspend fun warmUpVoiceContext() {}

    suspend fun synthesizeSpeech(
        text: String,
        voiceName: String = "Kore"
    ): Result<AiSynthesizedAudio> = Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun synthesizeSpeechStream(
        text: String,
        voiceName: String = "Kore",
        onAudioChunk: suspend (bytes: ByteArray, mimeType: String) -> Unit
    ): Result<Unit> = synthesizeSpeech(text, voiceName).mapCatching { audio ->
        onAudioChunk(audio.bytes, audio.mimeType)
    }

    fun warmUp(modelId: String? = null) {}

    fun invalidateContextCache() {}

    fun getProviderKeySources(): Map<AiProviderType, AiKeySource> = emptyMap()

    fun clearProviderAuthCache() {}
}
