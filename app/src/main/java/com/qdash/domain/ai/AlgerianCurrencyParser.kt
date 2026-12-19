package com.qdash.domain.ai

import com.qdash.core.utils.AmountConversionEngine
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class ParsedMoneyMention(
    val rawText: String,
    val amountDzd: Double,
    val isExplicitUnit: Boolean,
    val isCentimeBased: Boolean,
    val startIndex: Int,
    val endIndex: Int
)

/**
 * Authoritative pure-Kotlin parser for Algerian colloquial centime and official DZD expressions
 * (both digits and spoken Arabic/Darja/French-mixed words).
 *
 * Strictly Algerian scale:
 * - 1 DZD = 100 centimes = 100 francs = 20 doros
 * - ألف (without دينار/دج) = 1,000 centimes = 10 DZD
 * - مليون (without دينار/دج) = 1,000,000 centimes = 10,000 DZD
 * - مليار (without دينار/دج) = 1,000,000,000 centimes = 10,000,000 DZD
 * - Explicit دينار/دج/DA/DZD keeps face value (e.g. "5 آلاف دينار" = 5,000 DZD).
 * - Moroccan (درهم، ريال), Tunisian (مليم), and foreign currencies (EUR, USD, ...) are excluded.
 */
object AlgerianCurrencyParser {

    private enum class UnitKind { DZD, CENTIME, DORO, FOREIGN }

    private sealed class Tok(val start: Int, val end: Int) {
        class Num(val value: Double, val isDigit: Boolean, val raw: String, start: Int, end: Int) : Tok(start, end)
        class FusedThousands(val count: Int, start: Int, end: Int) : Tok(start, end)
        class Scale(val factor: Long, val implicitCount: Long?, start: Int, end: Int) : Tok(start, end)
        class Fraction(val value: Double, start: Int, end: Int) : Tok(start, end)
        class CurrencyUnit(val kind: UnitKind, start: Int, end: Int) : Tok(start, end)
        class Conj(start: Int, end: Int) : Tok(start, end)
        class Minus(start: Int, end: Int) : Tok(start, end)
        class Word(val norm: String, start: Int, end: Int) : Tok(start, end)
        class Sep(val ch: Char, start: Int, end: Int) : Tok(start, end)
    }

    private data class Term(
        val centimeRaw: Double,
        val dzdRaw: Double
    )

    private val DIACRITICS = Regex("\\p{M}+")
    private val TOKEN_SCAN = Regex(
        """\d[\d\u0660-\u0669\u06F0-\u06F9]*(?:[.,٬٫ ]\d{3})*(?:[.,٫]\d{1,2})?|""" +
            """[\u0660-\u0669\u06F0-\u06F9]+(?:[.,٬٫ ][\u0660-\u0669\u06F0-\u06F9]{3})*(?:[.,٫][\u0660-\u0669\u06F0-\u06F9]{1,2})?|""" +
            """د\.ج|""" +
            """[A-Za-z\u0621-\u064A\u0671\u067E\u0686\u06A4\u06A8\u06AF\u064B-\u065F\u0670]+|""" +
            """[€$%/:.\-,،؛؟!()\[\]{}]"""
    )
    private val NUMBER_WITH_DECIMAL_CHECK = Regex("""^\d+(?:[.,٬٫]\d+)*$""")

    private val UNITS_MAP = mapOf(
        "واحد" to 1, "واحده" to 1, "وحده" to 1, "احد" to 1, "احدي" to 1,
        "اثنين" to 2, "اثنان" to 2, "ثنين" to 2, "تنين" to 2, "زوج" to 2, "زوز" to 2, "اثنا" to 2, "اثني" to 2, "اثنتا" to 2, "اثنتي" to 2, "اثنتان" to 2, "اثنتين" to 2,
        "ثلاثه" to 3, "ثلاث" to 3, "تلاته" to 3, "تلات" to 3, "تلت" to 3,
        "اربعه" to 4, "اربع" to 4, "ربعه" to 4,
        "خمسه" to 5, "خمس" to 5,
        "سته" to 6, "ست" to 6,
        "سبعه" to 7, "سبع" to 7,
        "ثمانيه" to 8, "ثماني" to 8, "ثمان" to 8, "تمانيه" to 8, "تمان" to 8, "تمن" to 8, "ثمن" to 8,
        "تسعه" to 9, "تسع" to 9
    )

    private val TEENS_MAP = mapOf(
        "عشره" to 10, "عشر" to 10,
        "حداش" to 11, "حدعش" to 11, "حداشن" to 11, "احداش" to 11,
        "ثناش" to 12, "تناش" to 12, "طناش" to 12, "ثنعش" to 12, "طناشن" to 12, "ثناشن" to 12,
        "ثلطاش" to 13, "تلطاش" to 13, "ثلتاش" to 13, "تلتاش" to 13, "ثلطاشن" to 13,
        "ربعطاش" to 14, "اربعطاش" to 14, "ربعطاشن" to 14, "اربعطاشن" to 14, "ربعتاش" to 14,
        "خمسطاش" to 15, "خمستاش" to 15, "خمسطاشن" to 15, "خمستاشن" to 15,
        "سطاش" to 16, "ستاش" to 16, "سطاشن" to 16, "ستعش" to 16,
        "سبعطاش" to 17, "سبعتاش" to 17, "سبعطاشن" to 17,
        "ثمنطاش" to 18, "تمنطاش" to 18, "ثمنتاش" to 18, "تمنتاش" to 18, "ثمنطاشن" to 18,
        "تسعطاش" to 19, "تسعتاش" to 19, "تسعطاشن" to 19
    )

    private val TENS_MAP = mapOf(
        "عشرين" to 20, "عشرون" to 20,
        "ثلاثين" to 30, "ثلاثون" to 30, "تلاتين" to 30, "تلاتون" to 30,
        "اربعين" to 40, "اربعون" to 40, "ربعين" to 40,
        "خمسين" to 50, "خمسون" to 50,
        "ستين" to 60, "ستون" to 60,
        "سبعين" to 70, "سبعون" to 70,
        "ثمانين" to 80, "ثمانون" to 80, "تمانين" to 80,
        "تسعين" to 90, "تسعون" to 90
    )

    private val HUNDREDS_MAP = mapOf(
        "ميه" to 100, "مايه" to 100, "مئه" to 100, "مائه" to 100, "ميا" to 100,
        "ميتين" to 200, "ميتان" to 200, "مائتين" to 200, "مائتان" to 200, "متين" to 200, "مئتين" to 200, "مئتان" to 200, "ميتا" to 200, "مائتا" to 200, "مئتا" to 200,
        "ثلاثميه" to 300, "تلتميه" to 300, "تلاتميه" to 300, "ثلاثمائه" to 300, "ثلاثمئه" to 300,
        "اربعميه" to 400, "ربعميه" to 400, "اربعمائه" to 400, "اربعمئه" to 400,
        "خمسميه" to 500, "خمسمائه" to 500, "خمسمئه" to 500,
        "ستميه" to 600, "ستمائه" to 600, "ستمئه" to 600,
        "سبعميه" to 700, "سبعمائه" to 700, "سبعمئه" to 700,
        "ثمانميه" to 800, "ثمنميه" to 800, "تمنميه" to 800, "ثمانمائه" to 800, "ثمانمئه" to 800,
        "تسعميه" to 900, "تسعمائه" to 900, "تسعمئه" to 900
    )

    private val FUSED_THOUSANDS_MAP = mapOf(
        "ثلاثلاف" to 3, "ثلاثتلاف" to 3, "تلتلاف" to 3, "تلتالاف" to 3, "ثلاثالاف" to 3, "تلاتلاف" to 3, "تلاتالاف" to 3,
        "اربعتلاف" to 4, "اربعتالاف" to 4, "ربعتلاف" to 4, "ربعتالاف" to 4, "ربعالاف" to 4, "اربعلاف" to 4,
        "خمستلاف" to 5, "خمستالاف" to 5, "خمسلاف" to 5, "خمسالاف" to 5,
        "ستلاف" to 6, "ستتلاف" to 6, "ستالاف" to 6, "ستتالاف" to 6,
        "سبعتلاف" to 7, "سبعتالاف" to 7, "سبعلاف" to 7, "سبعالاف" to 7,
        "ثمنتلاف" to 8, "ثمنتالاف" to 8, "تمنتلاف" to 8, "تمنتالاف" to 8, "ثمانلاف" to 8,
        "تسعتلاف" to 9, "تسعتالاف" to 9, "تسعلاف" to 9, "تسعالاف" to 9,
        "عشرتلاف" to 10, "عشرتالاف" to 10, "عشرلاف" to 10, "عشرالاف" to 10
    )

    private val SCALE_MAP: Map<String, Pair<Long, Long?>> = mapOf(
        "الف" to (1_000L to 1L),
        "الاف" to (1_000L to null),
        "لاف" to (1_000L to null),
        "تلاف" to (1_000L to null),
        "الفين" to (1_000L to 2L),
        "الفان" to (1_000L to 2L),
        "الفا" to (1_000L to 2L),
        "mille" to (1_000L to 1L),
        "milles" to (1_000L to null),
        "مليون" to (1_000_000L to 1L),
        "مليونين" to (1_000_000L to 2L),
        "مليونان" to (1_000_000L to 2L),
        "مليونا" to (1_000_000L to 2L),
        "ملايين" to (1_000_000L to null),
        "ملاين" to (1_000_000L to null),
        "million" to (1_000_000L to 1L),
        "millions" to (1_000_000L to null),
        "مليار" to (1_000_000_000L to 1L),
        "مليارين" to (1_000_000_000L to 2L),
        "ملياران" to (1_000_000_000L to 2L),
        "مليارا" to (1_000_000_000L to 2L),
        "ملاير" to (1_000_000_000L to null),
        "ملايير" to (1_000_000_000L to null),
        "milliard" to (1_000_000_000L to 1L),
        "milliards" to (1_000_000_000L to null)
    )

    private val DZD_UNITS = setOf("دج", "د.ج", "دينار", "دينارا", "ديناران", "دينارين", "دنانير", "dzd", "da", "dinar", "dinars")
    private val DZD_ADJECTIVES = setOf("جزائري", "جزائريا", "جزائريان", "جزائريين", "جزائريه")
    private val CENTIME_UNITS = setOf("سنتيم", "سنتيمات", "سنتيمان", "سونتيم", "سانتيم", "فرنك", "فرانك", "centime", "centimes", "santim", "franc", "francs", "ct")
    private val DORO_UNITS = setOf("دورو", "douro", "doro", "doros")
    private val FOREIGN_UNITS = setOf(
        "eur", "euro", "euros", "يورو", "اورو", "€",
        "usd", "dollar", "dollars", "دولار", "دولارات", "$",
        "gbp", "£", "cad", "sar", "aed", "tnd", "mad",
        "درهم", "درهمان", "درهمين", "ريال", "ريالات", "مليم", "ملاليم",
        "%", "بالميه", "بالمئه", "بالمائه"
    )
    private val FRACTION_WORDS = mapOf("نص" to 0.5, "نصف" to 0.5, "ربع" to 0.25)
    private val RUB_AS_FOUR_FOLLOWERS = setOf("ميه", "مايه", "مئه", "مائه", "ميا", "ملايين", "ملاين", "ملاير", "ملايير", "الاف", "لاف", "تلاف")
    private val MINUS_WORDS = setOf("غير", "الا")
    private val WAW_KEEP_WORDS = setOf("واحد", "واحده", "وحده", "واحدين", "واش", "وين", "وقتاش", "والو", "واحدهم", "واصل", "وصل", "وصلتني", "واسمو")
    private val NON_MONEY_AFTER_ALF = setOf("مبروك", "شكر", "سلامه", "مره", "مرحبا", "عافيه", "سنه", "عام", "خير", "رحمه", "تحيه", "صحه")
    private val YEAR_PREFIX_WORDS = setOf("سنه", "عام", "جانفي", "فيفري", "مارس", "افريل", "ماي", "جوان", "جويلية", "جويليه", "اوت", "سبتمبر", "اكتوبر", "نوفمبر", "ديسمبر", "يناير", "فبراير", "ابريل", "يونيو", "يوليو", "اغسطس")
    private val NUMBER_OR_UNIT_SET: Set<String> by lazy {
        UNITS_MAP.keys + TEENS_MAP.keys + TENS_MAP.keys + HUNDREDS_MAP.keys +
            FUSED_THOUSANDS_MAP.keys + SCALE_MAP.keys + FRACTION_WORDS.keys +
            DZD_UNITS + CENTIME_UNITS + DORO_UNITS + MINUS_WORDS
    }

    private val intFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue() = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
    }
    private val decFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue() = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun normalizeArabicWord(raw: String): String {
        val stripped = DIACRITICS.replace(raw, "").replace("\u0640", "").lowercase(Locale.US)
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun parseNumericToken(raw: String): Double? {
        val western = normalizeDigits(raw).trim()
        val compact = western.replace(" ", "").replace("\u00A0", "").replace('٬', ',').replace('٫', '.')
        if (!NUMBER_WITH_DECIMAL_CHECK.matches(compact)) return null
        val cleaned = when {
            compact.contains('.') && compact.contains(',') -> {
                if (compact.lastIndexOf(',') > compact.lastIndexOf('.')) {
                    compact.replace(".", "").replace(',', '.')
                } else {
                    compact.replace(",", "")
                }
            }
            compact.contains(',') -> {
                val parts = compact.split(',')
                if (parts.size == 2 && parts[1].length in 1..2) "${parts[0]}.${parts[1]}"
                else compact.replace(",", "")
            }
            compact.contains('.') -> {
                val parts = compact.split('.')
                if (parts.size > 2) compact.replace(".", "") else compact
            }
            else -> compact
        }
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun tokenize(text: String): List<Tok> {
        val out = mutableListOf<Tok>()
        for (m in TOKEN_SCAN.findAll(text)) {
            val raw = m.value
            val start = m.range.first
            val end = m.range.last + 1
            if (raw.length == 1 && raw[0] in "€$%") {
                out.add(Tok.CurrencyUnit(UnitKind.FOREIGN, start, end))
                continue
            }
            if (raw.length == 1 && !raw[0].isLetterOrDigit()) {
                out.add(Tok.Sep(raw[0], start, end))
                continue
            }
            if (raw == "د.ج") {
                out.add(Tok.CurrencyUnit(UnitKind.DZD, start, end))
                continue
            }
            val firstDigit = raw[0] in '0'..'9' || raw[0] in '٠'..'٩' || raw[0] in '۰'..'۹'
            if (firstDigit) {
                val num = parseNumericToken(raw)
                if (num != null) out.add(Tok.Num(num, isDigit = true, raw = raw, start = start, end = end))
                else out.add(Tok.Word(raw.lowercase(Locale.US), start, end))
                continue
            }
            emitWordTokens(raw, start, end, out)
        }
        return out
    }

    private fun emitWordTokens(raw: String, start: Int, end: Int, out: MutableList<Tok>) {
        val norm = normalizeArabicWord(raw)
        if (norm.isEmpty()) return
        if (norm == "و") {
            out.add(Tok.Conj(start, end))
            return
        }
        // Split leading conjunction "و" (e.g. "ونص", "وميتين", "وخمسين", "وبمليون")
        if (norm.startsWith("و") && norm.length >= 2 && norm !in WAW_KEEP_WORDS) {
            val rest = norm.substring(1)
            val restStartsNumOrBa = rest in NUMBER_OR_UNIT_SET ||
                (rest.startsWith("ب") && rest.length >= 2 && rest.substring(1) in NUMBER_OR_UNIT_SET)
            if (restStartsNumOrBa) {
                out.add(Tok.Conj(start, start + 1))
                emitWordTokens(raw.substring(1), start + 1, end, out)
                return
            }
        }
        // Split leading preposition "ب" / "بـ" (e.g. "بخمسين", "بمليون", "بألفين", "بمية")
        if (norm.startsWith("ب") && norm.length >= 2 && norm !in NUMBER_OR_UNIT_SET) {
            val rest = norm.substring(1)
            if (rest in NUMBER_OR_UNIT_SET) {
                emitClassifiedWord(rest, start + 1, end, out)
                return
            }
        }
        // MSA singular accusative with tanween fath ("ألفاً", "مليوناً", "ملياراً") = 1x,
        // whereas dual construct without tanween ("ألفا دينار", "مليونا دينار") = 2x.
        if (raw.contains('\u064B')) {
            val tanweenFactor = when (norm) {
                "الفا" -> 1_000L
                "مليونا" -> 1_000_000L
                "مليارا" -> 1_000_000_000L
                else -> null
            }
            if (tanweenFactor != null) {
                out.add(Tok.Scale(tanweenFactor, 1L, start, end))
                return
            }
        }
        emitClassifiedWord(norm, start, end, out)
    }

    private fun emitClassifiedWord(norm: String, start: Int, end: Int, out: MutableList<Tok>) {
        FUSED_THOUSANDS_MAP[norm]?.let {
            out.add(Tok.FusedThousands(it, start, end))
            return
        }
        SCALE_MAP[norm]?.let { (factor, implicit) ->
            out.add(Tok.Scale(factor, implicit, start, end))
            return
        }
        if (norm in DZD_UNITS) {
            if (norm == "ديناران" || norm == "دينارين") {
                out.add(Tok.Num(2.0, isDigit = false, raw = norm, start = start, end = end))
            }
            out.add(Tok.CurrencyUnit(UnitKind.DZD, start, end))
            return
        }
        if (norm in CENTIME_UNITS) {
            out.add(Tok.CurrencyUnit(UnitKind.CENTIME, start, end))
            return
        }
        if (norm in DORO_UNITS) {
            out.add(Tok.CurrencyUnit(UnitKind.DORO, start, end))
            return
        }
        if (norm in FOREIGN_UNITS) {
            out.add(Tok.CurrencyUnit(UnitKind.FOREIGN, start, end))
            return
        }
        if (norm in MINUS_WORDS) {
            out.add(Tok.Minus(start, end))
            return
        }
        if (norm == "ربع") {
            // Disambiguated in context: "ربع مية" / "ربع ملايين" = 4, otherwise 0.25
            out.add(Tok.Fraction(0.25, start, end))
            return
        }
        FRACTION_WORDS[norm]?.let {
            out.add(Tok.Fraction(it, start, end))
            return
        }
        UNITS_MAP[norm]?.let {
            out.add(Tok.Num(it.toDouble(), isDigit = false, raw = norm, start = start, end = end))
            return
        }
        TEENS_MAP[norm]?.let {
            out.add(Tok.Num(it.toDouble(), isDigit = false, raw = norm, start = start, end = end))
            return
        }
        TENS_MAP[norm]?.let {
            out.add(Tok.Num(it.toDouble(), isDigit = false, raw = norm, start = start, end = end))
            return
        }
        HUNDREDS_MAP[norm]?.let {
            out.add(Tok.Num(it.toDouble(), isDigit = false, raw = norm, start = start, end = end))
            return
        }
        out.add(Tok.Word(norm, start, end))
    }

    private fun isRubActingAsFour(tokens: List<Tok>, idx: Int): Boolean {
        val tok = tokens.getOrNull(idx) as? Tok.Fraction ?: return false
        if (tok.value != 0.25) return false
        val next = tokens.getOrNull(idx + 1) ?: return false
        return when (next) {
            is Tok.Num -> !next.isDigit && next.value == 100.0 && next.raw in RUB_AS_FOUR_FOLLOWERS
            is Tok.Scale -> next.implicitCount == null // ملايين، ملاير، آلاف، لاف (NOT "ربع مليون" or "ربع مليار")
            else -> false
        }
    }

    /**
     * Reads a numeric value in [0, 999.99] (or an explicit digit number of any magnitude) starting at [startIdx].
     * Returns `(value, nextIndex, isPureSingleDigit)` or `null`.
     */
    private fun readNumber(tokens: List<Tok>, startIdx: Int): Triple<Double, Int, Boolean>? {
        val first = tokens.getOrNull(startIdx) ?: return null
        if (first is Tok.Num && first.isDigit) {
            return Triple(first.value, startIdx + 1, true)
        }
        if (isRubActingAsFour(tokens, startIdx)) {
            val next = tokens.getOrNull(startIdx + 1)
            if (next is Tok.Num && !next.isDigit && next.value == 100.0) {
                var acc = 400.0
                var pos = startIdx + 2
                if (tokens.getOrNull(pos) is Tok.Conj) {
                    val sub = readBelow100Words(tokens, pos + 1)
                    if (sub != null) {
                        acc += sub.first
                        pos = sub.second
                    }
                }
                return Triple(acc, pos, false)
            }
            return Triple(4.0, startIdx + 1, false)
        }
        if (first !is Tok.Num) return null

        var pos = startIdx
        var acc = 0.0
        val v = first.value

        // e.g. "ثلاث مية" / "خمس مية"
        if (v in 2.0..9.0) {
            val next = tokens.getOrNull(pos + 1)
            if (next is Tok.Num && !next.isDigit && next.value == 100.0) {
                acc = v * 100.0
                pos += 2
                if (tokens.getOrNull(pos) is Tok.Conj) {
                    val sub = readBelow100Words(tokens, pos + 1)
                    if (sub != null) {
                        acc += sub.first
                        pos = sub.second
                    }
                }
                return Triple(acc, pos, false)
            }
        }

        // e.g. "مية" / "ميتين" / "ثلاثمية" (+ optional "و" + below-100)
        if (v >= 100.0 && v < 1000.0) {
            acc = v
            pos += 1
            if (tokens.getOrNull(pos) is Tok.Conj) {
                val sub = readBelow100Words(tokens, pos + 1)
                if (sub != null) {
                    acc += sub.first
                    pos = sub.second
                }
            }
            return Triple(acc, pos, false)
        }

        val sub = readBelow100Words(tokens, pos) ?: return null
        return Triple(sub.first.toDouble(), sub.second, false)
    }

    private fun readBelow100Words(tokens: List<Tok>, startIdx: Int): Pair<Int, Int>? {
        val first = tokens.getOrNull(startIdx) as? Tok.Num ?: return null
        if (first.isDigit) return null
        val v = first.value.toInt()
        if (v in 1..9) {
            val next = tokens.getOrNull(startIdx + 1)
            // MSA teens: "خمسة عشر", "أحد عشر", "اثنا عشر"
            if (next is Tok.Num && !next.isDigit && next.value.toInt() == 10) {
                return (10 + v) to (startIdx + 2)
            }
            // "خمسة وعشرين", "واحد وثلاثين"
            if (next is Tok.Conj) {
                val tenTok = tokens.getOrNull(startIdx + 2) as? Tok.Num
                if (tenTok != null && !tenTok.isDigit && tenTok.value.toInt() in setOf(20, 30, 40, 50, 60, 70, 80, 90)) {
                    return (v + tenTok.value.toInt()) to (startIdx + 3)
                }
            }
            return v to (startIdx + 1)
        }
        if (v in 10..19 || v in setOf(20, 30, 40, 50, 60, 70, 80, 90)) {
            return v to (startIdx + 1)
        }
        return null
    }

    fun extractMentions(text: String): List<ParsedMoneyMention> {
        if (text.isBlank()) return emptyList()
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return emptyList()

        val results = mutableListOf<ParsedMoneyMention>()
        var i = 0
        while (i < tokens.size) {
            val parsed = tryParsePhrase(text, tokens, i)
            if (parsed != null) {
                val (mention, nextIdx) = parsed
                if (mention != null) results.add(mention)
                i = nextIdx
            } else {
                i++
            }
        }
        return results
    }

    fun parseFirstAmountDzd(text: String): Double? {
        val mentions = extractMentions(text)
        return (mentions.firstOrNull { it.isExplicitUnit } ?: mentions.firstOrNull())?.amountDzd
    }

    /**
     * Appends a compact, deterministic centime-to-DZD conversion hint for the LLM prompt
     * when [userPrompt] contains colloquial Algerian centime mentions.
     * Never returns a modified string for plain DZD or non-money prompts.
     */
    fun annotatePromptForModel(userPrompt: String): String {
        val centimeMentions = extractMentions(userPrompt)
            .filter { it.isCentimeBased && it.amountDzd > 0.0 }
            .distinctBy { it.rawText.trim() to it.amountDzd.roundToLong() }
        if (centimeMentions.isEmpty()) return userPrompt
        val hints = centimeMentions.joinToString(" | ") { m ->
            val dzdStr = formatDzdCompact(m.amountDzd)
            val colloquial = AmountConversionEngine.getAlgerianColloquialWords(m.amountDzd)
            "«${m.rawText.trim()}» = $dzdStr ($colloquial)"
        }
        return "$userPrompt\n[تحويل آلي دقيق للسنتيم الجزائري: $hints — استخدم قيمة الدج فقط في الأدوات ولا تكرّر هذا السطر.]"
    }

    fun formatDzdCompact(amountDzd: Double): String {
        val rounded = amountDzd.roundToLong()
        return if (abs(amountDzd - rounded.toDouble()) < 0.005) {
            "${intFormat.get()!!.format(rounded)} دج"
        } else {
            "${decFormat.get()!!.format(amountDzd)} دج"
        }
    }

    private val BARE_DZD_UNIT = Regex("(?<![\\p{L}])(?:د\\.ج|دج|DZD|DA)(?![\\p{L}])", RegexOption.IGNORE_CASE)
    private val NUMERIC_DZD_EXPR = Regex(
        """([-−])?\s*([\d٠-٩][\d٠-٩,٬]*(?:[.,٫][\d٠-٩]+)?)\s*(?:(ألف|آلاف|الف|مليون|ملايين|ملاين|مليار)\s*)?(د\.ج|دج|DZD|DA|دينار(?:اً|ا|ان|ين)?(?:\s+جزائري(?:اً|ا|ان|ين)?)?|دنانير(?:\s+جزائرية)?)(?![\p{L}])""",
        RegexOption.IGNORE_CASE
    )
    private val NUMERIC_CENTIME_EXPR = Regex(
        """([\d٠-٩]{1,3}(?:[ ,٬][\d٠-٩]{3})+|[\d٠-٩]+)(?:[.,٫]([\d٠-٩]+))?\s*(سنتيم(?:ات)?|سونتيم)(?![\p{L}])"""
    )
    private val DZD_WITH_PAREN_EQUIV = Regex(
        """([-−]?\s*[\d٠-٩][\d٠-٩,٬]*(?:[.,٫][\d٠-٩]+)?\s*(?:(?:ألف|آلاف|الف|مليون|ملايين|ملاين|مليار)\s*)?(?:د\.ج|دج|DZD|DA|دينار(?:اً|ا|ان|ين)?(?:\s+جزائري(?:اً|ا|ان|ين)?)?|دنانير(?:\s+جزائرية)?))\s*\(\s*(?:(?:أي|يعني|ما\s+يعادل|حوالي)\s+)*([^()]{2,90}?)\s*\)""",
        RegexOption.IGNORE_CASE
    )
    private val CENTIME_WITH_PAREN_DZD = Regex(
        """((?:[^()،.؟!\n]{1,70}?)\s*(?:سنتيم|سونتيم|فرنك))\s*\(\s*(?:(?:أي|يعني)\s+)*([-−]?\s*[\d٠-٩][\d٠-٩,٬]*(?:[.,٫][\d٠-٩]+)?\s*(?:د\.ج|دج|DZD|DA|دينار(?:اً|ا)?(?:\s+جزائري(?:اً|ا)?)?))\s*\)""",
        RegexOption.IGNORE_CASE
    )

    private fun amountsRoughlyEqual(a: Double, b: Double): Boolean {
        val diff = abs(a - b)
        return diff <= 0.5 || diff <= maxOf(abs(a), abs(b)) * 0.001
    }

    private fun scaleMultiplier(word: String): Double = when (normalizeArabicWord(word)) {
        "الف", "الاف" -> 1_000.0
        "مليون", "ملايين", "ملاين" -> 1_000_000.0
        "مليار" -> 1_000_000_000.0
        else -> 1.0
    }

    private fun colloquialSigned(amountDzd: Double): String {
        val words = AmountConversionEngine.getAlgerianColloquialWords(abs(amountDzd))
        return if (amountDzd < 0.0 && words != "صفر سنتيم") "ناقص $words" else words
    }

    /**
     * Rewrites DZD / raw numeric centime amounts inside a cleaned speech line according to [currencyMode].
     * Deduplicates paired equivalents such as "25,000 دج (زوج ملايين ونص سنتيم)" so TTS never repeats them.
     */
    fun replaceSpokenDzdAmounts(line: String, currencyMode: AiSpokenCurrencyMode): String {
        if (line.isBlank()) return line
        if (currencyMode == AiSpokenCurrencyMode.DINAR) {
            return BARE_DZD_UNIT.replace(line, "دينار جزائري")
        }

        if (currencyMode == AiSpokenCurrencyMode.CENTIME) {
            var s = DZD_WITH_PAREN_EQUIV.replace(line) { m ->
                val left = m.groupValues[1]
                val right = m.groupValues[2]
                val rightHasCentime = extractMentions(right).any { it.isCentimeBased }
                val a = parseFirstAmountDzd(left)
                val b = parseFirstAmountDzd(right)
                val rightHasZeroCentime = right.contains("صفر") && (right.contains("سنتيم") || right.contains("سونتيم"))
                val leftRawNum = NUMERIC_DZD_EXPR.find(left)?.groupValues?.getOrNull(2)?.let(::parseNumericToken)
                if (leftRawNum == 0.0 && rightHasZeroCentime) {
                    "صفر سنتيم"
                } else if (rightHasCentime && a != null && b != null && amountsRoughlyEqual(a, b)) {
                    val sign = if (left.trimStart().startsWith('-') || left.trimStart().startsWith('−')) -1.0 else 1.0
                    colloquialSigned(sign * a)
                } else {
                    m.value
                }
            }
            s = CENTIME_WITH_PAREN_DZD.replace(s) { m ->
                val left = m.groupValues[1]
                val right = m.groupValues[2]
                val a = extractMentions(left).lastOrNull { it.isCentimeBased }
                val b = parseFirstAmountDzd(right)
                if (a != null && b != null && amountsRoughlyEqual(a.amountDzd, b)) {
                    left.substring(0, a.startIndex) + colloquialSigned(b)
                } else {
                    m.value
                }
            }
            s = NUMERIC_DZD_EXPR.replace(s) { m ->
                val isRangeDash = m.groupValues[1].isNotEmpty() &&
                    s.substring(0, m.range.first).trimEnd().lastOrNull()?.isDigit() == true
                val sign = if (m.groupValues[1].isNotEmpty() && !isRangeDash) -1.0 else 1.0
                val rawNum = parseNumericToken(m.groupValues[2]) ?: return@replace m.value
                val mult = m.groupValues[3].takeIf { it.isNotEmpty() }?.let(::scaleMultiplier) ?: 1.0
                val rendered = colloquialSigned(sign * rawNum * mult)
                if (isRangeDash) "${m.groupValues[1]} $rendered" else rendered
            }
            s = NUMERIC_CENTIME_EXPR.replace(s) { m ->
                val fullNum = if (m.groupValues[2].isNotEmpty()) "${m.groupValues[1]}.${m.groupValues[2]}" else m.groupValues[1]
                val centimes = parseNumericToken(fullNum) ?: return@replace m.value
                AmountConversionEngine.getAlgerianColloquialWords(centimes / 100.0)
            }
            return BARE_DZD_UNIT.replace(s, "دينار جزائري")
        }

        // BOTH mode: read dinars alongside Algerian centime equivalent without duplicating existing pairs
        val placeholders = mutableListOf<String>()
        var s = DZD_WITH_PAREN_EQUIV.replace(line) { m ->
            val left = BARE_DZD_UNIT.replace(m.groupValues[1], "دينار جزائري")
            val right = m.groupValues[2]
            val rightHasCentime = extractMentions(right).any { it.isCentimeBased }
            if (rightHasCentime) {
                val token = "\uE000QDP${placeholders.size}\uE001"
                placeholders.add("$left، أي $right")
                token
            } else m.value
        }
        s = CENTIME_WITH_PAREN_DZD.replace(s) { m ->
            val token = "\uE000QDP${placeholders.size}\uE001"
            val right = BARE_DZD_UNIT.replace(m.groupValues[2], "دينار جزائري")
            placeholders.add("${m.groupValues[1]}، أي $right")
            token
        }
        s = NUMERIC_DZD_EXPR.replace(s) { m ->
            val isRangeDash = m.groupValues[1].isNotEmpty() &&
                s.substring(0, m.range.first).trimEnd().lastOrNull()?.isDigit() == true
            val sign = if (m.groupValues[1].isNotEmpty() && !isRangeDash) -1.0 else 1.0
            val numText = m.groupValues[2]
            val scaleWord = m.groupValues[3]
            val rawNum = parseNumericToken(numText) ?: return@replace m.value
            val mult = scaleWord.takeIf { it.isNotEmpty() }?.let(::scaleMultiplier) ?: 1.0
            val totalDzd = sign * rawNum * mult
            val dinarLabel = buildString {
                if (isRangeDash) append(m.groupValues[1]).append(' ')
                else if (sign < 0.0) append("ناقص ")
                append(numText)
                if (scaleWord.isNotEmpty()) append(' ').append(scaleWord)
                append(" دينار جزائري")
            }
            if (totalDzd == 0.0) dinarLabel else "$dinarLabel، أي ${colloquialSigned(totalDzd)}"
        }
        s = BARE_DZD_UNIT.replace(s, "دينار جزائري")
        placeholders.forEachIndexed { idx, value ->
            s = s.replace("\uE000QDP$idx\uE001", value)
        }
        return s
    }

    private fun tryParsePhrase(
        text: String,
        tokens: List<Tok>,
        startIdx: Int
    ): Pair<ParsedMoneyMention?, Int>? {
        val tok0 = tokens[startIdx]
        val canStart = tok0 is Tok.Num ||
            tok0 is Tok.FusedThousands ||
            (tok0 is Tok.Scale && tok0.implicitCount != null) ||
            tok0 is Tok.Fraction
        if (!canStart) return null

        // Skip numbers adjacent to date/time separators (e.g. "2026-12-17", "14:30", "12/05")
        if (tok0 is Tok.Num && tok0.isDigit) {
            // Skip numbers adjacent to date/time separators (e.g. "2026-12-17", "14:30", "12/05")
            val prev = tokens.getOrNull(startIdx - 1)
            val next = tokens.getOrNull(startIdx + 1)
            if (prev is Tok.Sep && prev.ch in "/:" && prev.end == tok0.start) return null
            if (prev is Tok.Sep && prev.ch == '-' && prev.end == tok0.start) {
                val beforePrev = tokens.getOrNull(startIdx - 2)
                if (beforePrev is Tok.Num && beforePrev.isDigit && beforePrev.end == prev.start) return null
            }
            if (next is Tok.Sep && next.ch in "/:-" && next.start == tok0.end) {
                val afterSep = tokens.getOrNull(startIdx + 2)
                if (afterSep is Tok.Num && afterSep.isDigit && afterSep.start == next.end) return null
            }
            // Skip list bullet numbers like "1. " at start of line
            if (next is Tok.Sep && next.ch in ".)" && (tok0.start == 0 || text[tok0.start - 1] == '\n')) {
                return null
            }
        }

        val terms = mutableListOf<Term>()
        var pos = startIdx
        var hasScale = false
        var lastScale = Long.MAX_VALUE
        var sawSinglePureDigit = false
        var firstWasBareAlf = false
        var firstWasArabicWordOnly = true

        // Optional leading fraction + scale (e.g. "نص مليون", "ربع مليون", "نص مليار")
        if (tok0 is Tok.Fraction && !isRubActingAsFour(tokens, startIdx)) {
            val nextScale = tokens.getOrNull(startIdx + 1) as? Tok.Scale ?: return null
            if (nextScale.implicitCount == null || nextScale.factor < 1_000_000L) return null
            val v = tok0.value * nextScale.factor.toDouble()
            terms.add(Term(centimeRaw = v, dzdRaw = v))
            hasScale = true
            lastScale = nextScale.factor
            pos = startIdx + 2
        }

        // Parse primary & chained descending terms
        while (pos < tokens.size) {
            val isChained = terms.isNotEmpty()
            var cursor = pos
            var isMinus = false
            if (isChained) {
                val t = tokens[cursor]
                if (t is Tok.Conj) {
                    cursor++
                    if (tokens.getOrNull(cursor) is Tok.Minus) {
                        isMinus = true
                        cursor++
                    }
                } else if (t is Tok.Minus) {
                    isMinus = true
                    cursor++
                } else {
                    break
                }
            }
            val cur = tokens.getOrNull(cursor) ?: break

            // Trailing fraction after a scaled term: "مليون ونص", "مليون وربع", "مليون غير ربع", "ألف ونص"
            if (isChained && hasScale && cur is Tok.Fraction && !isRubActingAsFour(tokens, cursor)) {
                val delta = (if (isMinus) -1.0 else 1.0) * cur.value * lastScale.toDouble()
                terms.add(Term(centimeRaw = delta, dzdRaw = delta))
                pos = cursor + 1
                break
            }

            if (isMinus) break

            // Fused thousands: "خمستلاف", "عشرتلاف"
            if (cur is Tok.FusedThousands && 1_000L < lastScale) {
                val v = cur.count * 1_000.0
                terms.add(Term(centimeRaw = v, dzdRaw = v))
                hasScale = true
                lastScale = 1_000L
                pos = cursor + 1
                continue
            }

            // Implicit scale: "ألف", "ألفين", "مليون", "مليونين", "مليار", "مليارين"
            if (cur is Tok.Scale && cur.implicitCount != null && cur.factor < lastScale) {
                if (!isChained && cur.factor == 1_000L && cur.implicitCount == 1L) {
                    firstWasBareAlf = true
                }
                val v = cur.implicitCount * cur.factor.toDouble()
                terms.add(Term(centimeRaw = v, dzdRaw = v))
                hasScale = true
                lastScale = cur.factor
                pos = cursor + 1
                continue
            }

            // Number (+ optional scale)
            val numRead = readNumber(tokens, cursor) ?: break
            val (numVal, afterNum, isPureDigit) = numRead
            if (!isChained && isPureDigit) firstWasArabicWordOnly = false

            val nextTok = tokens.getOrNull(afterNum)
            if (nextTok is Tok.Scale && nextTok.factor < lastScale) {
                val v = numVal * nextTok.factor.toDouble()
                terms.add(Term(centimeRaw = v, dzdRaw = v))
                hasScale = true
                lastScale = nextTok.factor
                pos = afterNum + 1
                continue
            }

            // Unscaled term
            if (!isChained) {
                terms.add(Term(centimeRaw = numVal, dzdRaw = numVal))
                sawSinglePureDigit = isPureDigit
                pos = afterNum
                break
            } else {
                // Guard against consuming a trailing count unrelated to money (e.g. "مليون و 3 أيام", "50 ألف و 2 خبز")
                val afterTrailing = tokens.getOrNull(afterNum)
                if (afterTrailing is Tok.CurrencyUnit && afterTrailing.kind == UnitKind.FOREIGN) break
                val followedByCentime = afterTrailing is Tok.CurrencyUnit && afterTrailing.kind == UnitKind.CENTIME
                val followedByDzd = afterTrailing is Tok.CurrencyUnit && afterTrailing.kind == UnitKind.DZD
                if (!followedByCentime && !followedByDzd) {
                    if (lastScale >= 1_000_000L && numVal < 10.0) break
                    if (lastScale == 1_000L && numVal < 50.0) break
                }
                val centimeMultiplier = when {
                    followedByCentime || numVal >= 1_000.0 -> 1.0
                    lastScale == 1_000_000_000L -> 1_000_000.0 // "مليار وميتين" -> +200M centimes
                    lastScale == 1_000_000L -> 1_000.0 // "مليون وميتين" -> +200k centimes
                    else -> 1.0 // "ألف وخمسمية" -> +500 centimes
                }
                terms.add(Term(centimeRaw = numVal * centimeMultiplier, dzdRaw = numVal))
                pos = afterNum
                break
            }
        }

        if (terms.isEmpty()) return null

        // Optional currency unit immediately following
        var unitKind: UnitKind? = null
        val maybeUnit = tokens.getOrNull(pos) as? Tok.CurrencyUnit
        if (maybeUnit != null) {
            unitKind = maybeUnit.kind
            pos++
            if (unitKind == UnitKind.DZD) {
                val adj = tokens.getOrNull(pos) as? Tok.Word
                if (adj != null && adj.norm in DZD_ADJECTIVES) pos++
            }
        }

        // Exclude foreign / Moroccan / Tunisian currencies and percentages
        if (unitKind == UnitKind.FOREIGN) {
            return null to pos
        }

        val totalCentimeRaw = terms.sumOf { it.centimeRaw }
        val totalDzdRaw = terms.sumOf { it.dzdRaw }
        if (totalCentimeRaw <= 0.0 && totalDzdRaw <= 0.0) return null

        // Guard idioms like "ألف مبروك" / "ألف شكر" when there is no explicit currency unit
        if (firstWasBareAlf && terms.size == 1 && unitKind == null) {
            val nextWord = (tokens.getOrNull(pos) as? Tok.Word)?.norm
            if (nextWord != null && nextWord in NON_MONEY_AFTER_ALF) return null to pos
        }

        // Guard years like "2026" or "ألفين وستة وعشرين" when there is no explicit currency unit
        if (unitKind == null) {
            val prevWord = (tokens.getOrNull(startIdx - 1) as? Tok.Word)?.norm
            if (sawSinglePureDigit && totalDzdRaw in 2020.0..2035.0) return null to pos
            if (prevWord != null && prevWord in YEAR_PREFIX_WORDS && (totalDzdRaw in 1990.0..2099.0 || totalDzdRaw in 1.0..31.0)) {
                return null to pos
            }
            if (!sawSinglePureDigit && hasScale && lastScale == 1_000L && totalCentimeRaw in 2020.0..2035.0 &&
                (prevWord == null || prevWord in YEAR_PREFIX_WORDS || prevWord == "في" || prevWord == "من")
            ) {
                return null to pos
            }
        }

        // Bare Arabic words without scale or currency unit (e.g. "زوج خبزات", "ثلاثة نصائح") are NOT money
        if (unitKind == null && !hasScale && firstWasArabicWordOnly) {
            return null to pos
        }

        val (amountDzd, isExplicit, isCentimeBased) = when (unitKind) {
            UnitKind.DZD -> Triple(totalDzdRaw, true, false)
            UnitKind.CENTIME -> Triple(totalCentimeRaw / 100.0, true, true)
            UnitKind.DORO -> Triple(totalCentimeRaw * 0.05, true, true)
            null -> {
                if (hasScale) Triple(totalCentimeRaw / 100.0, true, true)
                else Triple(totalDzdRaw, false, false)
            }
            UnitKind.FOREIGN -> return null to pos
        }

        if (!amountDzd.isFinite() || amountDzd <= 0.0) return null to pos

        val rawStart = tokens[startIdx].start
        val rawEnd = tokens[pos - 1].end
        return ParsedMoneyMention(
            rawText = text.substring(rawStart, rawEnd),
            amountDzd = amountDzd,
            isExplicitUnit = isExplicit,
            isCentimeBased = isCentimeBased,
            startIndex = rawStart,
            endIndex = rawEnd
        ) to pos
    }
}
