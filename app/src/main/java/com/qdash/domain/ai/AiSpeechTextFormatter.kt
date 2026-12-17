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

/**
 * Pure-Kotlin formatter that converts Markdown AI responses into clean, natural Arabic
 * speech text and short synthesis chunks.
 */
object AiSpeechTextFormatter {
    private val NEXT_TAG = Regex("\\[NEXT]", RegexOption.IGNORE_CASE)
    private val FENCED_CODE = Regex("```[\\s\\S]*?```")
    private val MD_LINK = Regex("\\[([^\\]]+)]\\([^)]+\\)")
    private val TABLE_SEP = Regex("^\\s*\\|?[\\s:|-]+\\|?\\s*$", RegexOption.MULTILINE)
    private val HEADING = Regex("^\\s*#{1,6}\\s+", RegexOption.MULTILINE)
    private val QUOTE = Regex("^\\s*>\\s?", RegexOption.MULTILINE)
    private val BULLET = Regex("^\\s*[-*•]\\s+", RegexOption.MULTILINE)
    private val HR = Regex("^\\s*[-*_]{3,}\\s*$", RegexOption.MULTILINE)
    private val INLINE_MD = Regex("[*_`~]+")
    private val PIPE = Regex("\\s*\\|\\s*")
    private val DZD_REGEX = Regex("(?<![\\p{L}])(?:د\\.ج|دج|DZD|DA)(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val EUR_REGEX = Regex("(?<![\\p{L}])EUR(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val USD_REGEX = Regex("(?<![\\p{L}])USD(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val CCP_REGEX = Regex("(?<![\\p{L}])CCP(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val PERCENT_REGEX = Regex("%")
    private val MULTI_NEWLINE = Regex("\\n+")
    private val MULTI_SPACE = Regex("[ \\t]+")
    private val ALLOWED_CHARS = Regex("[^\\p{L}\\p{N}\\s.,،؛؟!:()\\-+/']")
    private val SENTENCE_SPLIT = Regex("(?<=[.؟!])\\s+")

    fun toSpokenArabic(markdown: String, maxChars: Int = 850): String {
        if (markdown.isBlank()) return ""
        var text = markdown
        text = NEXT_TAG.replace(text, ". ")
        text = FENCED_CODE.replace(text, " ")
        text = MD_LINK.replace(text, "$1")
        text = TABLE_SEP.replace(text, "")
        text = HR.replace(text, "")
        text = HEADING.replace(text, "")
        text = QUOTE.replace(text, "")
        text = BULLET.replace(text, "")
        text = INLINE_MD.replace(text, "")
        text = PIPE.replace(text, "، ")
        text = DZD_REGEX.replace(text, "دينار جزائري")
        text = EUR_REGEX.replace(text, "يورو")
        text = USD_REGEX.replace(text, "دولار")
        text = CCP_REGEX.replace(text, "سي سي بي")
        text = PERCENT_REGEX.replace(text, " بالمئة")
        text = MULTI_NEWLINE.replace(text, ". ")
        text = ALLOWED_CHARS.replace(text, " ")
        text = MULTI_SPACE.replace(text, " ").replace("..", ".").replace(". .", ".").trim()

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
     * when using non-streaming synthesis or chunked TTS fallback.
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
