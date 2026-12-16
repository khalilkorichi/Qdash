package com.qdash.data.ai.providers

import com.qdash.data.ai.AiProvider
import com.qdash.data.ai.OpenAiCompatibleClient
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.AiChatMessage
import okhttp3.OkHttpClient

class NvidiaProvider(
    private val apiKeyProvider: () -> String,
    parentClient: OkHttpClient
) : AiProvider {
    constructor(apiKey: String, parentClient: OkHttpClient) : this({ apiKey }, parentClient)

    override val name = AiProviderType.NVIDIA.displayName
    private val client = OpenAiCompatibleClient(parentClient)

    override suspend fun sendCardMessage(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String
    ): Result<String> = sendViaOpenAiProvider(AiProviderType.NVIDIA, apiKeyProvider(), client, systemPrompt, history, userMessage)
}
