package com.qdash.domain.model

enum class AiVoiceMode {
    CONVERSATION,
    DICTATION
}

sealed class AiVoiceState {
    data object Idle : AiVoiceState()
    data class Listening(
        val rmsLevel: Float = 0f,
        val usingCloudFallback: Boolean = false,
        val speechDetected: Boolean = false
    ) : AiVoiceState()
    data object Processing : AiVoiceState()
    data class Thinking(val userText: String) : AiVoiceState()
    data class Speaking(
        val replyText: String,
        val isSynthesizing: Boolean = false
    ) : AiVoiceState()
    data class Transcribed(val text: String) : AiVoiceState()
    data class Error(
        val reason: String,
        val canRetry: Boolean = true
    ) : AiVoiceState()
}
