package com.qdash.data.ai

import com.qdash.core.preferences.PreferencesManager
import com.qdash.core.utils.CryptoUtils
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiProviderType

/**
 * Resolves API keys for every AI provider in strict priority order:
 * 1. User-supplied custom key in PreferencesManager (BYOK)
 * 2. JVM system property / environment variable / BuildConfig (injected at construction)
 * 3. Built-in encrypted fallback key (when present for that provider)
 *
 * Never logs or exposes plaintext keys.
 */
class AiApiKeyResolver(
    private val buildConfigGeminiKey: String,
    private val buildConfigOpenRouterKey: String,
    private val buildConfigNvidiaKey: String,
    private val buildConfigOpenCodeKey: String = "",
    private val buildConfigAgentRouterKey: String = "",
    private val preferencesManager: PreferencesManager? = null,
    private val allowBuiltInFallback: Boolean = true
) {
    private val builtInGeminiKey: String by lazy { decryptSafely(ENCRYPTED_GEMINI_KEY) }
    private val builtInOpenRouterKey: String by lazy { decryptSafely(ENCRYPTED_OPENROUTER_KEY) }
    private val builtInOpenCodeKey: String by lazy { decryptSafely(ENCRYPTED_OPENCODE_KEY) }

    fun resolveKey(provider: AiProviderType): String {
        val custom = preferencesManager?.getCustomAiApiKey(provider)?.trim().orEmpty()
        if (isUsableKey(custom)) return custom

        val configured = resolveConfiguredKey(provider)
        if (isUsableKey(configured)) return configured

        if (!allowBuiltInFallback) return ""
        return when (provider) {
            AiProviderType.GEMINI -> builtInGeminiKey
            AiProviderType.OPENROUTER -> builtInOpenRouterKey
            AiProviderType.OPENCODE -> builtInOpenCodeKey
            AiProviderType.NVIDIA, AiProviderType.AGENTROUTER -> ""
        }
    }

    fun keySource(provider: AiProviderType): AiKeySource {
        val custom = preferencesManager?.getCustomAiApiKey(provider)?.trim().orEmpty()
        if (isUsableKey(custom)) return AiKeySource.CUSTOM

        val configured = resolveConfiguredKey(provider)
        if (isUsableKey(configured)) return AiKeySource.BUILT_IN

        if (allowBuiltInFallback) {
            val hasEncrypted = provider in setOf(
                AiProviderType.GEMINI,
                AiProviderType.OPENROUTER,
                AiProviderType.OPENCODE
            )
            if (hasEncrypted && resolveKey(provider).isNotBlank()) return AiKeySource.BUILT_IN
        }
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

    private fun decryptSafely(cipherText: String): String {
        return try {
            CryptoUtils.decrypt(cipherText).trim()
        } catch (_: Throwable) {
            ""
        }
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

        private const val ENCRYPTED_GEMINI_KEY =
            "BGkbMuKghm13XtkofUZqwvC7DV6mfwhpbglo9IQI5TJPat5FxTvzpmyHWIEqB6IXmV/wnDr7AYzhJqZlt5/L4hx2XJekQJXgcKlxyZf8DJV9"
        private const val ENCRYPTED_OPENROUTER_KEY =
            "Tsi1wycL1+Cbdm+wfFhc7DpgC1ksFwwFolpzWWCA5KxiS3sH+NziI+JQQKe3+dYOZdAJkKa6aDwRm6NArnknrYyT6RmJWxwNhkf3A3eiWiVvuhZ1YSM8aNAuLaGo9/TQy1J7mbA="
        private const val ENCRYPTED_OPENCODE_KEY =
            "15bkTg0mKwU6Rn0XKnXXM+JrxD3Y/Yc8106zO7lGWlFu0quR2wqv0Sg9WzALUff0DpeAKQxbcVDGhlW+JU74X4NiYV4DQ5xq9yq0xs2ILwlVKaoB396+PXcKfTODCaY="
    }
}
