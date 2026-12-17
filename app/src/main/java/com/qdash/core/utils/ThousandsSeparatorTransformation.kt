package com.qdash.core.utils

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Formats integer parts of numeric input with ASCII comma thousands separators
 * without allocating [java.text.DecimalFormat] instances on each keystroke or
 * cursor-mapping callback. Implements value equality so unremembered call sites
 * remain stable during Jetpack Compose recomposition.
 */
@Immutable
class ThousandsSeparatorTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val originalText = text.text
        if (originalText.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val dotIndex = originalText.indexOf('.')
        val integerPart = if (dotIndex >= 0) originalText.substring(0, dotIndex) else originalText
        val decimalSuffix = if (dotIndex >= 0) {
            val secondDot = originalText.indexOf('.', dotIndex + 1)
            if (secondDot >= 0) originalText.substring(dotIndex, secondDot) else originalText.substring(dotIndex)
        } else {
            ""
        }

        val longVal = integerPart.toLongOrNull()
        val formattedInteger = if (longVal != null) {
            FormatterUtils.formatInteger(longVal)
        } else {
            integerPart
        }

        val transformedString = if (decimalSuffix.isEmpty()) {
            formattedInteger
        } else {
            buildString(formattedInteger.length + decimalSuffix.length) {
                append(formattedInteger)
                append(decimalSuffix)
            }
        }

        val origLen = originalText.length
        val transLen = transformedString.length
        val origToTrans = IntArray(origLen + 1)
        val transToOrig = IntArray(transLen + 1)

        // Map integer region (handling possible leading zeros stripped by Long parsing).
        val leadingZeros = if (longVal != null) {
            val signOffset = if (integerPart.startsWith('-') || integerPart.startsWith('+')) 1 else 0
            var zeros = 0
            while (signOffset + zeros < integerPart.length - 1 && integerPart[signOffset + zeros] == '0') {
                zeros++
            }
            zeros
        } else {
            0
        }

        var oIdx = 0
        var tIdx = 0
        val intLen = integerPart.length
        val fmtIntLen = formattedInteger.length
        if (longVal != null && integerPart.startsWith('-') && tIdx < fmtIntLen && formattedInteger[tIdx] == '-') {
            origToTrans[0] = 0
            transToOrig[0] = 0
            oIdx = 1
            tIdx = 1
        }
        repeat(leadingZeros) {
            if (oIdx < intLen) {
                origToTrans[oIdx] = tIdx
                oIdx++
            }
        }
        while (oIdx < intLen && tIdx < fmtIntLen) {
            if (formattedInteger[tIdx] == ',') {
                transToOrig[tIdx] = oIdx
                tIdx++
            } else {
                origToTrans[oIdx] = tIdx
                transToOrig[tIdx] = oIdx
                oIdx++
                tIdx++
            }
        }
        while (oIdx < intLen) {
            origToTrans[oIdx] = tIdx
            oIdx++
        }
        while (tIdx < fmtIntLen) {
            transToOrig[tIdx] = intLen
            tIdx++
        }

        // Map decimal suffix 1:1.
        for (i in decimalSuffix.indices) {
            val oi = intLen + i
            val ti = fmtIntLen + i
            if (oi < origLen) origToTrans[oi] = ti
            if (ti < transLen) transToOrig[ti] = oi.coerceAtMost(origLen)
        }
        for (i in (intLen + decimalSuffix.length) until origLen) {
            origToTrans[i] = transLen
        }
        origToTrans[origLen] = transLen
        transToOrig[transLen] = (intLen + decimalSuffix.length).coerceAtMost(origLen)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, origLen)]

            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, transLen)]
        }

        return TransformedText(
            text = AnnotatedString(transformedString),
            offsetMapping = offsetMapping
        )
    }

    override fun equals(other: Any?): Boolean = other is ThousandsSeparatorTransformation

    override fun hashCode(): Int = javaClass.hashCode()
}
