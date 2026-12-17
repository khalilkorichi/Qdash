package com.qdash.core.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Unified Single Source of Truth for Number-to-Words (Tafqeet) and Postal Amount Formatting.
 * Centrally located in core/utils for reuse across:
 *  1. Document Simulator / Postal Profiles
 *  2. Add Transaction Screen
 *  3. Currency Exchange Converter
 */
object AmountConversionEngine {

    /**
     * Parses flexible user amount strings supporting Western & Eastern Arabic digits,
     * postal format ("20.000,00"), French decimal comma ("5000,50"), and standard ("5000.50").
     */
    fun parseFlexibleAmount(raw: String): Double? {
        if (raw.isBlank()) return null
        val western = FormatterUtils.convertNumerals(raw, useWestern = true)
            .replace(" ", "")
            .replace("\u00A0", "")
            .trim()
        if (western.isEmpty()) return null

        val normalized = when {
            western.contains('.') && western.contains(',') -> {
                if (western.lastIndexOf(',') > western.lastIndexOf('.')) {
                    // Postal/European: 20.000,50 -> 20000.50
                    western.replace(".", "").replace(',', '.')
                } else {
                    // US: 20,000.50 -> 20000.50
                    western.replace(",", "")
                }
            }
            western.contains(',') -> {
                val parts = western.split(',')
                // Single comma with 1-2 trailing digits = decimal separator (e.g. "5000,00" or "12,5")
                if (parts.size == 2 && parts[1].length in 1..2) {
                    "${parts[0]}.${parts[1]}"
                } else {
                    western.replace(",", "")
                }
            }
            else -> western
        }
        return normalized.toDoubleOrNull()
    }

    private val postalAmountFormatter = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat {
            val symbols = DecimalFormatSymbols(Locale.US).apply {
                groupingSeparator = '.'
                decimalSeparator = ','
            }
            return DecimalFormat("#,##0.00", symbols)
        }
    }

    /**
     * Format number to standard Algerian post layout (e.g. 20000 -> "20.000,00")
     */
    fun formatAmountToPostal(amount: Double): String = postalAmountFormatter.get()!!.format(amount)

    /**
     * Convert Dinar amount to official written Arabic words (Tafqeet)
     */
    /**
     * Convert Dinar amount to written Arabic words in Centimes (default) or official Dinars.
     */
    fun convertToArabicWords(amount: Double, preferCentimes: Boolean = true): String {
        if (preferCentimes) {
            return getAlgerianColloquialWords(amount)
        }

        val dinars = amount.toLong()
        val centimes = ((amount - dinars) * 100 + 0.5).toInt()

        if (dinars == 0L && centimes == 0) {
            return "صفر دينار جزائري"
        }

        val dinarPart = if (dinars > 0) {
            var words = convertNumberToWords(dinars)
            if (words.endsWith("مائتان")) {
                words = words.substring(0, words.length - 1)
            } else if (words.endsWith("ألفان")) {
                words = words.substring(0, words.length - 1)
            } else if (words.endsWith("مليونان")) {
                words = words.substring(0, words.length - 1)
            } else if (words.endsWith("ملياران")) {
                words = words.substring(0, words.length - 1)
            }
            
            val mod100 = dinars % 100L
            val suffix = when {
                dinars == 2L -> "ديناران جزائريان"
                dinars in 3L..10L -> "دنانير جزائرية"
                mod100 in 11L..99L -> "ديناراً جزائرياً"
                else -> "دينار جزائري"
            }
            if (dinars == 2L) suffix else "$words $suffix"
        } else ""

        val centimePart = if (centimes > 0) {
            "${convertNumberToWords(centimes.toLong())} سنتيم"
        } else ""

        return when {
            dinarPart.isNotEmpty() && centimePart.isNotEmpty() -> "$dinarPart و $centimePart"
            dinarPart.isNotEmpty() -> dinarPart
            else -> centimePart
        }
    }

    /**
     * Convert Centimes amount (Long) directly to official written Arabic words by converting to Dinars (/100) with 100% precision.
     */
    fun convertCentimesToArabicWords(amountInCentimes: Long): String {
        val dinars = amountInCentimes / 100
        val remainingCentimes = amountInCentimes % 100
        return if (remainingCentimes == 0L) {
            convertToArabicWords(dinars.toDouble(), preferCentimes = false)
        } else {
            val doubleDinars = amountInCentimes.toDouble() / 100.0
            convertToArabicWords(doubleDinars, preferCentimes = false)
        }
    }

    /**
     * Convert Centimes amount (Long) directly to Algerian colloquial words.
     */
    fun convertCentimesToColloquialWords(amountInCentimes: Long): String {
        val dinars = amountInCentimes / 100.0
        return getAlgerianColloquialWords(dinars)
    }

    /**
     * Map Dinar amount to Algerian colloquial equivalent representation in Centimes (100% Arabic letters).
     * Covers every positive value smoothly from fractional centimes up to billions of centimes
     * while preserving exact QDash phrasing (e.g. 50 -> "خمس لاف سنتيم", 15000 -> "مليون ونص سنتيم",
     * 12500 -> "مليون وميتين وخمسين ألف سنتيم", 10000000 -> "مليار سنتيم").
     */
    fun getAlgerianColloquialWords(amount: Double): String {
        if (!amount.isFinite()) return "صفر سنتيم"
        val totalCentimes = kotlin.math.round(amount * 100.0).toLong()
        if (totalCentimes <= 0L) return "صفر سنتيم"
        return "${formatAlgerianCentimesBody(totalCentimes)} سنتيم"
    }

    private fun formatAlgerianCentimesBody(centimes: Long): String {
        if (centimes <= 0L) return "صفر"
        if (centimes >= 1_000_000_000L) {
            val billions = centimes / 1_000_000_000L
            val remainder = centimes % 1_000_000_000L
            val billionWord = when {
                billions == 1L -> "مليار"
                billions == 2L -> "زوج ملاير"
                billions in 3L..10L -> "${algerianThousandConstruct[billions.toInt()]} ملاير"
                billions < 1_000L -> "${algerianBelow1000(billions.toInt())} مليار"
                else -> "${formatAlgerianCentimesBody(billions)} مليار"
            }
            return when {
                remainder == 0L -> billionWord
                billions in 1L..99L && remainder == 500_000_000L -> "$billionWord ونص"
                else -> "$billionWord و${formatAlgerianCentimesBody(remainder)}"
            }
        }
        if (centimes >= 1_000_000L) {
            val millions = centimes / 1_000_000L
            val remainder = centimes % 1_000_000L
            val millionWord = when {
                millions == 1L -> "مليون"
                millions == 2L -> "زوج ملايين"
                millions in 3L..10L -> "${algerianMillionConstruct[millions.toInt()]} ملايين"
                else -> "${algerianBelow1000(millions.toInt())} مليون"
            }
            return when {
                remainder == 0L -> millionWord
                millions in 1L..99L && remainder == 500_000L -> "$millionWord ونص"
                else -> "$millionWord و${formatAlgerianCentimesBody(remainder)}"
            }
        }
        if (centimes >= 1_000L) {
            val thousands = (centimes / 1_000L).toInt()
            val remainder = (centimes % 1_000L).toInt()
            val thousandWord = when (thousands) {
                1 -> "ألف"
                2 -> "ألفين"
                in 3..10 -> "${algerianThousandConstruct[thousands]} لاف"
                else -> "${algerianBelow1000(thousands)} ألف"
            }
            return if (remainder == 0) thousandWord else "$thousandWord و${algerianBelow1000(remainder)}"
        }
        return algerianBelow1000(centimes.toInt())
    }

    private fun algerianBelow1000(number: Int): String {
        val n = number.coerceIn(0, 999)
        if (n == 0) return ""
        val hundred = n / 100
        val rem = n % 100
        val hundredWord = algerianHundreds[hundred]
        val remWord = when {
            rem == 0 -> ""
            rem < 10 -> algerianUnits[rem]
            rem < 20 -> algerianTeens[rem - 10]
            else -> {
                val unit = rem % 10
                val ten = rem / 10
                if (unit == 0) algerianTens[ten] else "${algerianUnits[unit]} و${algerianTens[ten]}"
            }
        }
        return when {
            hundredWord.isNotEmpty() && remWord.isNotEmpty() -> "$hundredWord و$remWord"
            hundredWord.isNotEmpty() -> hundredWord
            else -> remWord
        }
    }

    private val algerianUnits = arrayOf("", "واحد", "زوج", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
    private val algerianThousandConstruct = arrayOf("", "", "", "ثلاث", "أربع", "خمس", "ست", "سبع", "ثمان", "تسع", "عشر")
    private val algerianMillionConstruct = arrayOf("", "", "", "ثلاثة", "أربعة", "خمس", "ست", "سبع", "ثمان", "تسع", "عشر")
    private val algerianTeens = arrayOf("عشرة", "حداش", "ثناش", "ثلطاش", "ربعطاش", "خمسطاش", "سطاش", "سبعطاش", "ثمنطاش", "تسعطاش")
    private val algerianTens = arrayOf("", "عشرة", "عشرين", "ثلاثين", "أربعين", "خمسين", "ستين", "سبعين", "ثمانين", "تسعين")
    private val algerianHundreds = arrayOf("", "مية", "ميتين", "ثلاث مية", "أربع مية", "خمس مية", "ست مية", "سبع مية", "ثمان مية", "تسع مية")

    private val units = arrayOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
    private val tens = arrayOf("", "عشرة", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
    private val hundreds = arrayOf("", "مائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة", "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة")

    private fun convertNumberToWords(number: Long): String {
        if (number == 0L) return ""
        
        if (number < 10) return units[number.toInt()]
        if (number < 20) {
            return when (number) {
                10L -> "عشرة"
                11L -> "أحد عشر"
                12L -> "اثنا عشر"
                else -> "${units[(number % 10).toInt()]} عشر"
            }
        }
        if (number < 100) {
            val tenIndex = (number / 10).toInt()
            val unitValue = (number % 10).toInt()
            return if (unitValue == 0) tens[tenIndex] else "${units[unitValue]} و ${tens[tenIndex]}"
        }
        if (number < 1000) {
            val hundredIndex = (number / 100).toInt()
            val remainder = number % 100
            val hundredWord = hundreds[hundredIndex]
            return if (remainder == 0L) hundredWord else "$hundredWord و ${convertNumberToWords(remainder)}"
        }
        if (number < 1000000) {
            val thousands = number / 1000
            val remainder = number % 1000
            val thousandWord = when {
                thousands == 1L -> "ألف"
                thousands == 2L -> "ألفان"
                thousands in 3..10 -> "${convertNumberToWords(thousands)} آلاف"
                else -> {
                    var tw = convertNumberToWords(thousands)
                    if (tw.endsWith("مائتان")) {
                        tw = tw.substring(0, tw.length - 1)
                    }
                    "$tw ألف"
                }
            }
            return if (remainder == 0L) thousandWord else "$thousandWord و ${convertNumberToWords(remainder)}"
        }
        if (number < 1000000000L) {
            val millions = number / 1000000
            val remainder = number % 1000000
            val millionWord = when {
                millions == 1L -> "مليون"
                millions == 2L -> "مليونان"
                millions in 3..10 -> "${convertNumberToWords(millions)} ملايين"
                else -> "${convertNumberToWords(millions)} مليون"
            }
            return if (remainder == 0L) millionWord else "$millionWord و ${convertNumberToWords(remainder)}"
        }
        
        val billions = number / 1000000000L
        val remainder = number % 1000000000L
        val billionWord = when {
            billions == 1L -> "مليار"
            billions == 2L -> "ملياران"
            billions in 3..10 -> "${convertNumberToWords(billions)} مليارات"
            else -> "${convertNumberToWords(billions)} مليار"
        }
        return if (remainder == 0L) billionWord else "$billionWord و ${convertNumberToWords(remainder)}"
    }

    /**
     * Converts a Dinar amount to official Algerian postal French words (e.g. 5200.0 -> "Cinq mille deux cents dinars").
     */
    fun convertToFrenchWords(amount: Double): String {
        val safeAmount = if (amount.isFinite() && amount > 0.0) amount else 0.0
        val totalCentimes = kotlin.math.round(safeAmount * 100.0).toLong()
        val dinars = totalCentimes / 100L
        val centimes = (totalCentimes % 100L).toInt()

        if (dinars == 0L && centimes == 0) {
            return "Zéro dinar"
        }

        val dinarPart = if (dinars > 0L) {
            val words = convertFrenchNumber(dinars)
            val currencyUnit = when {
                dinars == 1L -> "dinar"
                dinars >= 1_000_000L && dinars % 1_000_000L == 0L -> "de dinars"
                else -> "dinars"
            }
            "$words $currencyUnit"
        } else ""

        val centimePart = if (centimes > 0) {
            val words = convertFrenchBelow100(centimes, allowFinalPluralS = true)
            val unit = if (centimes == 1) "centime" else "centimes"
            "$words $unit"
        } else ""

        val combined = when {
            dinarPart.isNotEmpty() && centimePart.isNotEmpty() -> "$dinarPart et $centimePart"
            dinarPart.isNotEmpty() -> dinarPart
            else -> centimePart
        }

        return combined.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.FRENCH) else ch.toString()
        }
    }

    private val frenchUnits = arrayOf(
        "", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
        "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize",
        "dix-sept", "dix-huit", "dix-neuf"
    )
    private val frenchTens = arrayOf(
        "", "dix", "vingt", "trente", "quarante", "cinquante", "soixante"
    )

    private fun convertFrenchNumber(number: Long): String {
        if (number == 0L) return "zéro"

        val parts = mutableListOf<String>()
        val billions = number / 1_000_000_000L
        val millions = (number % 1_000_000_000L) / 1_000_000L
        val thousands = (number % 1_000_000L) / 1_000L
        val remainder = (number % 1_000L).toInt()

        if (billions > 0L) {
            parts.add(
                when {
                    billions == 1L -> "un milliard"
                    billions < 1_000L -> "${convertFrenchBelow1000(billions.toInt(), allowFinalPluralS = true)} milliards"
                    else -> "${convertFrenchNumber(billions)} milliards"
                }
            )
        }
        if (millions > 0L) {
            parts.add(
                if (millions == 1L) "un million"
                else "${convertFrenchBelow1000(millions.toInt(), allowFinalPluralS = true)} millions"
            )
        }
        if (thousands > 0L) {
            parts.add(
                if (thousands == 1L) "mille"
                else "${convertFrenchBelow1000(thousands.toInt(), allowFinalPluralS = false)} mille"
            )
        }
        if (remainder > 0) {
            parts.add(convertFrenchBelow1000(remainder, allowFinalPluralS = true))
        }

        return parts.joinToString(" ")
    }

    private fun convertFrenchBelow1000(number: Int, allowFinalPluralS: Boolean): String {
        val hundreds = number / 100
        val remainder = number % 100
        if (hundreds == 0) {
            return convertFrenchBelow100(remainder, allowFinalPluralS)
        }
        val hundredBase = if (hundreds == 1) {
            "cent"
        } else {
            val pluralS = if (remainder == 0 && allowFinalPluralS) "s" else ""
            "${frenchUnits[hundreds]} cent$pluralS"
        }
        return if (remainder == 0) {
            hundredBase
        } else {
            "$hundredBase ${convertFrenchBelow100(remainder, allowFinalPluralS)}"
        }
    }

    private fun convertFrenchBelow100(number: Int, allowFinalPluralS: Boolean): String {
        if (number <= 0) return ""
        if (number < 20) return frenchUnits[number]

        if (number < 70) {
            val ten = number / 10
            val unit = number % 10
            return when (unit) {
                0 -> frenchTens[ten]
                1 -> "${frenchTens[ten]} et un"
                else -> "${frenchTens[ten]}-${frenchUnits[unit]}"
            }
        }
        if (number < 80) {
            val sub = number - 60
            return if (sub == 11) "soixante et onze" else "soixante-${frenchUnits[sub]}"
        }
        val sub = number - 80
        return if (sub == 0) {
            if (allowFinalPluralS) "quatre-vingts" else "quatre-vingt"
        } else {
            "quatre-vingt-${frenchUnits[sub]}"
        }
    }
}
