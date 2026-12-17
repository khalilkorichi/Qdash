package com.qdash.core.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

object FormatterUtils {
    @Volatile var hideDecimals: Boolean = true
    @Volatile var useWesternNumerals: Boolean = true
    @Volatile var useAlgerianMonths: Boolean = true

    val algerianMonths = arrayOf(
        "جانفي", "فيفري", "مارس", "أفريل", "ماي", "جوان",
        "جويلية", "أوت", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    val standardArabicMonths = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private val algerianMonthsList: List<String> = algerianMonths.toList()
    private val standardArabicMonthsList: List<String> = standardArabicMonths.toList()

    private val dzdPrefixes = setOf("DZD", "DA", "دج", "د.ج")
    private val fileSizeUnits = arrayOf("ب", "ك.ب", "م.ب", "ج.ب", "ت.ب")
    private val log1024 = log10(1024.0)

    private val decimalFormatWithDecimals = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    }
    private val decimalFormatWithoutDecimals = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
    }
    private val decimalFormatFileSize = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.#", DecimalFormatSymbols(Locale.US))
    }
    private val decimalFormatTwoOpt = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
    }
    private val threadCalendar = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    internal fun borrowCalendar(): Calendar {
        val cal = threadCalendar.get()!!
        val defaultTz = TimeZone.getDefault()
        if (cal.timeZone.id != defaultTz.id) {
            cal.timeZone = defaultTz
        }
        return cal
    }

    fun getMonthName(monthIndex: Int, algerian: Boolean = useAlgerianMonths): String {
        val idx = monthIndex.coerceIn(0, 11)
        return if (algerian) algerianMonths[idx] else standardArabicMonths[idx]
    }

    fun getMonthNames(algerian: Boolean = useAlgerianMonths): Array<String> {
        return if (algerian) algerianMonths else standardArabicMonths
    }

    fun getMonthNamesList(algerian: Boolean = useAlgerianMonths): List<String> {
        return if (algerian) algerianMonthsList else standardArabicMonthsList
    }

    fun convertNumerals(input: String, useWestern: Boolean = useWesternNumerals): String {
        val len = input.length
        if (len == 0) return input

        if (useWestern) {
            var firstToConvert = -1
            for (i in 0 until len) {
                val c = input[i]
                if ((c in '٠'..'٩') || c == '٫' || c == '٬') {
                    firstToConvert = i
                    break
                }
            }
            if (firstToConvert < 0) return input

            val chars = input.toCharArray()
            for (i in firstToConvert until len) {
                chars[i] = when (val c = chars[i]) {
                    in '٠'..'٩' -> ('0'.code + (c.code - '٠'.code)).toChar()
                    '٫' -> '.'
                    '٬' -> ','
                    else -> c
                }
            }
            return String(chars)
        } else {
            var firstToConvert = -1
            for (i in 0 until len) {
                val c = input[i]
                if ((c in '0'..'9') || c == '.' || c == ',') {
                    firstToConvert = i
                    break
                }
            }
            if (firstToConvert < 0) return input

            val chars = input.toCharArray()
            for (i in firstToConvert until len) {
                chars[i] = when (val c = chars[i]) {
                    in '0'..'9' -> ('٠'.code + (c.code - '0'.code)).toChar()
                    '.' -> '٫'
                    ',' -> '٬'
                    else -> c
                }
            }
            return String(chars)
        }
    }

    fun currencySymbol(currencyCode: String): String {
        if (currencyCode === "DZD" || currencyCode == "DZD" || currencyCode.isEmpty()) return "دج"
        val normalized = currencyCode.trim().uppercase(Locale.US)
        return when (normalized) {
            "DZD", "DA", "دج", "د.ج", "" -> "دج"
            "EUR" -> "€"
            "USD" -> "$"
            "GBP" -> "£"
            "CAD" -> "CA$"
            "SAR" -> "ر.س"
            "AED" -> "د.إ"
            "TND" -> "د.ت"
            else -> normalized
        }
    }

    fun formatInteger(value: Long): String = decimalFormatWithoutDecimals.get()!!.format(value)

    fun formatGroupedInteger(value: Double): String = decimalFormatWithoutDecimals.get()!!.format(value)

    fun formatDecimalTwo(value: Double): String = decimalFormatWithDecimals.get()!!.format(value)

    fun formatDecimalUpToTwo(value: Double): String = decimalFormatTwoOpt.get()!!.format(value)

    fun formatCurrency(amount: Double, prefix: String = "", currencyCode: String = "DZD"): String {
        val format = if (hideDecimals) decimalFormatWithoutDecimals.get()!! else decimalFormatWithDecimals.get()!!
        val formattedNumber = format.format(amount)
        val unit = currencySymbol(currencyCode)
        val safePrefix = if (prefix.isEmpty()) {
            ""
        } else if (prefix.trim().uppercase(Locale.US) in dzdPrefixes) {
            ""
        } else {
            prefix
        }
        val result = if (safePrefix.isNotEmpty()) "\u200E$safePrefix$formattedNumber $unit" else "$formattedNumber $unit"
        return convertNumerals(result)
    }

    fun formatSignedPercent(percent: Int, showPlus: Boolean = true): String {
        val sign = when {
            percent < 0 -> "-"
            showPlus -> "+"
            else -> ""
        }
        return convertNumerals("\u200E$sign${abs(percent)}%")
    }

    fun formatColloquialAlgerian(amount: Double): String? {
        val absAmount = abs(amount)
        if (absAmount < 1.0) return null
        val words = AmountConversionEngine.getAlgerianColloquialWords(absAmount)
        return if (amount < 0) "ناقص $words" else words
    }

    fun formatDate(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val monthStr = getMonthName(cal.get(Calendar.MONTH))
        val year = cal.get(Calendar.YEAR)
        return convertNumerals("$day $monthStr $year")
    }

    fun formatShortDate(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val monthStr = getMonthName(cal.get(Calendar.MONTH))
        return convertNumerals("$day $monthStr")
    }

    fun formatDateToMonthYear(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val monthStr = getMonthName(cal.get(Calendar.MONTH))
        val year = cal.get(Calendar.YEAR)
        return convertNumerals("$monthStr $year")
    }

    fun formatTimeRaw(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return buildString(5) {
            if (hour < 10) append('0')
            append(hour)
            append(':')
            if (minute < 10) append('0')
            append(minute)
        }
    }

    /**
     * Formats epoch milliseconds as local-timezone time string (HH:mm).
     * Only call this when occurredAt is non-null — never fabricate times for legacy records.
     */
    fun formatTime(timestamp: Long): String = convertNumerals(formatTimeRaw(timestamp))

    /**
     * Formats epoch milliseconds as full date+time string (e.g. "16 يوليو 2026 — 14:35").
     * Only call this when occurredAt is non-null.
     */
    fun formatDateTime(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val monthStr = getMonthName(cal.get(Calendar.MONTH))
        val year = cal.get(Calendar.YEAR)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val raw = buildString(28) {
            append(day).append(' ').append(monthStr).append(' ').append(year).append(" — ")
            if (hour < 10) append('0')
            append(hour).append(':')
            if (minute < 10) append('0')
            append(minute)
        }
        return convertNumerals(raw)
    }

    fun formatSlashDate(timestamp: Long): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = cal.get(Calendar.MONTH) + 1
        val year = cal.get(Calendar.YEAR)
        val raw = buildString(10) {
            if (day < 10) append('0')
            append(day).append('/')
            if (month < 10) append('0')
            append(month).append('/').append(year)
        }
        return convertNumerals(raw)
    }

    fun formatIsoDateTime(timestamp: Long, separator: Char = '/'): String {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return buildString(16) {
            append(year).append(separator)
            if (month < 10) append('0')
            append(month).append(separator)
            if (day < 10) append('0')
            append(day).append(' ')
            if (hour < 10) append('0')
            append(hour).append(':')
            if (minute < 10) append('0')
            append(minute)
        }
    }

    fun isSameDay(t1: Long, t2: Long): Boolean {
        val cal = borrowCalendar()
        cal.timeInMillis = t1
        val y1 = cal.get(Calendar.YEAR)
        val d1 = cal.get(Calendar.DAY_OF_YEAR)
        cal.timeInMillis = t2
        return y1 == cal.get(Calendar.YEAR) && d1 == cal.get(Calendar.DAY_OF_YEAR)
    }

    fun startOfDay(timestamp: Long): Long {
        val cal = borrowCalendar()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun currentYearMonth(): Pair<Int, Int> {
        val cal = borrowCalendar()
        cal.timeInMillis = System.currentTimeMillis()
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun monthBounds(year: Int, month: Int): Pair<Long, Long> {
        val cal = borrowCalendar()
        cal.clear()
        cal.set(year, month, 1, 0, 0, 0)
        val start = cal.timeInMillis
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return start to cal.timeInMillis
    }

    fun yearBounds(year: Int): Pair<Long, Long> {
        val cal = borrowCalendar()
        cal.clear()
        cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
        val start = cal.timeInMillis
        cal.set(Calendar.MONTH, Calendar.DECEMBER)
        cal.set(Calendar.DAY_OF_MONTH, 31)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return start to cal.timeInMillis
    }

    fun formatFileSize(size: Long): String {
        if (size <= 0) return convertNumerals("0 ب")
        val digitGroups = (log10(size.toDouble()) / log1024)
            .toInt()
            .coerceIn(0, fileSizeUnits.lastIndex)
        val num = size / 1024.0.pow(digitGroups.toDouble())
        val formatted = decimalFormatFileSize.get()!!.format(num)
        return convertNumerals("$formatted ${fileSizeUnits[digitGroups]}")
    }

    fun normalizeAmount(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (i in input.indices) {
            when (val c = input[i]) {
                in '٠'..'٩' -> sb.append(('0'.code + (c.code - '٠'.code)).toChar())
                '٫' -> sb.append('.')
                '٬', ',', ' ' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString().trim()
    }
}
