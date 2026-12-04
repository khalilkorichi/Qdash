package com.qdash.presentation.transactions

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatEditableAmountTest {

    @Test
    fun formatEditableAmount_preservesLeadingZeroDecimals() {
        assertEquals("100.05", formatEditableAmount(100.05))
        assertEquals("10.01", formatEditableAmount(10.01))
        assertEquals("0.05", formatEditableAmount(0.05))
    }

    @Test
    fun formatEditableAmount_stripsTrailingZeroForWholeNumbers() {
        assertEquals("100", formatEditableAmount(100.0))
        assertEquals("0", formatEditableAmount(0.0))
        assertEquals("15000000", formatEditableAmount(15_000_000.0))
    }
}
