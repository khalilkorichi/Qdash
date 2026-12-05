package com.qdash.presentation.transactions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarPopoverPlacementTest {

    @Test
    fun `center column centers both capsule and caret below day cell`() {
        val gridWidth = 300f
        val placement = computeCalendarPopoverPlacement(
            gridWidthDp = gridWidth,
            rowsCount = 5,
            selectedRow = 2,
            selectedCol = 3
        )

        val expectedCellCenter = (gridWidth / 7f) * 3.5f
        assertFalse(placement.placeAbove)
        assertEquals(expectedCellCenter - CALENDAR_POPOVER_CAPSULE_WIDTH_DP / 2f, placement.capsuleStartDp, 0.01f)
        assertEquals(CALENDAR_POPOVER_CAPSULE_WIDTH_DP / 2f, placement.caretTipFromCapsuleStartDp, 0.01f)
        assertEquals(expectedCellCenter, placement.capsuleStartDp + placement.caretTipFromCapsuleStartDp, 0.01f)
    }

    @Test
    fun `far start edge column clamps capsule flush with start edge and points caret at day center`() {
        val gridWidth = 300f
        val placement = computeCalendarPopoverPlacement(
            gridWidthDp = gridWidth,
            rowsCount = 5,
            selectedRow = 2,
            selectedCol = 0
        )

        val expectedCellCenter = (gridWidth / 7f) * 0.5f
        assertFalse(placement.placeAbove)
        assertEquals(0f, placement.capsuleStartDp, 0.01f)
        assertEquals(expectedCellCenter, placement.capsuleStartDp + placement.caretTipFromCapsuleStartDp, 0.01f)
    }

    @Test
    fun `far end edge column clamps capsule flush with end edge and points caret at day center`() {
        val gridWidth = 300f
        val placement = computeCalendarPopoverPlacement(
            gridWidthDp = gridWidth,
            rowsCount = 5,
            selectedRow = 2,
            selectedCol = 6
        )

        val expectedCellCenter = (gridWidth / 7f) * 6.5f
        assertFalse(placement.placeAbove)
        assertEquals(gridWidth - CALENDAR_POPOVER_CAPSULE_WIDTH_DP, placement.capsuleStartDp, 0.01f)
        assertEquals(expectedCellCenter, placement.capsuleStartDp + placement.caretTipFromCapsuleStartDp, 0.01f)
    }

    @Test
    fun `bottom row flips popover above day cell and stays strictly within grid height`() {
        val gridWidth = 300f
        val rowsCount = 5
        val cellSize = gridWidth / 7f
        val gridHeight = rowsCount * cellSize + (rowsCount - 1) * 8f
        val totalPopoverHeight = CALENDAR_POPOVER_CAPSULE_HEIGHT_DP + CALENDAR_POPOVER_CARET_HEIGHT_DP

        for (col in 0..6) {
            val placement = computeCalendarPopoverPlacement(
                gridWidthDp = gridWidth,
                rowsCount = rowsCount,
                selectedRow = rowsCount - 1,
                selectedCol = col
            )
            assertTrue("Expected row ${rowsCount - 1} col $col to flip above", placement.placeAbove)
            assertTrue(placement.popoverTopDp >= 0f)
            assertTrue(placement.popoverTopDp + totalPopoverHeight <= gridHeight + 0.01f)
            assertTrue(placement.capsuleStartDp >= 0f)
            assertTrue(placement.capsuleStartDp + CALENDAR_POPOVER_CAPSULE_WIDTH_DP <= gridWidth + 0.01f)
        }
    }

    @Test
    fun `every cell in 4, 5, and 6 row months across screen widths stays strictly inside grid bounds`() {
        val screenWidths = listOf(260f, 300f, 360f, 420f)
        val rowCounts = listOf(4, 5, 6)
        val totalPopoverHeight = CALENDAR_POPOVER_CAPSULE_HEIGHT_DP + CALENDAR_POPOVER_CARET_HEIGHT_DP

        for (gridWidth in screenWidths) {
            val cellSize = gridWidth / 7f
            for (rowsCount in rowCounts) {
                val gridHeight = rowsCount * cellSize + (rowsCount - 1) * 8f
                for (row in 0 until rowsCount) {
                    for (col in 0..6) {
                        val placement = computeCalendarPopoverPlacement(
                            gridWidthDp = gridWidth,
                            rowsCount = rowsCount,
                            selectedRow = row,
                            selectedCol = col
                        )
                        assertTrue("capsuleStart >= 0 for w=$gridWidth r=$row c=$col", placement.capsuleStartDp >= 0f)
                        assertTrue(
                            "capsuleEnd <= gridWidth for w=$gridWidth r=$row c=$col",
                            placement.capsuleStartDp + CALENDAR_POPOVER_CAPSULE_WIDTH_DP <= gridWidth + 0.01f
                        )
                        assertTrue("popoverTop >= 0 for w=$gridWidth r=$row c=$col", placement.popoverTopDp >= 0f)
                        assertTrue(
                            "popoverBottom <= gridHeight for w=$gridWidth r=$row c=$col",
                            placement.popoverTopDp + totalPopoverHeight <= gridHeight + 0.01f
                        )
                        assertTrue(
                            "caret inside capsule safe zone for w=$gridWidth r=$row c=$col",
                            placement.caretTipFromCapsuleStartDp in 18f..(CALENDAR_POPOVER_CAPSULE_WIDTH_DP - 18f)
                        )
                    }
                }
            }
        }
    }
}
