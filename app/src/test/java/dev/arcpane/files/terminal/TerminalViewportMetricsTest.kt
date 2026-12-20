package dev.arcpane.files.terminal

import dev.arcpane.files.ui.theme.ArcPaneUiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalViewportMetricsTest {
    @Test
    fun computeGridReturnsNullForCollapsedViewportAndClampsSmallSizes() {
        assertNull(
            TerminalViewportMetrics.computeGrid(
                viewportWidthPx = 0f,
                viewportHeightPx = 500f,
                horizontalPadPx = 12f,
                verticalPadPx = 8f,
                charWidthPx = 18f,
                lineHeightPx = 32f
            )
        )
        assertNull(
            TerminalViewportMetrics.computeGrid(
                viewportWidthPx = 400f,
                viewportHeightPx = 1f,
                horizontalPadPx = 12f,
                verticalPadPx = 8f,
                charWidthPx = 18f,
                lineHeightPx = 32f
            )
        )

        val tiny = TerminalViewportMetrics.computeGrid(
            viewportWidthPx = 40f,
            viewportHeightPx = 20f,
            horizontalPadPx = 12f,
            verticalPadPx = 8f,
            charWidthPx = 18f,
            lineHeightPx = 32f
        )
        assertNotNull(tiny)
        assertEquals(2, tiny!!.rows)
        assertEquals(10, tiny.cols)

        val normal = TerminalViewportMetrics.computeGrid(
            viewportWidthPx = 1080f,
            viewportHeightPx = 1200f,
            horizontalPadPx = 18f,
            verticalPadPx = 12f,
            charWidthPx = 20f,
            lineHeightPx = 40f
        )
        assertEquals(TerminalGridSize(rows = 29, cols = 52), normal)
    }

    @Test
    fun computeVisibleWindowPreventsDrawingPastShrunkViewportAndKeepsCursorVisible() {
        // Reproduces crash_all.log scenario: session snapshot still has 24 rows,
        // while viewport temporarily shrunk to 200px (cannot fit 24 * 32px = 768px)
        val lineHeight = 32f
        val pad = 8f
        val viewportHeight = 200f

        val window = TerminalViewportMetrics.computeVisibleWindow(
            totalLines = 24,
            snapRows = 24,
            viewportHeightPx = viewportHeight,
            verticalPadPx = pad,
            lineHeightPx = lineHeight,
            cursorRow = 15,
            isAltScreen = false,
            scrollOffsetLines = 0
        )

        assertTrue(window.drawableRows > 0)
        assertTrue(pad + window.drawableRows * lineHeight <= viewportHeight)
        // Verify active cursor row (15) falls inside [startLineIdx, startLineIdx + drawableRows)
        assertTrue(15 in window.startLineIdx until (window.startLineIdx + window.drawableRows))

        // Zero height yields zero drawable rows safely
        val empty = TerminalViewportMetrics.computeVisibleWindow(
            totalLines = 24,
            snapRows = 24,
            viewportHeightPx = 4f,
            verticalPadPx = pad,
            lineHeightPx = lineHeight,
            cursorRow = 0,
            isAltScreen = false,
            scrollOffsetLines = 0
        )
        assertEquals(0, empty.drawableRows)
    }

    @Test
    fun iconScaleFollowsConfiguredDpAndClampsCleanly() {
        assertEquals(16f / 24f, ArcPaneUiScale(iconSizeDp = 16f).iconScale, 0.001f)
        assertEquals(1.0f, ArcPaneUiScale(iconSizeDp = 24f).iconScale, 0.001f)
        assertEquals(1.75f, ArcPaneUiScale(iconSizeDp = 42f).iconScale, 0.001f)
        assertEquals(0.65f, ArcPaneUiScale(iconSizeDp = 4f).iconScale, 0.001f)
        assertEquals(1.75f, ArcPaneUiScale(iconSizeDp = 100f).iconScale, 0.001f)
    }
}
