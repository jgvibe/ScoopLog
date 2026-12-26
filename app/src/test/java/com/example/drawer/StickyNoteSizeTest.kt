package com.example.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyNoteSizeTest {
    @Test
    fun minimumSizeIsSamsungBubbleScale() {
        assertEquals(64, StickyNoteSize.MIN_WIDTH_DP)
        assertEquals(64, StickyNoteSize.MIN_HEIGHT_DP)
        assertEquals(64, StickyNoteSize.BUBBLE_SIZE_DP)
        assertTrue(StickyNoteSize.MIN_WIDTH_DP in 56..72)
        assertTrue(StickyNoteSize.MIN_HEIGHT_DP in 56..72)
        assertTrue(StickyNoteSize.MIN_WIDTH_DP < StickyNoteSize.OPEN_MIN_WIDTH_DP)
        assertTrue(StickyNoteSize.MIN_HEIGHT_DP < StickyNoteSize.OPEN_MIN_HEIGHT_DP)
    }

    @Test
    fun collapseOnlyWhenBothSidesAreBubbleSized() {
        val collapsePx = StickyNoteSize.COLLAPSE_SIZE_DP
        assertTrue(StickyNoteSize.shouldCollapse(64, 64, collapsePx))
        assertTrue(StickyNoteSize.shouldCollapse(80, 80, collapsePx))
        assertFalse(StickyNoteSize.shouldCollapse(81, 64, collapsePx))
        assertFalse(StickyNoteSize.shouldCollapse(200, 148, collapsePx))
        assertFalse(StickyNoteSize.shouldCollapse(308, 236, collapsePx))
    }

    @Test
    fun expandRestoresAUsableOpenSize() {
        assertEquals(308, StickyNoteSize.expandedSize(0, 308, 200, 1080))
        assertEquals(240, StickyNoteSize.expandedSize(240, 308, 200, 1080))
        assertEquals(308, StickyNoteSize.expandedSize(64, 308, 200, 1080))
        assertEquals(308, StickyNoteSize.expandedSize(180, 308, 200, 1080))
    }
}
