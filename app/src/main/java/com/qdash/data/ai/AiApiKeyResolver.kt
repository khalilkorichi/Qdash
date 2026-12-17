package com.qdash.data.ai

import com.qdash.core.preferences.PreferencesManager
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiProviderType

/**
 * Resolves API keys for every AI provider in strict priority order:
 * 1. User-supplied custom key in PreferencesManager (BYOK)
 * 2. BuildConfig / JVM system property / environment variable (injected at build or runtime)
 *
 * No hardcoded API keys are bundled in source control. Never logs or exposes plaintext keys.
 */
class AiApiKeyResolver(
    private val buildConfigGeminiKey: String,
    private val buildConfigOpenRouterKey: String,
    private val buildConfigNvidiaKey: String,
    private val buildConfigOpenCodeKey: String = "",
    private val buildConfigAgentRouterKey: String = "",
    private val preferencesManager: PreferencesManager? = null
) {
    fun resolveKey(provider: AiProviderType): String {
        val custom = preferencesManager?.getCustomAiApiKey(provider)?.trim().orEmpty()
        if (isUsableKey(custom)) return custom

        val configured = resolveConfiguredKey(provider)
        if (isUsableKey(configured)) return configured

        return ""
    }

    fun keySource(provider: AiProviderType): AiKeySource {
        val custom = preferencesManager?.getCustomAiApiKey(provider)?.trim().orEmpty()
        if (isUsableKey(custom)) return AiKeySource.CUSTOM

        val configured = resolveConfiguredKey(provider)
        if (isUsableKey(configured)) return AiKeySource.BUILT_IN

        return AiKeySource.MISSING
    }

    fun allKeySources(): Map<AiProviderType, AiKeySource> =
        AiProviderType.entries.associateWith { keySource(it) }

    private fun resolveConfiguredKey(provider: AiProviderType): String {
        val (envName, injected) = when (provider) {
            AiProviderType.GEMINI -> "GEMINI_API_KEY" to buildConfigGeminiKey
            AiProviderType.OPENROUTER -> "OPENROUTER_API_KEY" to buildConfigOpenRouterKey
            AiProviderType.OPENCODE -> "OPENCODE_API_KEY" to buildConfigOpenCodeKey
            AiProviderType.NVIDIA -> "NVIDIA_API_KEY" to buildConfigNvidiaKey
            AiProviderType.AGENTROUTER -> "AGENT_ROUTER_API_KEY" to buildConfigAgentRouterKey
        }
        val candidates = listOf(
            injected,
            System.getProperty(envName),
            System.getenv(envName)
        )
        return candidates.firstOrNull { isUsableKey(it) }?.trim().orEmpty()
    }

    private fun isUsableKey(value: String?): Boolean {
        val v = value?.trim().orEmpty()
        return v.isNotEmpty() && v !in PLACEHOLDER_KEYS
    }

    companion object {
        private val PLACEHOLDER_KEYS = setOf(
            "MY_GEMINI_API_KEY",
            "MY_OPENROUTER_API_KEY",
            "MY_NVIDIA_API_KEY",
            "MY_OPENCODE_API_KEY",
            "MY_AGENT_ROUTER_API_KEY",
            "DUMMY_API_KEY"
        )
    }
}
