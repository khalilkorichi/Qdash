package com.qdash.data.ai.providers

import com.qdash.data.ai.AiProvider
import com.qdash.data.ai.OpenAiCompatibleClient
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient

internal suspend fun sendViaOpenAiProvider(
    provider: AiProviderType,
    apiKey: String,
    client: OpenAiCompatibleClient,
    systemPrompt: String,
    history: List<AiChatMessage>,
    userMessage: String
): Result<String> {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
        return Result.failure(
            AiFailureException.ConfigurationFailure("${provider.displayName} API key is empty", provider.displayName)
        )
    }
    val all = AiModelCatalog.modelsForProvider(provider)
    val candidates = (all.filter { it.isFreeTier }.ifEmpty { all }).distinctBy { it.apiModelId }
    val errors = mutableListOf<String>()
    for (model in candidates) {
        try {
            val reply = client.generateChat(
                apiKey = cleanKey,
                model = model,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userMessage,
                enableTools = false
            )
            return Result.success(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiFailureException.AuthFailure) {
            return Result.failure(e)
        } catch (e: Exception) {
            errors.add("${model.id}: ${e.localizedMessage}")
        }
    }
    return Result.failure(AiFailureException.AiServiceFailure("All ${provider.displayName} models failed: ${errors.joinToString("; ")}"))
}

class OpenRouterProvider(
    private val apiKeyProvider: () -> String,
    parentClient: OkHttpClient
) : AiProvider {
    constructor(apiKey: String, parentClient: OkHttpClient) : this({ apiKey }, parentClient)

    override val name = AiProviderType.OPENROUTER.displayName
    private val client = OpenAiCompatibleClient(parentClient)

    override suspend fun sendCardMessage(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String
    ): Result<String> = sendViaOpenAiProvider(AiProviderType.OPENROUTER, apiKeyProvider(), client, systemPrompt, history, userMessage)
}
