package com.qdash.data.ai

import com.qdash.domain.ai.AiCatalogRefreshResult
import com.qdash.domain.ai.AiModelAvailability
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Zero-quota catalog discovery & provider health verification via read-only GET /models endpoints.
 * Replaces the previous 40-way concurrent generateContent storm.
 */
class AiCatalogService(
    httpClient: OkHttpClient,
    private val keyResolver: AiApiKeyResolver
) {
    private val discoveryClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCatalogStatus(): AiCatalogRefreshResult = withContext(Dispatchers.IO) {
        val keySources = keyResolver.allKeySources()
        val providerStatuses = mutableMapOf<AiProviderType, AiProviderStatus>()
        val modelAvailability = mutableMapOf<String, AiModelAvailability>()
        var openRouterFreeTier: Boolean? = null
        var openRouterDailyRemaining: Int? = null

        coroutineScope {
            val jobs = AiProviderType.entries.associateWith { provider ->
                async { checkProvider(provider) }
            }
            for ((provider, deferred) in jobs) {
                val probe = deferred.await()
                providerStatuses[provider] = probe.status
                if (provider == AiProviderType.OPENROUTER) {
                    openRouterFreeTier = probe.isFreeTier
                    openRouterDailyRemaining = probe.dailyRemaining
                }
                val models = AiModelCatalog.modelsForProvider(provider)
                for (model in models) {
                    val status = when (probe.status) {
                        AiProviderStatus.NO_KEY -> AiModelAvailability.REQUIRES_KEY
                        AiProviderStatus.AUTH_ERROR -> AiModelAvailability.AUTH_ERROR
                        AiProviderStatus.NETWORK_ERROR -> AiModelAvailability.UNKNOWN
                        AiProviderStatus.UNKNOWN -> AiModelAvailability.UNKNOWN
                        AiProviderStatus.CONNECTED -> {
                            when {
                                probe.remoteModelIds == null -> AiModelAvailability.AVAILABLE
                                model.apiModelId in probe.remoteModelIds -> AiModelAvailability.AVAILABLE
                                else -> AiModelAvailability.UNAVAILABLE
                            }
                        }
                    }
                    modelAvailability[model.id] = status
                }
            }
        }

        AiCatalogRefreshResult(
            providerStatuses = providerStatuses,
            modelAvailability = modelAvailability,
            keySources = keySources,
            openRouterIsFreeTier = openRouterFreeTier,
            openRouterDailyRemaining = openRouterDailyRemaining
        )
    }

    private data class ProviderProbe(
        val status: AiProviderStatus,
        val remoteModelIds: Set<String>? = null,
        val isFreeTier: Boolean? = null,
        val dailyRemaining: Int? = null
    )

    private suspend fun checkProvider(provider: AiProviderType): ProviderProbe {
        val key = keyResolver.resolveKey(provider)
        if (key.isBlank()) return ProviderProbe(AiProviderStatus.NO_KEY)

        return try {
            when (provider) {
                AiProviderType.GEMINI -> probeGemini(key)
                AiProviderType.OPENROUTER -> probeOpenRouter(key)
                AiProviderType.OPENCODE -> probeOpenAiModels("${provider.baseUrl}/models", key)
                AiProviderType.NVIDIA -> probeOpenAiModels("${provider.baseUrl}/models", key)
                AiProviderType.AGENTROUTER -> probeOpenAiModels("${provider.baseUrl}/models", key)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            ProviderProbe(AiProviderStatus.NETWORK_ERROR)
        } catch (_: Exception) {
            ProviderProbe(AiProviderStatus.UNKNOWN)
        }
    }

    private suspend fun probeGemini(apiKey: String): ProviderProbe {
        val request = Request.Builder()
            .url("${AiProviderType.GEMINI.baseUrl}/models?pageSize=200")
            .header("x-goog-api-key", apiKey)
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .get()
            .build()
        return discoveryClient.newCall(request).awaitResponse().use { res ->
            val body = res.body?.string().orEmpty()
            when (res.code) {
                in 200..299 -> {
                    val ids = mutableSetOf<String>()
                    val arr = JSONObject(body).optJSONArray("models")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val methods = obj.optJSONArray("supportedGenerationMethods")
                            var canGenerate = false
                            if (methods != null) {
                                for (m in 0 until methods.length()) {
                                    if (methods.optString(m) == "generateContent") {
                                        canGenerate = true
                                        break
                                    }
                                }
                            }
                            if (canGenerate) {
                                obj.optNonNullString("name")?.removePrefix("models/")?.let { ids.add(it) }
                            }
                        }
                    }
                    ProviderProbe(AiProviderStatus.CONNECTED, ids)
                }
                400, 401, 403 -> ProviderProbe(AiProviderStatus.AUTH_ERROR)
                else -> ProviderProbe(AiProviderStatus.UNKNOWN)
            }
        }
    }

    private suspend fun probeOpenRouter(apiKey: String): ProviderProbe {
        val authReq = Request.Builder()
            .url("${AiProviderType.OPENROUTER.baseUrl}/auth/key")
            .header("Authorization", "Bearer $apiKey")
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .get()
            .build()

        var isFree: Boolean? = null
        var dailyRemaining: Int? = null
        val authCode = discoveryClient.newCall(authReq).awaitResponse().use { res ->
            val body = res.body?.string().orEmpty()
            if (res.isSuccessful) {
                val data = runCatching { JSONObject(body).optJSONObject("data") }.getOrNull()
                if (data != null) {
                    isFree = if (data.has("is_free_tier")) data.optBoolean("is_free_tier", true) else null
                    val freeObj = data.optJSONObject("free_model_daily_requests")
                    if (freeObj != null && freeObj.has("remaining")) {
                        dailyRemaining = freeObj.optInt("remaining")
                    }
                }
            }
            res.code
        }
        if (authCode == 401 || authCode == 403) {
            return ProviderProbe(AiProviderStatus.AUTH_ERROR)
        }

        val modelsProbe = probeOpenAiModels("${AiProviderType.OPENROUTER.baseUrl}/models", apiKey = null)
        return modelsProbe.copy(
            status = if (authCode in 200..299) AiProviderStatus.CONNECTED else modelsProbe.status,
            isFreeTier = isFree,
            dailyRemaining = dailyRemaining
        )
    }

    private suspend fun probeOpenAiModels(url: String, apiKey: String?): ProviderProbe {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", AiHttpClient.USER_AGENT)
            .get()
        if (!apiKey.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return discoveryClient.newCall(builder.build()).awaitResponse().use { res ->
            val body = res.body?.string().orEmpty()
            when (res.code) {
                in 200..299 -> {
                    val ids = mutableSetOf<String>()
                    val arr = JSONObject(body).optJSONArray("data")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.optNonNullString("id")?.let { ids.add(it) }
                        }
                    }
                    ProviderProbe(AiProviderStatus.CONNECTED, ids)
                }
                401, 403 -> ProviderProbe(AiProviderStatus.AUTH_ERROR)
                else -> ProviderProbe(AiProviderStatus.UNKNOWN)
            }
        }
    }
}
