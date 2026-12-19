package com.qdash.presentation.ai

import androidx.compose.runtime.Immutable
import com.qdash.domain.ai.AiChatSessionSummary
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.ai.AiVoiceDialectStyle
import com.qdash.domain.ai.AiVoiceRecognitionMode
import com.qdash.domain.ai.AiModelAvailability as DomainAiModelAvailability
import com.qdash.domain.ai.AiModelInfo as DomainAiModelInfo
import com.qdash.domain.model.Account
import com.qdash.domain.model.AiFailureException
import com.qdash.domain.model.AiVoiceMode
import com.qdash.domain.model.Category

typealias AiModelInfo = DomainAiModelInfo
typealias AiModelAvailability = DomainAiModelAvailability

enum class AiErrorType {
    NETWORK_ERROR,
    AUTH_ERROR,
    RATE_LIMIT,
    CONFIG_ERROR,
    AI_ERROR
}

@Immutable
data class AiErrorState(
    val type: AiErrorType,
    val message: String,
    val canRetry: Boolean = true
)

fun Throwable.toAiErrorState(): AiErrorState = when (this) {
    is AiFailureException.NetworkFailure -> AiErrorState(
        type = AiErrorType.NETWORK_ERROR,
        message = "تعذّر الاتصال بالإنترنت. تحقق من الشبكة ثم أعد المحاولة."
    )
    is AiFailureException.AuthFailure -> AiErrorState(
        type = AiErrorType.AUTH_ERROR,
        message = message?.takeIf { it.isNotBlank() }
            ?: "مفتاح مزود الذكاء الاصطناعي منتهي الصلاحية أو غير صالح. حدّثه من الإعدادات ← متقدم."
    )
    is AiFailureException.RateLimitFailure -> AiErrorState(
        type = AiErrorType.RATE_LIMIT,
        message = message?.takeIf { it.isNotBlank() }
            ?: "تم بلوغ حد الطلبات المؤقت أو الخادم مشغول. جرّب نموذجاً آخر أو أعد المحاولة."
    )
    is AiFailureException.ConfigurationFailure -> AiErrorState(
        type = AiErrorType.CONFIG_ERROR,
        message = message?.takeIf { it.isNotBlank() }
            ?: "يرجى إعداد مفتاح API صالح من الإعدادات ← متقدم.",
        canRetry = false
    )
    else -> AiErrorState(
        type = AiErrorType.AI_ERROR,
        message = message?.takeIf { it.isNotBlank() }
            ?: "حدث خطأ غير متوقع في المساعد الذكي. يرجى المحاولة مجدداً."
    )
}

@Immutable
data class AiChatUiState(
    val messages: List<AiChatMessage> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val isMiniChatOpen: Boolean = false,
    val isLoading: Boolean = false,
    val isAiTyping: Boolean = false,
    val isRefreshingModels: Boolean = false,
    val inputText: String = "",
    val currentSessionTitle: String = AiChatViewModel.NEW_SESSION_TITLE,
    val sessions: List<String> = emptyList(),
    val sessionSummaries: List<AiChatSessionSummary> = emptyList(),
    val selectedModelId: String = AiModelCatalog.DEFAULT_MODEL_ID,
    val proactiveInsights: List<String> = emptyList(),
    val models: List<AiModelInfo> = AiModelCatalog.ALL_MODELS,
    val modelAvailability: Map<String, AiModelAvailability> = emptyMap(),
    val modelLatencyMs: Map<String, Long> = emptyMap(),
    val providerStatuses: Map<AiProviderType, AiProviderStatus> = emptyMap(),
    val providerKeySources: Map<AiProviderType, AiKeySource> = emptyMap(),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val error: AiErrorState? = null,
    val lastFailedText: String? = null,
    // Voice assistant preferences & playback state
    val voiceMode: AiVoiceMode = AiVoiceMode.CONVERSATION,
    val voiceAutoContinue: Boolean = true,
    val voiceName: String = "Kore",
    val voiceSpeed: Float = 1.0f,
    val voicePreferCloudHd: Boolean = true,
    val voicePreferCloudStt: Boolean = false,
    val voiceRecognitionMode: AiVoiceRecognitionMode = AiVoiceRecognitionMode.SMART_AUTO,
    val voiceSmartReader: Boolean = true,
    val voiceCurrencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
    val voiceDialectStyle: AiVoiceDialectStyle = AiVoiceDialectStyle.ALGERIAN_AUTO,
    val isVoiceMuted: Boolean = false,
    val speakingMessageId: String? = null,
    val lastVoiceReply: String = "",
    val voiceInfoBanner: String? = null
)

internal object AiSessionTitleFormatter {
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val QUESTION_PARTICLES = listOf(
        "من فضلك ", "لو سمحت ", "يرحم والديك ",
        "هل يمكنني ", "هل يمكن ", "هل ", "كيف يمكنني ", "كيف يمكن ", "كيف ",
        "أريد أن ", "اريد ان ", "أريد ", "اريد ", "ممكن ", "أخبرني ", "اخبرني ",
        "احسبلي ", "احسب لي ", "قولي ", "وريني ", "حاب ", "حبيت ",
        "أين ", "ما هي ", "ما هو ", "ما ", "كم ", "لماذا ",
        "شحال راهو ", "شحال راهي ", "شحال راهم ", "شحال راه ", "شحال ",
        "قداش راهو ", "قداش راهي ", "قداش ", "واش راهو ", "واش راهي ", "واش "
    )

    fun buildUnique(prompt: String, existingSessions: List<String>, defaultTitle: String): String {
        var clean = prompt.trim().trimEnd('؟', '?', '.', '!', '،').trim()
        repeat(2) {
            val matched = QUESTION_PARTICLES.firstOrNull { clean.startsWith(it) }
            if (matched != null) {
                clean = clean.removePrefix(matched).trim()
            }
        }
        if (clean.isBlank() || clean == defaultTitle) {
            clean = prompt.trim().trimEnd('؟', '?', '.', '!').trim().ifBlank { "جلسة" }
        }
        val words = clean.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        val base = (if (words.size > 4) words.take(4).joinToString(" ") else clean)
            .let { if (it.length > 28) it.take(25) + "..." else it }
            .ifBlank { "جلسة" }

        if (base != defaultTitle && base !in existingSessions) return base
        var suffix = 2
        while ("$base ($suffix)" in existingSessions) suffix++
        return "$base ($suffix)"
    }

    fun normalizeRename(rawTitle: String, currentTitle: String, existingSessions: List<String>, defaultTitle: String): String? {
        val trimmed = rawTitle.trim().replace(WHITESPACE_REGEX, " ")
        if (trimmed.isBlank() || trimmed == defaultTitle || trimmed == currentTitle) return null
        val clipped = if (trimmed.length > 40) trimmed.take(40).trimEnd() else trimmed
        val others = existingSessions.filter { it != currentTitle }
        if (clipped !in others) return clipped
        var suffix = 2
        while ("$clipped ($suffix)" in others) suffix++
        return "$clipped ($suffix)"
    }
}
