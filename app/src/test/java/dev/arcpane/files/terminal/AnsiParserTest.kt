package dev.arcpane.files.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnsiParserTest {
    @Test
    fun parsesSgrColorsStylesAndStripsControlCodes() {
        val raw = "\u001B[1;31mERROR\u001B[0m: \u001B[38;5;39minfo\u001B[0m\u001B]0;window title\u0007!"
        val spans = AnsiParser.parse(raw)
        assertEquals("ERROR: info!", AnsiParser.strip(raw))
        assertTrue(spans.any { it.text == "ERROR" && it.bold && it.fgColorHex == 0xFFF87171L })
        assertTrue(spans.any { it.text == "info" && it.fgColorHex != null })
    }
}
