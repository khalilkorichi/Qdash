package com.qdash.domain.ai

/**
 * Controls how Algerian Dinar (DZD) amounts are spoken aloud by the voice assistant.
 */
enum class AiSpokenCurrencyMode(
    val key: String,
    val labelAr: String
) {
    /** Popular Algerian centime speech (e.g. 25,000 دج -> "زوج ملايين ونص سنتيم"). */
    CENTIME("CENTIME", "بالسنتيم"),
    /** Official Algerian dinar speech (e.g. 25,000 دج -> "25,000 دينار جزائري"). */
    DINAR("DINAR", "بالدينار"),
    /** Speaks dinars alongside the Algerian centime equivalent. */
    BOTH("BOTH", "الاثنين");

    companion object {
        fun fromKey(raw: String?, default: AiSpokenCurrencyMode = CENTIME): AiSpokenCurrencyMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: default
    }
}

/**
 * Controls the reply register in voice conversation mode (strictly Algerian — never Moroccan or Tunisian).
 */
enum class AiVoiceDialectStyle(
    val key: String,
    val labelAr: String
) {
    /** Mirrors the user: natural pan-Algerian Darja when user speaks Darja, simple MSA otherwise. */
    ALGERIAN_AUTO("ALGERIAN_AUTO", "تلقائي"),
    /** Always replies in warm, natural, pan-Algerian Darja. */
    ALGERIAN_DARJA("ALGERIAN_DARJA", "دارجة جزائرية"),
    /** Always replies in simple, warm Arabic while understanding Algerian Darja fully. */
    SIMPLE_MSA("SIMPLE_MSA", "فصحى مبسطة");

    companion object {
        fun fromKey(raw: String?, default: AiVoiceDialectStyle = ALGERIAN_AUTO): AiVoiceDialectStyle =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: default
    }
}

/**
 * Controls how speech input is recognized across voice conversation and inline dictation.
 */
enum class AiVoiceRecognitionMode(
    val key: String,
    val labelAr: String
) {
    /** Fast warmed on-device recognizer with MSA/Algerian repair + automatic cloud failover. */
    SMART_AUTO("SMART_AUTO", "ذكي وسريع"),
    /** Lowest-latency on-device recognition with live words while speaking. */
    FAST_DEVICE("FAST_DEVICE", "فوري"),
    /** Direct streaming Gemini cloud STT for maximum Algerian Darja + MSA accuracy. */
    CLOUD_ACCURATE("CLOUD_ACCURATE", "دقة قصوى");

    companion object {
        fun fromKey(
            raw: String?,
            legacyPreferCloudStt: Boolean = false
        ): AiVoiceRecognitionMode {
            if (!raw.isNullOrBlank()) {
                entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }?.let { return it }
            }
            return if (legacyPreferCloudStt) CLOUD_ACCURATE else SMART_AUTO
        }
    }
}

/**
 * Single source of truth for strictly Algerian Darja (ar-DZ) + Modern Standard Arabic prompts,
 * dialect boundary rules (explicitly excluding Moroccan and Tunisian drift), ASR transcript
 * repair, and confidence-aware N-best candidate selection.
 */
object AlgerianDialectGuide {

    /**
     * Compact, high-accuracy transcription instruction for Gemini cloud STT.
     * Handles BOTH Modern Standard Arabic (الفصحى) and Algerian Darja (ar-DZ) verbatim,
     * prevents ASR drift into Moroccan (ar-MA) or Tunisian (ar-TN) vocabulary/currencies,
     * and preserves Algerian centime/DZD wording without converting amounts.
     */
    const val STT_PROMPT_ALGERIAN: String =
        "فرّغ الكلام المنطوق حرفياً فقط بدون شرح أو علامات تنصيص أو مقدمات. " +
            "المتحدث يتكلم إما بالعربية الفصحى أو بالدارجة الجزائرية (ar-DZ) أو بكلمات فرنسية متداولة في الجزائر داخل تطبيق إدارة مصاريف (قداشّ). " +
            "حافظ على أسلوب المتحدث كما نطق به: الفصحى تبقى فصحى سليمة (أضف، سجّل، كم رصيدي، أنفقت، حوّل، راتب، ميزانية، أقساط) والدارجة الجزائرية تبقى جزائرية أصيلة (زوج، درك، دوكا، تاع، نتاع، مليح، برك، راهو، راهي، كاين، ماكانش، قاع، حاب، علاش، واش، شحال، قداش، كيفاش، وقتاش، دراهم، سوارد، قضيان، فليكسي، سلكت، ضيف، نحي، حط، جبدت، شهرية، سونلغاز، سيال، موبيليس، جيزي، أوريدو، بريدي موب، سي سي بي، الذهبية). " +
            "ممنوع تحويل الكلام إلى لهجة مغربية (مثل: جوج، دابا، مزيان، ديال، غادي، زوين، درهم، ريال) أو تونسية (مثل: برشا، باهي، توا، فما، موش، مليم). " +
            "احتفظ بأرقام ووحدات العملة الجزائرية حرفياً كما نُطقت دون تحويل أو حذف: سنتيم، فرنك، دورو، ألف، لاف، مليون، ملايين، مليار، دينار، دج (مثل: مليون ونص، خمسين ألف، خمس لاف، مية ألف سنتيم، خمسة آلاف دينار، 500 دينار). " +
            "إذا كان الصوت صامتاً أو ضوضاء فقط أرجع نصاً فارغاً."

    fun buildSttPrompt(accountHints: List<String> = emptyList()): String {
        val cleanHints = accountHints
            .asSequence()
            .map { it.replace(CONTROL_OR_NEWLINE_REGEX, " ").trim() }
            .filter { it.length in 2..28 && !SENSITIVE_HINT_REGEX.containsMatchIn(it) }
            .distinct()
            .take(6)
            .toList()
        if (cleanHints.isEmpty()) return STT_PROMPT_ALGERIAN
        return "$STT_PROMPT_ALGERIAN أسماء حسابات المستخدم للمساعدة في الإملاء فقط: ${cleanHints.joinToString("، ")}."
    }

    private const val STRICT_ALGERIAN_BOUNDARY =
        "الهوية اللهجية جزائرية خالصة (ar-DZ: وسط/شرق/غرب/جنوب) وليست مغربية ولا تونسية: " +
            "ممنوع تماماً استخدام أي كلمة أو عملة مغربية (دابا، مزيان، زوين، ديال، ديالي، جوج، غادي، حيتاش، دغيا، تقدية، درهم، ريال) " +
            "أو تونسية (برشا، باهي، توا، فما، موش، أكهو، يزي، متاع، يعيشك، عالسلامة، كيفاه، وقتاه، مليم). " +
            "استعمل عند التحدث بالدارجة مفردات جزائرية أصيلة ومفهومة في كل الولايات (راهو/راهي، درك، مليح، شباب، تاع، زوج، برك، كاين/ماكانش، حاب، على جال، علاش، واش، شحال، كيفاش، وقتاش، قاع، صحيت، يعطيك الصحة، بالخف، قضيان، دراهم، سوارد)."

    private const val CURRENCY_CONVERSION_RULE =
        "قواعد العملة الجزائرية (1 دج = 100 سنتيم = 100 فرنك = 20 دورو؛ كلمة «دراهم» تعني النقود عموماً وليست الدرهم المغربي): " +
            "ألف = 10 دج، ألفين = 20 دج، خمس لاف = 50 دج، عشر لاف = 100 دج، خمسين ألف = 500 دج، مية ألف = 1,000 دج، " +
            "خمس مية ألف/نص مليون = 5,000 دج، مليون = 10,000 دج، مليون ونص = 15,000 دج، مليون وميتين = 12,000 دج، " +
            "زوج ملايين = 20,000 دج، عشر ملايين = 100,000 دج، مليار = 10,000,000 دج (وليس 1 دينار تونسي أو 1,000 دج). " +
            "وعند ذكر «دينار/دج/DA» صراحةً يبقى المبلغ بالدينار كما هو (مثلاً: 5 آلاف دينار = 5,000 دج). " +
            "في الأدوات مرّر دائماً المبلغ بعملة الحساب (دج للجزائر) وليس بالسنتيم."

    fun buildLanguageRule(
        voiceMode: Boolean,
        dialectStyle: AiVoiceDialectStyle = AiVoiceDialectStyle.ALGERIAN_AUTO
    ): String {
        val tone = if (!voiceMode) {
            "أجب بعربية فصحى مبسطة ومهذبة (أو بلمسة جزائرية خفيفة إن خاطبك المستخدم بالدارجة)، مع فهم تام للعربية الفصحى والدارجة الجزائرية والفرنسية والعربيزي (شحال، واش، قضيان، فليكسي، سونلغاز، سلكت، خلصت، شهرية، جبدت، حطيت، دراهم)."
        } else {
            when (dialectStyle) {
                AiVoiceDialectStyle.ALGERIAN_DARJA ->
                    "ردّ دائماً بدارجة جزائرية طبيعية، مهذبة، وخفيفة كأنك جزائري تتحدث مع صاحبك باحترام (بجمل واضحة وسهلة النطق صوتياً)."
                AiVoiceDialectStyle.SIMPLE_MSA ->
                    "ردّ بعربية فصحى مبسطة ودافئة وواضحة للنطق الصوتي، مع فهم تام للدارجة الجزائرية والفرنسية والعربيزي."
                AiVoiceDialectStyle.ALGERIAN_AUTO ->
                    "طابق أسلوب المستخدم: إن تحدث بالدارجة الجزائرية فردّ بدارجة جزائرية طبيعية ومهذبة وواضحة؛ وإن تحدث بالفصحى فردّ بفصحى مبسطة ودافئة."
            }
        }
        return "$tone $STRICT_ALGERIAN_BOUNDARY $CURRENCY_CONVERSION_RULE"
    }

    fun buildVoiceCurrencyRule(currencyMode: AiSpokenCurrencyMode): String = when (currencyMode) {
        AiSpokenCurrencyMode.CENTIME ->
            "انطق واكتب مبالغ الدينار الجزائري بالسنتيم الشعبي الجزائري (مثل: «خمسين ألف سنتيم»، «مية وخمسين ألف سنتيم»، «مليون ونص سنتيم»، «زوج ملايين سنتيم»، مستعيناً بالصيغ المحسوبة بين قوسين في السياق إن وُجدت دون تكرار المبلغ مرتين). واترك العملات الأجنبية بعملتها (يورو، دولار)."
        AiSpokenCurrencyMode.DINAR ->
            "اكتب «دينار جزائري» كاملةً بعد المبالغ دون اختصار، واترك العملات الأجنبية بعملتها (يورو، دولار)."
        AiSpokenCurrencyMode.BOTH ->
            "اذكر المبلغ بـ«دينار جزائري» كاملةً وأردفه بمقابله بالسنتيم الجزائري باختصار طبيعي (مثل: «ألف وخمسمية دينار جزائري، أي مية وخمسين ألف سنتيم»)، واترك العملات الأجنبية بعملتها."
    }

    private val CONTROL_OR_NEWLINE_REGEX = Regex("[\\r\\n\\t]+")
    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200F\\uFEFF]")
    private val SENSITIVE_HINT_REGEX = Regex("\\d{4,}")
    private val META_PREFIX_REGEX = Regex(
        "^(?:النص(?:\\s+المنطوق)?|التفريغ(?:\\s+الصوتي)?|المتحدث|المستخدم(?:\\s+قال)?|transcript|transcription)\\s*[:：\\-]\\s*",
        RegexOption.IGNORE_CASE
    )
    private val NOISE_ONLY_REGEX = Regex(
        "^(?:[\\[(\\{]?(?:صمت|صوت\\s+صامت|لا\\s+يوجد\\s+كلام|موسيقى|ضوضاء|ضجيج|غير\\s+واضح|silence|silent|noise|music|inaudible|no\\s+speech|blank_audio)[\\])\\}]?|[.\\s،؛؟!…\\-_*]+)$",
        RegexOption.IGNORE_CASE
    )
    private val INLINE_NOISE_TAG_REGEX = Regex(
        "[\\[(\\{](?:صمت|موسيقى|ضوضاء|غير\\s+واضح|silence|music|noise|inaudible|blank_audio)[\\])\\}]",
        RegexOption.IGNORE_CASE
    )

    // Unambiguous ASR split/phonetic fixes for Algerian Darja + MSA financial speech.
    // Never rewrites genuine user words or currencies across dialects.
    private val ASR_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        // Centime / dinar / scale splits
        Regex("(?<![\\p{L}])(?:سن[ةه]?\\s+تيم|سنتي\\s+م|سانتيم|سونتيم|صنتيم|صونتيم)(?![\\p{L}])") to "سنتيم",
        Regex("(?<![\\p{L}])(?:دين\\s+ار|دينا\\s+ر)(?![\\p{L}])") to "دينار",
        Regex("(?<![\\p{L}])مليو\\s+نين(?![\\p{L}])") to "مليونين",
        Regex("(?<![\\p{L}])مليو\\s+ن(?![\\p{L}])") to "مليون",
        Regex("(?<![\\p{L}])ملا\\s+يين(?![\\p{L}])") to "ملايين",
        Regex("(?<![\\p{L}])ملي\\s+ار(?![\\p{L}])") to "مليار",
        Regex("(?<![\\p{L}])ملا\\s+ير(?![\\p{L}])") to "ملاير",
        Regex("(?<![\\p{L}])([وب]?)(?:ثلاث|تلت|تلات)\\s+تلاف(?![\\p{L}])") to "$1ثلاث لاف",
        Regex("(?<![\\p{L}])([وب]?)(?:أربع|اربع|ربع)\\s+تلاف(?![\\p{L}])") to "$1أربع لاف",
        Regex("(?<![\\p{L}])([وب]?)خمس\\s+تلاف(?![\\p{L}])") to "$1خمس لاف",
        Regex("(?<![\\p{L}])([وب]?)ست\\s+تلاف(?![\\p{L}])") to "$1ست لاف",
        Regex("(?<![\\p{L}])([وب]?)سبع\\s+تلاف(?![\\p{L}])") to "$1سبع لاف",
        Regex("(?<![\\p{L}])([وب]?)(?:ثمان|تمان|ثمن|تمن)\\s+تلاف(?![\\p{L}])") to "$1ثمان لاف",
        Regex("(?<![\\p{L}])([وب]?)تسع\\s+تلاف(?![\\p{L}])") to "$1تسع لاف",
        Regex("(?<![\\p{L}])([وب]?)عشر\\s+تلاف(?![\\p{L}])") to "$1عشر لاف",
        // Algerian banks, utilities, and telecoms frequently mangled by generic Arabic ASR
        Regex("(?<![\\p{L}])(و?)(?:سيسيبي|سيسبي|سي\\s+سي\\s+ب|سي\\s+سي\\s+باي)(?![\\p{L}])") to "$1سي سي بي",
        Regex("(?<![\\p{L}])(و?)(?:بريدي\\s+مو|بريديمو|بريديموب|باريدي\\s+موب|باريديموب|بريد\\s+موب|بريدي\\s+مب)(?![\\p{L}])") to "$1بريدي موب",
        Regex("(?<![\\p{L}])(و?)(?:سونالغاز|سونل\\s+غاز|سونال\\s+غاز|صونلغاز|صون\\s+الغاز|سون\\s+الغاز)(?![\\p{L}])") to "$1سونلغاز",
        Regex("(?<![\\p{L}])(و?)(?:موبي\\s+ليس|موبليس|موبيليز)(?![\\p{L}])") to "$1موبيليس",
        Regex("(?<![\\p{L}])(و?)دجيزي(?![\\p{L}])") to "$1جيزي",
        Regex("(?<![\\p{L}])(و?)فلكسيت(?![\\p{L}])") to "$1فليكسيت",
        Regex("(?<![\\p{L}])(و?)فلكسي(?![\\p{L}])") to "$1فليكسي",
        Regex("(?<![\\p{L}])(و?)الدهبية(?![\\p{L}])") to "$1الذهبية",
        Regex("(?<![\\p{L}])(و?)اتصالات\\s+الجزاير(?![\\p{L}])") to "$1اتصالات الجزائر"
    )
    private val MULTI_SPACE = Regex("\\s+")
    private val HAS_ARABIC = Regex("[\\u0600-\\u06FF]")
    private val HAS_LETTER_OR_DIGIT = Regex("[\\p{L}\\p{N}]")

    private val HAS_DZ_DOMAIN_CUE = Regex(
        "سنتيم|فرنك|دورو|مليون|ملايين|مليار|ملاير|ألف|الف|ألفين|لاف|تلتلاف|خمستلاف|عشرتلاف|" +
            "دينار|دج|شحال|قداش|راهو|راهي|تاع|نتاع|درك|دوكا|دراهم|سوارد|قضيان|فليكسي|فليكسيت|" +
            "سونلغاز|سيال|موبيليس|جيزي|أوريدو|بريدي\\s+موب|سي\\s+سي\\s+بي|الذهبية|سلكت|خلصت|شهرية|" +
            "ضيف|ضيفلي|نحي|نحيلي|حطلي|جبدت|شريت|قضيت|رابال|بريم"
    )
    private val HAS_MSA_FINANCIAL_CUE = Regex(
        "رصيد|رصيدي|مصاريف|مصروف|دخل|راتب|ميزانية|تحويل|حوّل|حول|معاملة|معاملات|حساب|حسابي|محفظة|محفظتي|" +
            "أضف|اضف|سجّل|سجل|احسب|أنفقت|انفقت|صرفت|دفعت|اشتريت|استلمت|أودعت|سحبت|ديون|دين|أقساط|قسط|اشتراك|فواتير|فاتورة|بقالة|ادخار|توفير"
    )
    private val HAS_NON_DZ_DIALECT_DRIFT = Regex(
        "(?<![\\p{L}])(?:درهم|درهمان|درهمين|ريال|ريالات|مليم|ملاليم|دابا|مزيان|زوين|ديال|ديالي|جوج|غادي|حيتاش|دغيا|تقدية|برشا|باهي|توا|فما|موش|أكهو|يزي|متاع|يعيشك|عالسلامة)(?![\\p{L}])"
    )

    fun normalizeAsrTranscript(raw: String): String {
        var text = ZERO_WIDTH_REGEX.replace(raw, "")
            .replace(INLINE_NOISE_TAG_REGEX, " ")
            .trim()
            .trim('"', '«', '»', '\'')
        text = META_PREFIX_REGEX.replaceFirst(text, "").trim().trim('"', '«', '»', '\'')
        if (text.isEmpty() || NOISE_ONLY_REGEX.matches(text)) return ""
        for ((pattern, replacement) in ASR_REPLACEMENTS) {
            text = pattern.replace(text, replacement)
        }
        return MULTI_SPACE.replace(text, " ").trim()
    }

    /**
     * Checks whether a transcript is empty, noise-only, or too fragmented to send to the AI.
     */
    fun isLowQualityTranscript(text: String, confidence: Float? = null): Boolean {
        val clean = normalizeAsrTranscript(text)
        if (clean.isEmpty()) return true
        val letterOrDigitCount = HAS_LETTER_OR_DIGIT.findAll(clean).count()
        if (letterOrDigitCount < 2) return true
        if (confidence != null && confidence in 0f..0.28f && !HAS_DZ_DOMAIN_CUE.containsMatchIn(clean) && !HAS_MSA_FINANCIAL_CUE.containsMatchIn(clean)) {
            return true
        }
        return false
    }

    /**
     * Backward-compatible 1-arg N-best selector delegating to the confidence-aware scorer.
     */
    fun pickBestTranscript(candidates: List<String>?): String? =
        pickBestTranscript(candidates, confidences = null)

    /**
     * Picks the best N-best hypothesis from Android's SpeechRecognizer for BOTH Modern Standard
     * Arabic (الفصحى) and Algerian Darja (ar-DZ).
     *
     * Combines recognizer confidence (when available) with domain cues (Algerian currency/Darja +
     * MSA financial terms) and penalizes Moroccan/Tunisian drift when a close Algerian/MSA option exists.
     */
    fun pickBestTranscript(candidates: List<String>?, confidences: FloatArray?): String? {
        if (candidates.isNullOrEmpty()) return null
        data class ScoredCandidate(
            val index: Int,
            val text: String,
            val rawConfidence: Float?,
            val hasArabic: Boolean,
            val hasDrift: Boolean,
            val score: Float
        )

        val evaluated = candidates.take(5).mapIndexedNotNull { idx, raw ->
            val cleaned = normalizeAsrTranscript(raw)
            if (cleaned.isEmpty()) return@mapIndexedNotNull null
            val conf = confidences?.getOrNull(idx)?.takeIf { it in 0f..1f }
            val hasArabic = HAS_ARABIC.containsMatchIn(cleaned)
            val hasDrift = HAS_NON_DZ_DIALECT_DRIFT.containsMatchIn(cleaned)
            val hasDzCue = HAS_DZ_DOMAIN_CUE.containsMatchIn(cleaned)
            val hasMsaCue = HAS_MSA_FINANCIAL_CUE.containsMatchIn(cleaned)
            val hasParsedMoney = AlgerianCurrencyParser.extractMentions(cleaned).isNotEmpty()

            // Base acoustic prior: real confidence when provided, else gentle rank decay.
            val basePrior = conf ?: (1.0f - idx * 0.06f).coerceAtLeast(0.70f)
            var score = basePrior
            if (hasArabic) score += 0.35f
            if (hasDzCue) score += 0.16f
            if (hasMsaCue) score += 0.12f
            if (hasParsedMoney) score += 0.10f
            if (hasDrift) score -= 0.24f
            ScoredCandidate(idx, cleaned, conf, hasArabic, hasDrift, score)
        }
        if (evaluated.isEmpty()) return null

        val first = evaluated.first()
        // Protect a very high-confidence, clean Arabic rank-0 hypothesis from noisy low-confidence alternatives.
        if (first.hasArabic && !first.hasDrift && (first.rawConfidence ?: 0f) >= 0.88f) {
            val strongBetter = evaluated.drop(1).firstOrNull { cand ->
                cand.hasArabic && !cand.hasDrift && (cand.rawConfidence ?: 0f) >= 0.72f && cand.score > first.score + 0.08f
            }
            return strongBetter?.text ?: first.text
        }

        val best = evaluated.maxByOrNull { it.score } ?: first
        // Never downgrade a clean Arabic rank-0 to a very low-confidence candidate (< 0.45) unless rank-0 has drift.
        if (best.index != first.index &&
            first.hasArabic &&
            !first.hasDrift &&
            best.rawConfidence != null &&
            best.rawConfidence < 0.45f
        ) {
            return first.text
        }
        return best.text
    }
}
