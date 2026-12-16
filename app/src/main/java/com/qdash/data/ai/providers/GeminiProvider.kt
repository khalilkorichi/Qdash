package com.qdash.data.ai.providers

import com.qdash.data.ai.AiProvider
import com.qdash.data.ai.GeminiApiClient
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.ai.AiThinkingLevel
import com.qdash.domain.model.AiChatMessage
import com.qdash.domain.model.AiFailureException
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient

data class GeminiModelConfig(
    val apiModelId: String,
    val thinkingLevel: AiThinkingLevel? = null,
    val thinkingBudget: Int? = null
)

fun parseGeminiModelConfig(modelId: String): GeminiModelConfig {
    val resolved = AiModelCatalog.resolveModel(modelId)
    return GeminiModelConfig(
        apiModelId = resolved.apiModelId,
        thinkingLevel = resolved.thinkingLevel,
        thinkingBudget = resolved.thinkingBudget
    )
}

class GeminiProvider(
    private val apiKeyProvider: () -> String,
    parentClient: OkHttpClient
) : AiProvider {
    constructor(apiKey: String, parentClient: OkHttpClient) : this({ apiKey }, parentClient)

    override val name = AiProviderType.GEMINI.displayName

    private val client = GeminiApiClient(parentClient)

    override suspend fun sendCardMessage(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String
    ): Result<String> {
        val currentApiKey = apiKeyProvider().trim()
        if (currentApiKey.isBlank()) {
            return Result.failure(AiFailureException.ConfigurationFailure("Gemini API key is empty", name))
        }
        val models = AiModelCatalog.modelsForProvider(AiProviderType.GEMINI)
            .filter { it.isFreeTier }
            .distinctBy { it.apiModelId }

        val errors = mutableListOf<String>()
        for (model in models) {
            try {
                val reply = client.generateChat(
                    apiKey = currentApiKey,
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
        return Result.failure(AiFailureException.AiServiceFailure("All Gemini models failed: ${errors.joinToString("; ")}"))
    }
}
