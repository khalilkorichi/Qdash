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
}
