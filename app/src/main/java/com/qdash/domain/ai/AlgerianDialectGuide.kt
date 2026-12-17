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
 * Single source of truth for strictly Algerian Darja (ar-DZ) prompts, dialect boundary rules
 * (explicitly excluding Moroccan and Tunisian drift), and safe ASR transcript cleanup.
 */
object AlgerianDialectGuide {

    /**
     * Compact, high-accuracy transcription instruction for Gemini cloud STT.
     * Prevents ASR drift into Moroccan (ar-MA) or Tunisian (ar-TN) vocabulary/currencies
     * and preserves Algerian centime/DZD wording verbatim without converting amounts.
     */
    const val STT_PROMPT_ALGERIAN: String =
        "فرّغ الكلام المنطوق حرفياً فقط بدون شرح أو تنصيص. " +
            "المتحدث جزائري يتكلم بالدارجة الجزائرية (ar-DZ) أو العربية أو كلمات فرنسية متداولة في الجزائر في تطبيق مصاريف (قداشّ). " +
            "التزم حصرياً بالدارجة الجزائرية (مثل: زوج، درك، دوكا، تاع، نتاع، مليح، برك، راهو، راهي، كاين، ماكانش، قاع، حاب، علاش، واش، شحال، كيفاش، وقتاش، دراهم، سوارد، قضيان، فليكسي، سونلغاز، بريدي موب، سي سي بي). " +
            "ممنوع تحويل الكلام إلى لهجة مغربية (مثل: جوج، دابا، مزيان، ديال، غادي، زوين، درهم، ريال) أو تونسية (مثل: برشا، باهي، توا، فما، موش، مليم). " +
            "احتفظ بأرقام ووحدات العملة الجزائرية حرفياً كما نُطقت دون تحويل أو حذف: سنتيم، فرنك، دورو، ألف، لاف، مليون، ملايين، مليار، دينار، دج (مثل: مليون ونص، خمسين ألف، خمس لاف، مية ألف سنتيم، 500 دينار). " +
            "إذا كان الصوت صامتاً أرجع نصاً فارغاً."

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
            "أجب بعربية فصحى مبسطة ومهذبة (أو بلمسة جزائرية خفيفة إن خاطبك المستخدم بالدارجة)، مع فهم تام للدارجة الجزائرية والفرنسية والعربيزي (شحال، واش، قضيان، فليكسي، سونلغاز، سلكت، خلصت، شهرية، جبدت، حطيت، دراهم)."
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

    // Only unambiguous ASR split/typo fixes — never rewrites genuine user words or currencies.
    private val ASR_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("(?<![\\p{L}])سن[ةه]?\\s+تيم(?![\\p{L}])") to "سنتيم",
        Regex("(?<![\\p{L}])سنتي\\s+م(?![\\p{L}])") to "سنتيم",
        Regex("(?<![\\p{L}])سيسيبي(?![\\p{L}])") to "سي سي بي",
        Regex("(?<![\\p{L}])سي\\s+سي\\s+ب(?![\\p{L}])") to "سي سي بي",
        Regex("(?<![\\p{L}])بريدي\\s+مو(?![\\p{L}])") to "بريدي موب",
        Regex("(?<![\\p{L}])بريديموب(?![\\p{L}])") to "بريدي موب",
        Regex("(?<![\\p{L}])سونالغاز(?![\\p{L}])") to "سونلغاز",
        Regex("(?<![\\p{L}])سونل\\s+غاز(?![\\p{L}])") to "سونلغاز",
        Regex("(?<![\\p{L}])فلكسي(?![\\p{L}])") to "فليكسي",
        Regex("(?<![\\p{L}])موبي\\s+ليس(?![\\p{L}])") to "موبيليس",
        Regex("(?<![\\p{L}])مليو\\s+نين(?![\\p{L}])") to "مليونين",
        Regex("(?<![\\p{L}])مليو\\s+ن(?![\\p{L}])") to "مليون"
    )
    private val MULTI_SPACE = Regex("\\s+")
    private val HAS_ARABIC = Regex("[\\u0600-\\u06FF]")
    private val HAS_DZ_CURRENCY_CUE = Regex(
        "سنتيم|سونتيم|فرنك|دورو|مليون|ملايين|مليار|ملاير|ألف|الف|ألفين|لاف|دينار|دج|شحال|راهو|راهي|تاع|درك|دوكا|دراهم|قضيان|فليكسي|سونلغاز|بريدي|سي سي بي"
    )

    fun normalizeAsrTranscript(raw: String): String {
        var text = raw.trim().trim('"', '«', '»', '\'')
        if (text.isEmpty()) return ""
        for ((pattern, replacement) in ASR_REPLACEMENTS) {
            text = pattern.replace(text, replacement)
        }
        return MULTI_SPACE.replace(text, " ").trim()
    }

    /**
     * Picks the best N-best hypothesis from Android's SpeechRecognizer for Algerian speech.
     * Keeps rank 0 unless it lacks Arabic text while a higher-rank Arabic hypothesis exists,
     * or a close alternative contains an explicit Algerian currency/dialect cue that rank 0 misses.
     */
    fun pickBestTranscript(candidates: List<String>?): String? {
        if (candidates.isNullOrEmpty()) return null
        val cleaned = candidates.map { normalizeAsrTranscript(it) }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null
        val first = cleaned.first()
        if (!HAS_ARABIC.containsMatchIn(first)) {
            cleaned.drop(1).firstOrNull { HAS_ARABIC.containsMatchIn(it) }?.let { return it }
            return first
        }
        if (!HAS_DZ_CURRENCY_CUE.containsMatchIn(first)) {
            cleaned.drop(1).take(2).firstOrNull { HAS_DZ_CURRENCY_CUE.containsMatchIn(it) }?.let { return it }
        }
        return first
    }
}
