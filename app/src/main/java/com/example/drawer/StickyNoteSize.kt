package com.example.drawer

import kotlin.math.max

internal object StickyNoteSize {
    const val DEFAULT_WIDTH_DP = 308
    const val DEFAULT_HEIGHT_DP = 236
    const val OPEN_MIN_WIDTH_DP = 200
    const val OPEN_MIN_HEIGHT_DP = 148
    const val MIN_WIDTH_DP = 64
    const val MIN_HEIGHT_DP = 64
    const val BUBBLE_SIZE_DP = 64
    const val COLLAPSE_SIZE_DP = 80

    fun shouldCollapse(widthPx: Int, heightPx: Int, collapsePx: Int): Boolean {
        return widthPx <= collapsePx && heightPx <= collapsePx
    }

    fun expandedSize(saved: Int, fallback: Int, openMin: Int, maxSize: Int): Int {
        val size = if (saved >= openMin) saved else fallback
        return size.coerceIn(openMin, max(openMin, maxSize))
    }
}
