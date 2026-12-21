package dev.arcpane.files.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VtTerminalEmulatorTest {
    @Test
    fun handlesBasicTextCarriageReturnBackspaceAndCursorMovement() {
        val emu = VtTerminalEmulator(initialRows = 5, initialCols = 20)
        emu.feedText("hello\r\nworld!")
        emu.feedText("\b?")
        emu.feedText("\u001B[1;1HHI")
        val snap = emu.snapshot()
        assertEquals("HIllo", snap.lines[0].plain)
        assertEquals("world?", snap.lines[1].plain)

        // CUU/CUD/CUF/CUB + EL
        emu.feedText("\u001B[2;1Habcdef\u001B[3D\u001B[K")
        assertEquals("abc", emu.snapshot().lines[1].plain)

        // ED 2 clears screen
        emu.feedText("\u001B[2J")
        assertTrue(emu.snapshot().lines.all { it.plain.isEmpty() })
    }

    @Test
    fun parsesSgr16And256AndTruecolorAndInverse() {
        val emu = VtTerminalEmulator(initialRows = 4, initialCols = 40)
        emu.feedText("\u001B[1;31;44mRED\u001B[0m ")
        emu.feedText("\u001B[38;5;196;48;2;10;20;30mTC\u001B[0m ")
        emu.feedText("\u001B[7mINV\u001B[0m")
        val row = emu.snapshot().lines[0]
        val redSpan = row.spans.first { it.text == "RED" }
        assertTrue((redSpan.flags and TermStyleFlags.BOLD) != 0)
        assertEquals(0xFFF87171L, redSpan.fgArgb)
        assertEquals(0xFF60A5FAL, redSpan.bgArgb)

        val tcSpan = row.spans.first { it.text == "TC" }
        assertEquals(VtTerminalEmulator.xterm256ToArgb(196), tcSpan.fgArgb)
        assertEquals(0xFF0A141EL, tcSpan.bgArgb)

        val invSpan = row.spans.first { it.text == "INV" }
        assertTrue((invSpan.flags and TermStyleFlags.INVERSE) != 0)
    }

    @Test
    fun switchesAlternateScreenAndPreservesMainContent() {
        val emu = VtTerminalEmulator(initialRows = 4, initialCols = 20)
        emu.feedText("MAIN_CONTENT")
        emu.feedText("\u001B[?1049h\u001B[2J\u001B[1;1HALT_SCREEN")
        val altSnap = emu.snapshot()
        assertTrue(altSnap.isAltScreen)
        assertEquals("ALT_SCREEN", altSnap.lines[0].plain)

        emu.feedText("\u001B[?1049l")
        val mainSnap = emu.snapshot()
        assertFalse(mainSnap.isAltScreen)
        assertEquals("MAIN_CONTENT", mainSnap.lines[0].plain)
    }

    @Test
    fun decodesSplitUtf8AndTracksCjkWideChars() {
        val emu = VtTerminalEmulator(initialRows = 3, initialCols = 20)
        val bytes = "你好Arc".toByteArray(Charsets.UTF_8)
        // Feed 1 byte at a time to verify incremental UTF-8 assembly
        for (b in bytes) {
            emu.feed(byteArrayOf(b), 1)
        }
        val snap = emu.snapshot()
        assertEquals("你好Arc", snap.lines[0].plain)
        // 2 wide chars (4 cols) + 3 ASCII chars (3 cols) = col 7
        assertEquals(7, snap.cursorCol)
    }

    @Test
    fun handlesOscTitleDsrResponseResizeAndScrollbackCap() {
        var dsrReply: String? = null
        val emu = VtTerminalEmulator(
            initialRows = 3,
            initialCols = 20,
            maxScrollback = 4,
            onDeviceResponse = { dsrReply = it.decodeToString() }
        )
        emu.feedText("\u001B]0;MyTerm\u0007\u001B[2;5H\u001B[6n")
        assertEquals("MyTerm", emu.snapshot().title)
        assertEquals("\u001B[2;5R", dsrReply)

        // Generate 8 lines into 3-row screen with maxScrollback=4
        emu.feedText("\u001B[1;1H")
        for (i in 1..8) {
            emu.feedText("L$i" + if (i < 8) "\r\n" else "")
        }
        val snap = emu.snapshot()
        assertEquals(4, snap.scrollbackCount)
        assertEquals(7, snap.lines.size)
        assertEquals("L8", snap.lines.last().plain)

        emu.resize(newRows = 5, newCols = 30)
        val resized = emu.snapshot()
        assertEquals(5, resized.rows)
        assertEquals(30, resized.cols)
        assertTrue(resized.cursorRow in 0..4)
        assertTrue(resized.cursorCol in 0..29)
    }

    @Test
    fun shrinkResizeTrimsBlankBottomRowsKeepingPromptAndCursorVisible() {
        val emu = VtTerminalEmulator(initialRows = 40, initialCols = 80)
        emu.feedText("/storage/emulated/0 $ ls")
        emu.feedText("\u001B[1;23H") // place cursor on 'l'
        assertEquals("l", emu.snapshot().cursorChar)

        // Simulate soft keyboard opening (40 rows -> 16 rows)
        emu.resize(newRows = 16, newCols = 80)
        val snap = emu.snapshot()
        assertEquals(16, snap.rows)
        assertEquals(0, snap.scrollbackCount)
        assertEquals(0, snap.cursorRow)
        assertEquals(22, snap.cursorCol)
        assertEquals("l", snap.cursorChar)
        assertEquals("/storage/emulated/0 $ ls", snap.lines[0].plain)
    }

    @Test
    fun encodesAltCharWithEscapePrefix() {
        val bytes = TerminalKeyEncoder.encodeAltChar('b')
        assertEquals(2, bytes.size)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals('b'.code.toByte(), bytes[1])
    }
}
