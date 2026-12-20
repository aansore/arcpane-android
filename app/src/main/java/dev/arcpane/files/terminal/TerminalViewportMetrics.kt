package dev.arcpane.files.terminal

import kotlin.math.floor
import kotlin.math.min

data class TerminalGridSize(
    val rows: Int,
    val cols: Int
)

data class VisibleWindow(
    val startLineIdx: Int,
    val drawableRows: Int,
    val effectiveScroll: Int
)

/**
 * Pure viewport math for calculating PTY grid dimensions and clipping visible terminal rows
 * so Canvas drawing never attempts to lay out text beyond the current viewport bounds.
 */
object TerminalViewportMetrics {
    fun computeGrid(
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        horizontalPadPx: Float,
        verticalPadPx: Float,
        charWidthPx: Float,
        lineHeightPx: Float
    ): TerminalGridSize? {
        if (viewportWidthPx <= 1f || viewportHeightPx <= 1f) return null
        if (charWidthPx <= 0f || lineHeightPx <= 0f) return null

        val usableW = (viewportWidthPx - horizontalPadPx * 2f).coerceAtLeast(charWidthPx)
        val usableH = (viewportHeightPx - verticalPadPx * 2f).coerceAtLeast(lineHeightPx)
        val cols = floor(usableW / charWidthPx).toInt().coerceIn(10, 400)
        val rows = floor(usableH / lineHeightPx).toInt().coerceIn(2, 200)
        return TerminalGridSize(rows = rows, cols = cols)
    }

    fun computeVisibleWindow(
        totalLines: Int,
        snapRows: Int,
        viewportHeightPx: Float,
        verticalPadPx: Float,
        lineHeightPx: Float,
        cursorRow: Int,
        isAltScreen: Boolean,
        scrollOffsetLines: Int
    ): VisibleWindow {
        if (totalLines <= 0 || snapRows <= 0 || viewportHeightPx <= verticalPadPx || lineHeightPx <= 0f) {
            return VisibleWindow(startLineIdx = 0, drawableRows = 0, effectiveScroll = 0)
        }

        val maxFitRows = floor(((viewportHeightPx - verticalPadPx) / lineHeightPx).coerceAtLeast(0f)).toInt()
        val drawableRows = min(snapRows, maxFitRows).coerceIn(0, totalLines)
        if (drawableRows <= 0) {
            return VisibleWindow(startLineIdx = 0, drawableRows = 0, effectiveScroll = 0)
        }

        val maxScroll = (totalLines - snapRows).coerceAtLeast(0)
        val effectiveScroll = if (isAltScreen) 0 else scrollOffsetLines.coerceIn(0, maxScroll)
        val baseStart = (totalLines - snapRows - effectiveScroll).coerceIn(0, maxScroll)

        // When the viewport shrinks transiently (e.g., IME animation or re-open), keep cursor row visible
        val maxStart = (totalLines - drawableRows).coerceAtLeast(0)
        val adjustedStart = if (effectiveScroll == 0 && !isAltScreen && cursorRow >= drawableRows) {
            (baseStart + (cursorRow - drawableRows + 1)).coerceIn(0, maxStart)
        } else {
            baseStart.coerceIn(0, maxStart)
        }

        return VisibleWindow(
            startLineIdx = adjustedStart,
            drawableRows = drawableRows,
            effectiveScroll = effectiveScroll
        )
    }
}
