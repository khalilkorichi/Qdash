package com.qdash.domain.ai

enum class AiVoiceOption(
    val apiVoiceName: String,
    val displayNameAr: String,
    val styleAr: String
) {
    KORE("Kore", "سارة", "هادئ وواضح"),
    PUCK("Puck", "أمين", "ودود وحيوي"),
    CHARON("Charon", "كريم", "رصين وعميق"),
    AOEDE("Aoede", "لينا", "دافئ وطبيعي");

    companion object {
        fun fromApiName(raw: String?): AiVoiceOption =
            entries.firstOrNull { it.apiVoiceName.equals(raw?.trim(), ignoreCase = true) } ?: KORE
    }
}

enum class AiSpeechReadingMode {
    /** Reads direct answers, actionable tips, recommendations, and instructions without headings or metadata. */
    FOCUSED,
    /** Reads the entire cleaned response including headings and tabular breakdown rows. */
    FULL
}

/**
 * Pure-Kotlin formatter that converts Markdown AI responses into natural, uninterrupted Arabic
 * speech text and sentence-aligned streaming chunks.
 */
object AiSpeechTextFormatter {
    const val DEFAULT_MAX_SPOKEN_CHARS = 4_000

    private val CRLF = Regex("\\r\\n?")
    private val INVISIBLE_CHARS = Regex("[\u200B-\u200F\uFEFF]")
    private val NEXT_TAG = Regex("\\[NEXT]", RegexOption.IGNORE_CASE)
    private val FENCED_CODE = Regex("```[\\s\\S]*?```")
    private val HTML_BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val HTML_TAG = Regex("</?[a-zA-Z][^>]*>")
    private val MD_IMAGE = Regex("!\\[[^\\]]*]\\([^)]*\\)")
    private val MD_LINK = Regex("\\[([^\\]]+)]\\([^)]+\\)")
    private val BARE_URL = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    private val TABLE_SEP = Regex("^\\s*\\|?[\\s:|-]+\\|?\\s*$")
    private val HR_LINE = Regex("^\\s*(?:[-*_═─━=~]{3,})\\s*$")
    private val HEADING_LINE = Regex("^\\s*#{1,6}\\s+(.+)$")
    private val QUOTE_LINE = Regex("^\\s*>+\\s?(.*)$")
    private val BULLET_PREFIX = Regex("^\\s*[-*•▪▫◆●◦–—]\\s+")
    private val NUMBERED_PREFIX = Regex("^\\s*[\\d٠-٩]+[.)\\-:]\\s+")
    private val ENTIRELY_BOLD = Regex("^[^\\p{L}\\p{N}*]*\\*{2,3}([^*]+)\\*{2,3}[^\\p{L}\\p{N}*]*$")
    private val INLINE_MD = Regex("[*_`~]+")
    private val PIPE = Regex("\\s*\\|\\s*")
    private val LEADING_NON_ALNUM = Regex("^[^\\p{L}\\p{N}(]+")
    private val CHECK_STRIP_SYMBOLS = Regex("[^\\p{L}\\p{M}\\p{N}\\s.,،؛؟!:：()\\-+/'%$€\\u0640]")

    // Structural metadata / boilerplate line prefixes skipped in FOCUSED mode
    private val SKIPPED_META_LINE_PREFIX = Regex(
        "^(?:(?:ال)?عنوان(?:\\s+البطاقة)?|اسم\\s+البطاقة|نوع\\s+البطاقة|بطاقة|وصف\\s+البطاقة|الفترة(?:\\s+المغطاة)?|" +
            "تاريخ\\s+التقرير|المعرّ?ف|رقم\\s+(?:المعاملة|العملية)|حالة\\s+(?:المعاملة|العملية)|" +
            "النموذج(?:\\s+النشط)?|التوقيت|الوقت|المصدر|card\\s+title|period|status|model|id)\\s*[:：]",
        RegexOption.IGNORE_CASE
    )
    private val SKIPPED_RAW_TYPE_LINE = Regex(
        "^(?:النوع|type)\\s*[:：]\\s*(?:EXPENSE|INCOME|TRANSFER|CASH|BANK|CCP|BARIDIMOB|SAVINGS|WALLET|OTHER)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val ASSISTANT_BRAND_ONLY = Regex(
        "^(?:مساعد\\s+)?قدّ?اشّ?(?:\\s+الذكي)?(?:\\s*\\(Kdach\\))?\\s*[:：\\-—]?\\s*$",
        RegexOption.IGNORE_CASE
    )
    // Structural labels removed at the start of a content line so tips flow naturally without robotic labels
    private val LEADING_STRUCTURAL_LABEL = Regex(
        "^(?:نصيحة(?:\\s+(?:ذكية|عملية|اليوم|سريعة|إضافية|مهمة))?|توصية|ملاحظة(?:\\s+مهمة)?|" +
            "خلاصة|الخلاصة|ملخص(?:\\s+سريع)?|الملخص|تذكير|تعليمات|إرشاد|معلومة|" +
            "النتيجة|الإجابة(?:\\s+المباشرة)?|الفائدة|مثال|tip|note|summary)\\s*[:：]\\s*",
        RegexOption.IGNORE_CASE
    )
    // Warning labels kept softly with a comma pause so urgency is preserved
    private val LEADING_WARNING_LABEL = Regex(
        "^(تنبيه|تحذير|مهم(?:\\s+جداً)?)\\s*[:：]\\s*"
    )

    // Currency / quantitative answer detection (to avoid dropping a heading that IS the answer itself)
    private val AMOUNT_WITH_UNIT = Regex(
        "(?:[\\d٠-٩]+(?:[.,٬٫][\\d٠-٩]+)*\\s*(?:د\\.ج|دج|DZD|DA|EUR|USD|GBP|CAD|SAR|AED|TND|€|\\$|%|دينار|يورو|دولار|بالمئة|بالمائة|سنتيم|سونتيم|فرنك|دورو|مليون|ملايين|ملاين|مليار|ملاير|لاف|ألف|الف|آلاف|الاف))|" +
            "(?:(?<![\\p{L}])(?:مليون|مليونين|ملايين|ملاين|مليار|مليارين|ملاير|سنتيم|سونتيم|فرنك|دورو)(?![\\p{L}]))",
        RegexOption.IGNORE_CASE
    )
    private val DUPLICATE_CURRENCY_PAREN = Regex(
        "([\\d٠-٩][\\d٠-٩,٬]*(?:[.,٫][\\d٠-٩]+)?)\\s*(د\\.ج|دج|DZD|DA|دينار\\s+جزائري|EUR|يورو|€|USD|دولار|\\$)\\s*\\(\\s*([\\d٠-٩][\\d٠-٩,٬]*(?:[.,٫][\\d٠-٩]+)?)\\s*(د\\.ج|دج|DZD|DA|دينار\\s+جزائري|EUR|يورو|€|USD|دولار|\\$)\\s*\\)",
        RegexOption.IGNORE_CASE
    )

    // Technical inline noise
    private val ID_PAREN = Regex("\\(\\s*(?:ID|المعرّ?ف|رقم(?:\\s+المعاملة)?)\\s*[:：#]?\\s*[\\d٠-٩]+\\s*\\)", RegexOption.IGNORE_CASE)
    private val HASH_ID = Regex("(?<![\\p{L}\\p{N}])#[\\d٠-٩]+\\b")
    private val BRACKET_META = Regex(
        "\\[\\s*(?:EXPENSE|INCOME|TRANSFER|CONFIRMED|CANCELLED|افتراضي|مستبعد(?:\\s+من\\s+الإجمالي)?|مؤرشف)\\s*]",
        RegexOption.IGNORE_CASE
    )
    private val RAW_ENUM_PAREN = Regex(
        "\\(\\s*(?:EXPENSE|INCOME|TRANSFER|CASH|BANK|BARIDIMOB|SAVINGS|WALLET|OTHER)(?:\\s*,\\s*(?:ID\\s*[:#]?\\s*\\d+))?\\s*\\)",
        RegexOption.IGNORE_CASE
    )
    private val DATE_ONLY_PAREN = Regex(
        "\\(\\s*(?:(?:\\d{4}[-/]\\d{1,2}(?:[-/]\\d{1,2})?)|(?:\\d{1,2}[-/]\\d{1,2}[-/]\\d{4})|" +
            "(?:جانفي|فيفري|مارس|أفريل|ماي|جوان|جويلية|أوت|سبتمبر|أكتوبر|نوفمبر|ديسمبر|" +
            "يناير|فبراير|أبريل|مايو|يونيو|يوليو|أغسطس)\\s+[\\d٠-٩]{4})\\s*\\)"
    )
    private val EMPTY_PARENS = Regex("\\(\\s*\\)")
    private val TRAILING_ZERO_DECIMAL = Regex("(?<=[\\d٠-٩])[.٫][0٠]+(?![\\d٠-٩])")

    private val EUR_REGEX = Regex("(?<![\\p{L}])EUR(?![\\p{L}])|€", RegexOption.IGNORE_CASE)
    private val USD_REGEX = Regex("(?<![\\p{L}])USD(?![\\p{L}])|\\$", RegexOption.IGNORE_CASE)
    private val CCP_REGEX = Regex("(?<![\\p{L}])CCP(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val PERCENT_REGEX = Regex("%")
    private val SOFT_DASH = Regex("\\s*[—–•·←→]+\\s*")
    private val NON_TIME_COLON = Regex("(?<![\\d٠-٩])[:：](?![\\d٠-٩])")
    private val OPEN_PAREN = Regex("\\s*\\(\\s*")
    private val CLOSE_PAREN = Regex("\\s*\\)\\s*")

    // Preserve \p{M} (Arabic diacritics/shadda/tanween) and \u0640 (tatweel) so words are never split
    private val ALLOWED_CHARS = Regex("[^\\p{L}\\p{M}\\p{N}\\s.,،؛؟!:\\-+/'\\u0640]")
    private val MULTI_SPACE = Regex("[ \\t\\n]+")
    private val MULTI_DOT = Regex("\\.{2,}")
    private val DUP_PUNCT = Regex("([.؟!])\\s*[.؟!]+")
    private val DUP_COMMA = Regex("،(?:\\s*،)+")
    private val COMMA_BEFORE_END = Regex("،\\s*([.؟!])")
    private val COMMA_AFTER_END = Regex("([.؟!])\\s*،+")
    private val SPACE_BEFORE_PUNCT = Regex("\\s+([.،؛؟!])")
    private val SENTENCE_SPLIT = Regex("(?<=[.؟!])\\s+")
    private val WORD_SPLIT = Regex("\\s+")
    private val STRIP_FOR_DEDUP = Regex("[^\\p{L}\\p{N}]+")

    fun toSpokenArabic(
        markdown: String,
        maxChars: Int = DEFAULT_MAX_SPOKEN_CHARS,
        mode: AiSpeechReadingMode = AiSpeechReadingMode.FOCUSED,
        fallbackToRawIfEmpty: Boolean = true,
        currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.DINAR
    ): String {
        if (markdown.isBlank()) return ""
        val preprocessed = preprocess(markdown)
        val primary = formatLines(preprocessed, focused = mode == AiSpeechReadingMode.FOCUSED, currencyMode = currencyMode)
        val resolved = if (primary.isNotEmpty() || mode == AiSpeechReadingMode.FULL || !fallbackToRawIfEmpty) {
            primary
        } else {
            formatLines(preprocessed, focused = false, currencyMode = currencyMode)
        }
        return clipAtBoundary(resolved, maxChars)
    }

    private fun preprocess(markdown: String): String {
        var text = CRLF.replace(markdown, "\n")
        text = INVISIBLE_CHARS.replace(text, "")
        text = NEXT_TAG.replace(text, "\n")
        text = FENCED_CODE.replace(text, "\n")
        text = HTML_BR.replace(text, "\n")
        text = HTML_TAG.replace(text, " ")
        text = MD_IMAGE.replace(text, " ")
        text = MD_LINK.replace(text, "$1")
        text = BARE_URL.replace(text, " ")
        return text
    }

    private fun formatLines(text: String, focused: Boolean, currencyMode: AiSpokenCurrencyMode): String {
        val rawLines = text.split("\n")
        val kept = mutableListOf<String>()
        val seenNormalized = HashSet<String>()

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || HR_LINE.matches(trimmed) || TABLE_SEP.matches(trimmed)) continue

            // Markdown table rows
            val isTableRow = trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 2
            if (isTableRow) {
                if (focused) continue
                val cells = PIPE.replace(trimmed.trim('|'), "، ").trim()
                appendCleaned(cells, focused = false, isQuote = false, currencyMode = currencyMode, kept = kept, seen = seenNormalized)
                continue
            }

            // Markdown headings (# .. ######)
            val headingMatch = HEADING_LINE.matchEntire(trimmed)
            if (headingMatch != null) {
                val headingBody = headingMatch.groupValues[1].trim()
                if (focused && !isStandaloneAnswerHeading(headingBody)) continue
                appendCleaned(headingBody, focused = focused, isQuote = false, currencyMode = currencyMode, kept = kept, seen = seenNormalized)
                continue
            }

            // Blockquotes (tips, notes, warnings, conclusions)
            val quoteMatch = QUOTE_LINE.matchEntire(trimmed)
            if (quoteMatch != null) {
                val quoteBody = quoteMatch.groupValues[1].trim()
                if (quoteBody.isNotEmpty()) {
                    appendCleaned(quoteBody, focused = focused, isQuote = true, currencyMode = currencyMode, kept = kept, seen = seenNormalized)
                }
                continue
            }

            // Standalone bold-only heading line (e.g. **مصاريف هذا الشهر**)
            if (focused) {
                val boldMatch = ENTIRELY_BOLD.matchEntire(trimmed)
                if (boldMatch != null && !isStandaloneAnswerHeading(boldMatch.groupValues[1])) {
                    continue
                }
            }

            // Bullets & numbered list items
            var body = BULLET_PREFIX.replace(trimmed, "")
            if (body === trimmed) {
                body = NUMBERED_PREFIX.replace(trimmed, "")
            }

            if (focused && isSkippedLine(body)) continue
            appendCleaned(body, focused = focused, isQuote = false, currencyMode = currencyMode, kept = kept, seen = seenNormalized)
        }

        if (kept.isEmpty()) return ""
        return normalizePunctuation(kept.joinToString(" "))
    }

    private fun isStandaloneAnswerHeading(rawHeading: String): Boolean {
        val plain = stripSymbolsForCheck(rawHeading)
        if (plain.isEmpty()) return false
        val words = plain.split(WORD_SPLIT).filter { it.isNotEmpty() }
        if (AMOUNT_WITH_UNIT.containsMatchIn(plain) && words.size >= 4) return true
        val endsSentence = plain.endsWith('.') || plain.endsWith('؟') || plain.endsWith('!')
        return endsSentence && words.size >= 6
    }

    private fun isSkippedLine(rawBody: String): Boolean {
        val plain = stripSymbolsForCheck(rawBody)
        if (plain.isEmpty()) return true
        if (ASSISTANT_BRAND_ONLY.matches(plain)) return true
        if (SKIPPED_META_LINE_PREFIX.containsMatchIn(plain)) return true
        if (SKIPPED_RAW_TYPE_LINE.matches(plain)) return true
        // Standalone intro/section header ending with a colon and carrying no value (e.g. "التفاصيل:" or "إليك 3 نصائح عملية:")
        if ((plain.endsWith(':') || plain.endsWith('：')) && !AMOUNT_WITH_UNIT.containsMatchIn(plain)) {
            val words = plain.dropLast(1).trim().split(WORD_SPLIT).filter { it.isNotEmpty() }
            if (words.size <= 7) return true
        }
        return false
    }

    private fun stripSymbolsForCheck(raw: String): String {
        val noMd = INLINE_MD.replace(raw, "")
        return CHECK_STRIP_SYMBOLS.replace(noMd, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }

    private fun appendCleaned(
        raw: String,
        focused: Boolean,
        isQuote: Boolean,
        currencyMode: AiSpokenCurrencyMode,
        kept: MutableList<String>,
        seen: MutableSet<String>
    ) {
        var line = INLINE_MD.replace(raw, "").trim()
        line = LEADING_NON_ALNUM.replace(line, "").trim()
        if (line.isEmpty()) return

        if (focused) {
            if (LEADING_WARNING_LABEL.containsMatchIn(line)) {
                line = LEADING_WARNING_LABEL.replace(line, "$1، ")
            } else {
                line = LEADING_STRUCTURAL_LABEL.replace(line, "")
            }
            if (line.isBlank()) return
            if (!isQuote && isSkippedLine(line)) return
        }

        // Remove technical IDs, bracket flags, raw enum tags, and duplicate parenthetical currency
        line = ID_PAREN.replace(line, " ")
        line = HASH_ID.replace(line, "")
        line = BRACKET_META.replace(line, " ")
        line = RAW_ENUM_PAREN.replace(line, " ")
        if (focused) {
            line = DATE_ONLY_PAREN.replace(line, " ")
        }
        line = deduplicateCurrencyParens(line)
        line = EMPTY_PARENS.replace(line, " ")

        // Natural numeric & unit pronunciation
        line = TRAILING_ZERO_DECIMAL.replace(line, "")
        line = AlgerianCurrencyParser.replaceSpokenDzdAmounts(line, currencyMode)
        line = EUR_REGEX.replace(line, " يورو ")
        line = USD_REGEX.replace(line, " دولار ")
        line = CCP_REGEX.replace(line, "سي سي بي")
        line = PERCENT_REGEX.replace(line, " بالمئة")

        // Convert visual separators & parentheses into smooth spoken pauses
        line = SOFT_DASH.replace(line, "، ")
        line = PIPE.replace(line, "، ")
        line = NON_TIME_COLON.replace(line, "، ")
        line = OPEN_PAREN.replace(line, "، ")
        line = CLOSE_PAREN.replace(line, "، ")

        line = ALLOWED_CHARS.replace(line, " ")
        line = normalizePunctuation(line).trim().trim('،', '؛', ':', '-', '/', '+').trim()
        if (line.isEmpty()) return

        // Require at least one letter or digit (never emit lone punctuation)
        if (!line.any { it.isLetterOrDigit() }) return

        val dedupKey = STRIP_FOR_DEDUP.replace(line, "").lowercase()
        if (dedupKey.isNotEmpty() && !seen.add(dedupKey)) return

        val ended = if (line.endsWith('.') || line.endsWith('؟') || line.endsWith('!')) line else "$line."
        kept.add(ended)
    }

    private fun deduplicateCurrencyParens(input: String): String =
        DUPLICATE_CURRENCY_PAREN.replace(input) { m ->
            val n1 = parseComparableNumber(m.groupValues[1])
            val n2 = parseComparableNumber(m.groupValues[3])
            val c1 = canonicalCurrency(m.groupValues[2])
            val c2 = canonicalCurrency(m.groupValues[4])
            if (n1 != null && n2 != null && n1 == n2 && c1 == c2) {
                "${m.groupValues[1]} ${m.groupValues[2]}"
            } else {
                m.value
            }
        }

    private fun parseComparableNumber(raw: String): Double? {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                ',', '٬' -> Unit
                '٫' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString().toDoubleOrNull()
    }

    private fun canonicalCurrency(raw: String): String {
        val norm = raw.trim().lowercase().replace(MULTI_SPACE, " ")
        return when {
            norm in setOf("د.ج", "دج", "dzd", "da", "دينار جزائري") -> "DZD"
            norm in setOf("eur", "يورو", "€") -> "EUR"
            norm in setOf("usd", "دولار", "$") -> "USD"
            else -> norm
        }
    }

    private fun normalizePunctuation(input: String): String {
        var s = MULTI_SPACE.replace(input, " ")
        s = SPACE_BEFORE_PUNCT.replace(s, "$1")
        s = MULTI_DOT.replace(s, ".")
        s = DUP_COMMA.replace(s, "،")
        s = COMMA_BEFORE_END.replace(s, "$1")
        s = COMMA_AFTER_END.replace(s, "$1")
        s = DUP_PUNCT.replace(s, "$1")
        s = MULTI_SPACE.replace(s, " ").trim()
        return s
    }

    private fun clipAtBoundary(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val slice = text.take(maxChars)
        val lastBoundary = slice.lastIndexOfAny(charArrayOf('.', '؟', '!', '،'))
        return if (lastBoundary >= maxChars / 2) {
            slice.substring(0, lastBoundary + 1).trim()
        } else {
            slice.trimEnd()
        }
    }

    fun splitIntoChunks(spokenText: String, maxChunkChars: Int = 260): List<String> {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChunkChars) return listOf(clean)

        val sentences = SENTENCE_SPLIT.split(clean).map { it.trim() }.filter { it.isNotEmpty() }
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            if (current.isNotEmpty() && current.length + sentence.length + 1 > maxChunkChars) {
                chunks.add(current.toString().trim())
                current.clear()
            }
            if (sentence.length > maxChunkChars) {
                val words = sentence.split(" ")
                for (word in words) {
                    if (current.isNotEmpty() && current.length + word.length + 1 > maxChunkChars) {
                        chunks.add(current.toString().trim())
                        current.clear()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(word)
                }
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) chunks.add(current.toString().trim())
        return chunks
    }

    /**
     * Splits spoken text with a compact leading chunk for faster time-to-first-audio
     * and bounded subsequent chunks so long replies play completely without truncation.
     */
    fun splitForStreaming(
        spokenText: String,
        firstChunkMaxChars: Int = 110,
        nextChunkMaxChars: Int = 260
    ): List<String> {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= firstChunkMaxChars) return listOf(clean)

        val firstEnd = findPreferredBreak(clean, firstChunkMaxChars)
        if (firstEnd <= 0 || firstEnd >= clean.length) {
            return splitIntoChunks(clean, nextChunkMaxChars)
        }
        val head = clean.substring(0, firstEnd).trim()
        val tail = clean.substring(firstEnd).trim()
        val result = mutableListOf<String>()
        if (head.isNotEmpty()) result.add(head)
        if (tail.isNotEmpty()) result.addAll(splitIntoChunks(tail, nextChunkMaxChars))
        return result
    }

    /**
     * Extracts complete sentences from a growing LLM-stream [buffer] so TTS synthesis can
     * start while the rest of the reply is still streaming. Returns `(readySentences, tail)`.
     */
    fun extractReadySentences(
        buffer: String,
        isFirst: Boolean,
        minFirstChars: Int = 18,
        minNextChars: Int = 20,
        commaSplitChars: Int = 95
    ): Pair<List<String>, String> {
        if (buffer.isBlank()) return emptyList<String>() to buffer
        val ready = mutableListOf<String>()
        var start = 0
        var firstPending = isFirst
        var i = 0
        while (i < buffer.length) {
            val ch = buffer[i]
            val isDecimalDot = ch == '.' &&
                i > 0 && i + 1 < buffer.length &&
                buffer[i - 1].isDigit() && buffer[i + 1].isDigit()
            val isSentenceEnd = (!isDecimalDot && (ch == '.' || ch == '؟' || ch == '!')) || ch == '\n'
            if (isSentenceEnd) {
                val end = i + 1
                val segment = buffer.substring(start, end).trim()
                val minLen = if (firstPending) minFirstChars else minNextChars
                if (segment.length >= minLen) {
                    ready.add(segment)
                    start = end
                    firstPending = false
                }
            }
            i++
        }
        var tail = buffer.substring(start)
        if (firstPending && tail.trim().length >= commaSplitChars) {
            val trimmedStart = tail.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            val slice = tail.substring(trimmedStart)
            val commaIdx = slice.lastIndexOfAny(charArrayOf('،', '؛', ',', ';'))
            if (commaIdx >= minFirstChars) {
                val segment = slice.substring(0, commaIdx + 1).trim()
                if (segment.isNotEmpty()) {
                    ready.add(segment)
                    tail = slice.substring(commaIdx + 1)
                }
            }
        }
        return ready to tail
    }

    private fun findPreferredBreak(text: String, maxChars: Int): Int {
        val limit = minOf(maxChars, text.length)
        for (i in limit - 1 downTo limit / 3) {
            val ch = text[i]
            if (ch == '.' || ch == '؟' || ch == '!') {
                val isDecimal = ch == '.' && i > 0 && i + 1 < text.length &&
                    text[i - 1].isDigit() && text[i + 1].isDigit()
                if (!isDecimal) return i + 1
            }
        }
        for (i in limit - 1 downTo limit / 2) {
            if (text[i] == '،' || text[i] == '؛' || text[i] == ',') return i + 1
        }
        val space = text.lastIndexOf(' ', limit - 1)
        return if (space > limit / 3) space else limit
    }
}
