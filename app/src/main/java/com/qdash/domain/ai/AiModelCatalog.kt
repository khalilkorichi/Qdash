package com.qdash.domain.ai

import androidx.compose.runtime.Immutable

enum class AiProviderType(
    val displayName: String,
    val baseUrl: String,
    val sortOrder: Int,
    val keyPlaceholder: String
) {
    GEMINI(
        displayName = "Google Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        sortOrder = 0,
        keyPlaceholder = "AIzaSy..."
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        sortOrder = 1,
        keyPlaceholder = "sk-or-v1-..."
    ),
    OPENCODE(
        displayName = "OpenCode Zen",
        baseUrl = "https://opencode.ai/zen/v1",
        sortOrder = 2,
        keyPlaceholder = "sk-..."
    ),
    NVIDIA(
        displayName = "NVIDIA NIM",
        baseUrl = "https://integrate.api.nvidia.com/v1",
        sortOrder = 3,
        keyPlaceholder = "nvapi-..."
    ),
    AGENTROUTER(
        displayName = "AgentRouter",
        baseUrl = "https://agentrouter.org/v1",
        sortOrder = 4,
        keyPlaceholder = "sk-..."
    )
}

enum class AiKeySource {
    CUSTOM,
    BUILT_IN,
    MISSING
}

enum class AiProviderStatus {
    UNKNOWN,
    CONNECTED,
    AUTH_ERROR,
    NO_KEY,
    NETWORK_ERROR
}

enum class AiThinkingLevel(val apiValue: String) {
    MINIMAL("MINIMAL"),
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    HIGH("HIGH")
}

enum class AiModelAvailability {
    UNKNOWN,
    CHECKING,
    AVAILABLE,
    UNAVAILABLE,
    AUTH_ERROR,
    REQUIRES_KEY
}

@Immutable
data class AiModelInfo(
    val id: String,
    val name: String,
    val vendor: String,
    val provider: AiProviderType = AiProviderType.GEMINI,
    val apiModelId: String = id,
    val contextWindow: Int = 128_000,
    val supportsTools: Boolean = true,
    val supportsVision: Boolean = false,
    val supportsThinking: Boolean = false,
    val supportsJsonMode: Boolean = true,
    val isFreeTier: Boolean = true,
    val isRecommended: Boolean = false,
    val thinkingLevel: AiThinkingLevel? = null,
    val thinkingBudget: Int? = null,
    val descriptionAr: String = ""
) {
    val providerDisplayName: String get() = provider.displayName

    val formattedContext: String
        get() = when {
            contextWindow >= 1_000_000 -> "${contextWindow / 1_000_000}M"
            contextWindow >= 1_000 -> "${contextWindow / 1_000}K"
            else -> "$contextWindow"
        }
}

@Immutable
data class AiCatalogRefreshResult(
    val providerStatuses: Map<AiProviderType, AiProviderStatus>,
    val modelAvailability: Map<String, AiModelAvailability>,
    val keySources: Map<AiProviderType, AiKeySource>,
    val openRouterIsFreeTier: Boolean? = null,
    val openRouterDailyRemaining: Int? = null
)

/**
 * Single source of truth for all supported AI models across providers.
 * Verified against live provider catalogs (Gemini v1beta, OpenRouter, OpenCode Zen, NVIDIA NIM, AgentRouter).
 */
object AiModelCatalog {
    const val DEFAULT_MODEL_ID = "gemini-3.5-flash-lite"
    const val DEFAULT_FAST_MODEL_ID = "gemini-3.5-flash-lite"

    val ALL_MODELS: List<AiModelInfo> = listOf(
        // ── Google Gemini (Direct) — Free Tier / Standard ───────────────────
        AiModelInfo(
            id = "gemini-4-hydrogen",
            apiModelId = "gemini-4-hydrogen",
            name = "Gemini 4 Hydrogen",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            isRecommended = true,
            thinkingLevel = AiThinkingLevel.MEDIUM,
            descriptionAr = "الخيار الأفضل والمتوازن للمحادثة، الأدوات، وقراءة الفواتير"
        ),
        AiModelInfo(
            id = "gemini-4-hydrogen-low",
            apiModelId = "gemini-4-hydrogen",
            name = "Gemini 4 Hydrogen (سريع)",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.LOW,
            descriptionAr = "استجابة فورية بتفكير خفيف للأسئلة اليومية السريعة"
        ),
        AiModelInfo(
            id = "gemini-4-hydrogen-high",
            apiModelId = "gemini-4-hydrogen",
            name = "Gemini 4 Hydrogen (عميق)",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.HIGH,
            descriptionAr = "تحليل مالي معمّق ومقارنات دقيقة للميزانية والديون"
        ),
        AiModelInfo(
            id = "gemini-3.8-flash",
            apiModelId = "gemini-3.8-flash",
            name = "Gemini 3.8 Flash",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.MEDIUM,
            descriptionAr = "أحدث إصدار من سلسلة Flash للسرعة والجودة العالية"
        ),
        AiModelInfo(
            id = "gemini-3.5-flash-lite",
            apiModelId = "gemini-3.5-flash-lite",
            name = "Gemini 3.5 Flash-Lite",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            isRecommended = true,
            thinkingLevel = AiThinkingLevel.LOW,
            descriptionAr = "الافتراضي الأسرع والأكثر توازناً للمحادثة اليومية، الصوت، والأدوات"
        ),
        AiModelInfo(
            id = "gemini-3.1-flash-lite",
            apiModelId = "gemini-3.1-flash-lite",
            name = "Gemini 3.1 Flash-Lite",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.MINIMAL,
            descriptionAr = "بديل خفيف ومستقر بزمن استجابة منخفض"
        ),
        AiModelInfo(
            id = "gemini-2.5-flash-lite",
            apiModelId = "gemini-2.5-flash-lite",
            name = "Gemini 2.5 Flash-Lite",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = false,
            isFreeTier = true,
            thinkingBudget = 0,
            descriptionAr = "إصدار احتياطي فائق السرعة بدون تأخير تفكير"
        ),
        AiModelInfo(
            id = "gemini-flash-latest",
            apiModelId = "gemini-flash-latest",
            name = "Gemini Flash (الأحدث)",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.LOW,
            descriptionAr = "يتحدث تلقائياً لأحدث نسخة مستقرة من Gemini Flash"
        ),
        AiModelInfo(
            id = "gemini-flash-lite-latest",
            apiModelId = "gemini-flash-lite-latest",
            name = "Gemini Flash-Lite (الأحدث)",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            thinkingLevel = AiThinkingLevel.LOW,
            descriptionAr = "يتحدث تلقائياً لأحدث نسخة مستقرة من Flash-Lite"
        ),
        AiModelInfo(
            id = "gemma-4-31b-it",
            apiModelId = "gemma-4-31b-it",
            name = "Gemma 4 31B",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 262_144,
            supportsTools = false,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج مفتوح الوزن متعدد الوسائط مباشرة عبر Gemini API"
        ),
        AiModelInfo(
            id = "gemma-4-26b-a4b-it",
            apiModelId = "gemma-4-26b-a4b-it",
            name = "Gemma 4 26B A4B",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 262_144,
            supportsTools = false,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج MoE خفيف وسريع متعدد الوسائط عبر Gemini API"
        ),

        // ── Google Gemini (Direct) — Paid Tier (requires billed Gemini key) ─
        AiModelInfo(
            id = "gemini-4-neon",
            apiModelId = "gemini-4-neon",
            name = "Gemini 4 Neon",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            thinkingLevel = AiThinkingLevel.MEDIUM,
            descriptionAr = "قدرات تحليلية واستدلالية فائقة (يتطلب مفتاح Gemini مدفوع)"
        ),
        AiModelInfo(
            id = "gemini-4-carbon",
            apiModelId = "gemini-4-carbon",
            name = "Gemini 4 Carbon",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            thinkingLevel = AiThinkingLevel.HIGH,
            descriptionAr = "أقوى نموذج استدلال من Google (يتطلب مفتاح Gemini مدفوع)"
        ),
        AiModelInfo(
            id = "gemini-3.1-pro-preview",
            apiModelId = "gemini-3.1-pro-preview",
            name = "Gemini 3.1 Pro",
            vendor = "Google",
            provider = AiProviderType.GEMINI,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "نموذج احترافي للمهام المعقدة (يتطلب مفتاح Gemini مدفوع)"
        ),

        // ── OpenRouter — Verified Free Tier ─────────────────────────────────
        AiModelInfo(
            id = "openrouter/free",
            apiModelId = "openrouter/free",
            name = "Free Models Router (تلقائي)",
            vendor = "OpenRouter",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 200_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            isRecommended = true,
            descriptionAr = "يختار تلقائياً أفضل نموذج مجاني متاح يدعم الأدوات والصور"
        ),
        AiModelInfo(
            id = "google/gemma-4-31b-it:free",
            apiModelId = "google/gemma-4-31b-it:free",
            name = "Gemma 4 31B",
            vendor = "Google",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج Gemma 4 الكثيف مع دعم الصور والأدوات مجاناً"
        ),
        AiModelInfo(
            id = "google/gemma-4-26b-a4b-it:free",
            apiModelId = "google/gemma-4-26b-a4b-it:free",
            name = "Gemma 4 26B A4B",
            vendor = "Google",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نسخة MoE سريعة من Gemma 4 مع دعم الصور والأدوات"
        ),
        AiModelInfo(
            id = "z-ai/glm-5.3:free",
            apiModelId = "z-ai/glm-5.3:free",
            name = "GLM 5.3",
            vendor = "Z.ai",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج استدلال قوي بسياق مليون رمز وأدوات مجاناً"
        ),
        AiModelInfo(
            id = "nvidia/nemotron-3.5-super-vl:free",
            apiModelId = "nvidia/nemotron-3.5-super-vl:free",
            name = "Nemotron 3.5 Super VL",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج متعدد الوسائط 120B (MoE) يدعم الفواتير والأدوات"
        ),
        AiModelInfo(
            id = "nvidia/nemotron-3.5-lightning:free",
            apiModelId = "nvidia/nemotron-3.5-lightning:free",
            name = "Nemotron 3.5 Lightning",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "سريع وخفيف لمهام المساعد اليومية بسياق مليون رمز"
        ),
        AiModelInfo(
            id = "nvidia/nemotron-3-ultra-550b-a55b:free",
            apiModelId = "nvidia/nemotron-3-ultra-550b-a55b:free",
            name = "Nemotron 3 Ultra 550B",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج استدلال ضخم 550B للتحليلات المالية العميقة"
        ),
        AiModelInfo(
            id = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free",
            apiModelId = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free",
            name = "Nemotron 3 Nano Omni",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 256_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج مدمج يدعم الصور والتفكير والأدوات"
        ),
        AiModelInfo(
            id = "recursive/flint-v1.1:free",
            apiModelId = "recursive/flint-v1.1:free",
            name = "Flint 1.1",
            vendor = "Recursive",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج MoE خفيف مفتوح الوزن سريع الاستجابة"
        ),
        AiModelInfo(
            id = "scaledown/toolcall:free",
            apiModelId = "scaledown/toolcall:free",
            name = "Toolcall",
            vendor = "ScaleDown",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = false,
            isFreeTier = true,
            descriptionAr = "متخصص في استدعاء الأدوات بدقة بدون تأخير تفكير"
        ),
        AiModelInfo(
            id = "scaledown/toolcall-fast:free",
            apiModelId = "scaledown/toolcall-fast:free",
            name = "Toolcall Fast",
            vendor = "ScaleDown",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 100_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = false,
            isFreeTier = true,
            descriptionAr = "نسخة أسرع لتنفيذ أوامر تسجيل المعاملات بسرعة"
        ),
        AiModelInfo(
            id = "liquid/lfm-3-1.7b:free",
            apiModelId = "liquid/lfm-3-1.7b:free",
            name = "LFM3 1.7B",
            vendor = "Liquid AI",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج فائق الخفة للأجهزة والردود السريعة"
        ),

        // ── OpenRouter — Flagship Paid (BYOK with credits) ──────────────────
        AiModelInfo(
            id = "anthropic/claude-sonnet-5.5",
            apiModelId = "anthropic/claude-sonnet-5.5",
            name = "Claude Sonnet 5.5",
            vendor = "Anthropic",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "ممتاز في اللغة العربية والتحليل المالي (يتطلب رصيد OpenRouter)"
        ),
        AiModelInfo(
            id = "anthropic/claude-opus-4.8",
            apiModelId = "anthropic/claude-opus-4.8",
            name = "Claude Opus 4.8",
            vendor = "Anthropic",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "أعلى دقة للتحليلات المركبة (يتطلب رصيد OpenRouter)"
        ),
        AiModelInfo(
            id = "openai/gpt-5.5",
            apiModelId = "openai/gpt-5.5",
            name = "GPT-5.5",
            vendor = "OpenAI",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_050_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "نموذج OpenAI الرائد (يتطلب رصيد OpenRouter)"
        ),
        AiModelInfo(
            id = "openai/gpt-5.4-mini",
            apiModelId = "openai/gpt-5.4-mini",
            name = "GPT-5.4 Mini",
            vendor = "OpenAI",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 400_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "سريع واقتصادي من OpenAI (يتطلب رصيد OpenRouter)"
        ),
        AiModelInfo(
            id = "deepseek/deepseek-v4.1-flash",
            apiModelId = "deepseek/deepseek-v4.1-flash",
            name = "DeepSeek V4.1 Flash",
            vendor = "DeepSeek",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "سريع واقتصادي جداً للاستدلال (يتطلب رصيد OpenRouter)"
        ),
        AiModelInfo(
            id = "deepseek/deepseek-v4-pro",
            apiModelId = "deepseek/deepseek-v4-pro",
            name = "DeepSeek V4 Pro",
            vendor = "DeepSeek",
            provider = AiProviderType.OPENROUTER,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "النسخة الرائدة من DeepSeek V4 (يتطلب رصيد OpenRouter)"
        ),

        // ── OpenCode Zen — Verified Free Chat Models ────────────────────────
        AiModelInfo(
            id = "opencode/deepseek-v4.1-flash-free",
            apiModelId = "deepseek-v4.1-flash-free",
            name = "DeepSeek V4.1 Flash Free",
            vendor = "DeepSeek",
            provider = AiProviderType.OPENCODE,
            contextWindow = 200_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            isRecommended = true,
            descriptionAr = "أحدث إصدار مجاني من DeepSeek عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/nemotron-3.5-super-vl-free",
            apiModelId = "nemotron-3.5-super-vl-free",
            name = "Nemotron 3.5 Super VL Free",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENCODE,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "متعدد الوسائط بسياق مليون رمز عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/nemotron-3.5-lightning-free",
            apiModelId = "nemotron-3.5-lightning-free",
            name = "Nemotron 3.5 Lightning Free",
            vendor = "NVIDIA",
            provider = AiProviderType.OPENCODE,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "استجابة سريعة وخفيفة عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/mimo-v2.6-flash-free",
            apiModelId = "mimo-v2.6-flash-free",
            name = "MiMo V2.6 Flash Free",
            vendor = "Xiaomi",
            provider = AiProviderType.OPENCODE,
            contextWindow = 200_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج MiMo السريع المجاني عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/hy4-flash-free",
            apiModelId = "hy4-flash-free",
            name = "Hy4 Flash Free",
            vendor = "Tencent",
            provider = AiProviderType.OPENCODE,
            contextWindow = 1_048_576,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "سريع بسياق مليون رمز عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/flint-v1.1-free",
            apiModelId = "flint-v1.1-free",
            name = "Flint 1.1 Free",
            vendor = "Recursive",
            provider = AiProviderType.OPENCODE,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج خفيف وسريع عبر OpenCode Zen"
        ),
        AiModelInfo(
            id = "opencode/big-pickle",
            apiModelId = "big-pickle",
            name = "Big Pickle",
            vendor = "OpenCode",
            provider = AiProviderType.OPENCODE,
            contextWindow = 200_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "النموذج المجاني الافتراضي في OpenCode Zen"
        ),

        // ── NVIDIA NIM (requires NVIDIA_API_KEY / BYOK) ─────────────────────
        AiModelInfo(
            id = "nvidia-nim/z-ai/glm-5.3-flash",
            apiModelId = "z-ai/glm-5.3-flash",
            name = "GLM 5.3 Flash",
            vendor = "Z.ai",
            provider = AiProviderType.NVIDIA,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "سريع ومتعدد الوسائط عبر خوادم NVIDIA NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/qwen/qwen4-35b-a3b",
            apiModelId = "qwen/qwen4-35b-a3b",
            name = "Qwen 4 35B A3B",
            vendor = "Qwen",
            provider = AiProviderType.NVIDIA,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "دعم ممتاز للعربية والرياضيات عبر NVIDIA NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/moonshotai/kimi-k3.1-pro",
            apiModelId = "moonshotai/kimi-k3.1-pro",
            name = "Kimi K3.1 Pro",
            vendor = "Moonshot AI",
            provider = AiProviderType.NVIDIA,
            contextWindow = 262_144,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "استدلال متقدم وتحليل طويل عبر NVIDIA NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/minimaxai/minimax-m3.1-flash",
            apiModelId = "minimaxai/minimax-m3.1-flash",
            name = "MiniMax M3.1 Flash",
            vendor = "MiniMax",
            provider = AiProviderType.NVIDIA,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "سريع وموفر للرموز عبر NVIDIA NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/nvidia/nemotron-3.5-super-vl-120b-a12b",
            apiModelId = "nvidia/nemotron-3.5-super-vl-120b-a12b",
            name = "Nemotron 3.5 Super VL 120B",
            vendor = "NVIDIA",
            provider = AiProviderType.NVIDIA,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج NVIDIA متعدد الوسائط مباشرة عبر NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/nvidia/nemotron-3.5-lightning-30b-a3b",
            apiModelId = "nvidia/nemotron-3.5-lightning-30b-a3b",
            name = "Nemotron 3.5 Lightning 30B",
            vendor = "NVIDIA",
            provider = AiProviderType.NVIDIA,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "سريع جداً للمحادثات عبر NVIDIA NIM"
        ),
        AiModelInfo(
            id = "nvidia-nim/stepfun-ai/step-5-preview",
            apiModelId = "stepfun-ai/step-5-preview",
            name = "Step 5 Preview",
            vendor = "StepFun",
            provider = AiProviderType.NVIDIA,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = true,
            descriptionAr = "نموذج Step 5 عبر NVIDIA NIM"
        ),

        // ── AgentRouter (requires AGENT_ROUTER_API_KEY / BYOK) ──────────────
        AiModelInfo(
            id = "agentrouter/glm-5.3",
            apiModelId = "glm-5.3",
            name = "GLM 5.3",
            vendor = "Z.ai",
            provider = AiProviderType.AGENTROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "عبر بوابة AgentRouter (يتطلب مفتاح خاص)"
        ),
        AiModelInfo(
            id = "agentrouter/deepseek-v4-flash",
            apiModelId = "deepseek-v4-flash",
            name = "DeepSeek V4 Flash",
            vendor = "DeepSeek",
            provider = AiProviderType.AGENTROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "عبر بوابة AgentRouter (يتطلب مفتاح خاص)"
        ),
        AiModelInfo(
            id = "agentrouter/gpt-5.6-sol",
            apiModelId = "gpt-5.6-sol",
            name = "GPT-5.6 Sol",
            vendor = "OpenAI",
            provider = AiProviderType.AGENTROUTER,
            contextWindow = 1_050_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "عبر بوابة AgentRouter (يتطلب مفتاح خاص)"
        ),
        AiModelInfo(
            id = "agentrouter/claude-opus-4-8",
            apiModelId = "claude-opus-4-8",
            name = "Claude Opus 4.8",
            vendor = "Anthropic",
            provider = AiProviderType.AGENTROUTER,
            contextWindow = 1_000_000,
            supportsTools = true,
            supportsVision = true,
            supportsThinking = true,
            isFreeTier = false,
            descriptionAr = "عبر بوابة AgentRouter (يتطلب مفتاح خاص)"
        )
    )

    private val modelsById: Map<String, AiModelInfo> = ALL_MODELS.associateBy { it.id }

    private val LEGACY_MIGRATIONS: Map<String, String> = mapOf(
        "gemini-3.6-flash-high" to "gemini-4-hydrogen-high",
        "gemini-3.6-flash-medium" to "gemini-4-hydrogen",
        "gemini-3.6-flash-low" to "gemini-4-hydrogen-low",
        "gemini-3.6-flash" to "gemini-3.8-flash",
        "gemini-3.7-flash" to "gemini-3.8-flash",
        "gemini-3.5-flash" to "gemini-3.8-flash",
        "gemini-3.1-flash" to "gemini-3.8-flash",
        "gemini-3.1-pro" to "gemini-3.1-pro-preview",
        "gemini-3-flash-preview" to "gemini-3.8-flash",
        "gemini-3-pro-preview" to "gemini-3.1-pro-preview",
        "gemini-3.1-flash-lite-preview" to "gemini-3.1-flash-lite",
        "gemini-2.5-flash" to "gemini-4-hydrogen",
        "gemini-2.5-pro" to "gemini-3.8-flash",
        "gemini-2.0-flash" to "gemini-4-hydrogen",
        "gemini-1.5-flash" to "gemini-4-hydrogen",
        "gemini-1.5-pro" to "gemini-3.8-flash",
        "gemini-1.0-flash" to "gemini-4-hydrogen",
        "gemini-1.0-pro" to "gemini-4-hydrogen",
        "gemini-4-argon" to "gemini-4-carbon",
        "glm-5.1" to "z-ai/glm-5.3:free",
        "google/gemma-4-26b-a4b:free" to "google/gemma-4-26b-a4b-it:free",
        "google/gemma-2-9b-it:free" to "google/gemma-4-31b-it:free",
        "nvidia/nemotron-3-ultra-55b:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
        "nvidia/nemotron-3-super-120b-a12b:free" to "nvidia/nemotron-3.5-super-vl:free",
        "nvidia/nemotron-3-nano-30b-a3b:free" to "nvidia/nemotron-3.5-lightning:free",
        "nvidia/llama-nemotron-embed-vl-1b-v2:free" to "openrouter/free",
        "liquidai/lfm2.5-1.2b-thinking:free" to "liquid/lfm-3-1.7b:free",
        "deepseek/deepseek-r1:free" to "openrouter/free",
        "cognitivecomputations/dolphin-mistral-24b-venice-edition:free" to "openrouter/free",
        "openai/gpt-oss-120b:free" to "openrouter/free",
        "openai/gpt-oss-20b:free" to "openrouter/free",
        "poolside/laguna-m-1:free" to "openrouter/free",
        "poolside/laguna-xs-2:free" to "openrouter/free",
        "meta-llama/llama-3.1-8b-instruct:free" to "openrouter/free",
        "meta-llama/llama-3.3-70b-instruct:free" to "openrouter/free",
        "mistralai/mistral-7b-instruct:free" to "openrouter/free",
        "cohere/north-mini-code:free" to "openrouter/free",
        "qwen/qwen-2.5-7b-instruct:free" to "openrouter/free",
        "qwen/qwen-3-coder-32b-instruct:free" to "openrouter/free",
        "stepfun/step-3.5-flash:free" to "openrouter/free",
        "arcee/trinity-large-preview:free" to "openrouter/free",
        "arcee/trinity-mini:free" to "openrouter/free",
        "opencode/deepseek-v4-flash-free" to "opencode/deepseek-v4.1-flash-free",
        "opencode/nemotron-3-super-free" to "opencode/nemotron-3.5-super-vl-free",
        "opencode/nemotron-3-ultra-free" to "opencode/nemotron-3.5-super-vl-free"
    )

    private val GENERAL_FALLBACK_IDS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-4-hydrogen-low",
        "gemini-3.8-flash",
        "gemma-4-31b-it",
        "openrouter/free",
        "nvidia/nemotron-3.5-lightning:free",
        "google/gemma-4-31b-it:free",
        "opencode/deepseek-v4.1-flash-free",
        "opencode/nemotron-3.5-lightning-free",
        "nvidia-nim/z-ai/glm-5.3-flash",
        "nvidia-nim/qwen/qwen4-35b-a3b",
        "agentrouter/deepseek-v4-flash"
    )

    private val FAST_FALLBACK_IDS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-4-hydrogen-low",
        "gemini-3.8-flash",
        "openrouter/free",
        "scaledown/toolcall-fast:free",
        "opencode/deepseek-v4.1-flash-free",
        "nvidia-nim/nvidia/nemotron-3.5-lightning-30b-a3b"
    )

    private val VOICE_FAST_IDS = setOf(
        "gemini-3.5-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-flash-lite-latest"
    )

    private val VISION_FALLBACK_IDS = listOf(
        "gemini-4-hydrogen-low",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-3.8-flash",
        "gemini-2.5-flash-lite",
        "gemma-4-31b-it",
        "nvidia/nemotron-3.5-super-vl:free",
        "google/gemma-4-31b-it:free",
        "openrouter/free",
        "opencode/nemotron-3.5-super-vl-free",
        "nvidia-nim/nvidia/nemotron-3.5-super-vl-120b-a12b"
    )

    fun migrateLegacyModelId(savedId: String?): String {
        val trimmed = savedId?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_MODEL_ID
        val mapped = LEGACY_MIGRATIONS[trimmed] ?: trimmed
        return if (modelsById.containsKey(mapped)) mapped else DEFAULT_MODEL_ID
    }

    fun findById(id: String): AiModelInfo? = modelsById[id.trim()]

    fun resolveModel(rawId: String?): AiModelInfo {
        val trimmed = rawId?.trim().orEmpty()
        if (trimmed.isEmpty()) return modelsById.getValue(DEFAULT_MODEL_ID)
        modelsById[trimmed]?.let { return it }
        LEGACY_MIGRATIONS[trimmed]?.let { migrated ->
            modelsById[migrated]?.let { return it }
        }
        return when {
            trimmed.startsWith("gemini-") || trimmed.startsWith("gemma-") -> AiModelInfo(
                id = trimmed,
                apiModelId = trimmed,
                name = trimmed,
                vendor = "Google",
                provider = AiProviderType.GEMINI,
                supportsVision = true,
                supportsTools = trimmed.startsWith("gemini-")
            )
            trimmed.startsWith("opencode/") -> AiModelInfo(
                id = trimmed,
                apiModelId = trimmed.removePrefix("opencode/"),
                name = trimmed.removePrefix("opencode/"),
                vendor = "OpenCode",
                provider = AiProviderType.OPENCODE
            )
            trimmed.startsWith("nvidia-nim/") -> AiModelInfo(
                id = trimmed,
                apiModelId = trimmed.removePrefix("nvidia-nim/"),
                name = trimmed.removePrefix("nvidia-nim/"),
                vendor = "NVIDIA",
                provider = AiProviderType.NVIDIA
            )
            trimmed.startsWith("agentrouter/") -> AiModelInfo(
                id = trimmed,
                apiModelId = trimmed.removePrefix("agentrouter/"),
                name = trimmed.removePrefix("agentrouter/"),
                vendor = "AgentRouter",
                provider = AiProviderType.AGENTROUTER
            )
            trimmed.contains("/") -> AiModelInfo(
                id = trimmed,
                apiModelId = trimmed,
                name = trimmed.substringAfter("/").removeSuffix(":free"),
                vendor = trimmed.substringBefore("/"),
                provider = AiProviderType.OPENROUTER,
                isFreeTier = trimmed.endsWith(":free") || trimmed == "openrouter/free"
            )
            else -> modelsById.getValue(DEFAULT_MODEL_ID)
        }
    }

    fun modelsForProvider(provider: AiProviderType): List<AiModelInfo> =
        ALL_MODELS.filter { it.provider == provider }

    fun sortedProviders(): List<AiProviderType> =
        AiProviderType.entries.sortedBy { it.sortOrder }

    /**
     * Builds a deduplicated fallback chain keyed by (provider, apiModelId) so the same
     * underlying remote endpoint is never hammered multiple times with identical failures.
     */
    fun fallbackChainFor(primaryModelId: String?, fast: Boolean = false): List<AiModelInfo> {
        val primary = resolveModel(primaryModelId ?: if (fast) DEFAULT_FAST_MODEL_ID else DEFAULT_MODEL_ID)
        val tail = if (fast) FAST_FALLBACK_IDS else GENERAL_FALLBACK_IDS
        return deduplicate(listOf(primary) + tail.mapNotNull { modelsById[it] })
    }

    /**
     * Builds a low-latency fallback chain for interactive voice conversations.
     * Respects explicit non-Gemini providers and fast Gemini Lite models; routes heavier
     * Gemini thinking models behind the low-latency Lite chain so spoken replies start quickly.
     */
    fun fastVoiceChain(primaryModelId: String?): List<AiModelInfo> {
        val primary = resolveModel(primaryModelId ?: DEFAULT_FAST_MODEL_ID)
        val fastModels = FAST_FALLBACK_IDS.mapNotNull { modelsById[it] }
        val ordered = if (primary.provider != AiProviderType.GEMINI || primary.id in VOICE_FAST_IDS) {
            listOf(primary) + fastModels
        } else {
            fastModels + listOf(primary)
        }
        return deduplicate(ordered)
    }

    fun visionFallbackChain(preferredModelId: String? = null): List<AiModelInfo> {
        val preferred = preferredModelId?.let { findById(it) }?.takeIf { it.supportsVision }
        val base = buildList {
            if (preferred != null) add(preferred)
            addAll(VISION_FALLBACK_IDS.mapNotNull { modelsById[it] })
        }
        return deduplicate(base)
    }

    private fun deduplicate(candidates: List<AiModelInfo>): List<AiModelInfo> {
        val seen = LinkedHashSet<Pair<AiProviderType, String>>()
        val result = ArrayList<AiModelInfo>(candidates.size)
        for (model in candidates) {
            if (seen.add(model.provider to model.apiModelId)) {
                result.add(model)
            }
        }
        return result
    }
}
