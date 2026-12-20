package dev.arcpane.files.editor.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntaxHighlighterTest {
    @Test
    fun detectsLanguagesAndTokenizesLines() {
        assertEquals(SyntaxLanguage.JSON, SyntaxLanguage.detectFromFileName("manifest.json"))
        assertEquals(SyntaxLanguage.KOTLIN, SyntaxLanguage.detectFromFileName("Main.kt"))
        assertEquals(SyntaxLanguage.PROPERTIES, SyntaxLanguage.detectFromFileName("build.prop"))

        val jsonSpans = SyntaxHighlighter.tokenizeLine("""  "enabled": true,""", SyntaxLanguage.JSON)
        assertTrue(jsonSpans.any { it.type == TokenType.KEY })
        assertTrue(jsonSpans.any { it.type == TokenType.KEYWORD })

        val ktSpans = SyntaxHighlighter.tokenizeLine("""val count = 42 // answer""", SyntaxLanguage.KOTLIN)
        assertTrue(ktSpans.any { it.type == TokenType.KEYWORD })
        assertTrue(ktSpans.any { it.type == TokenType.NUMBER })
        assertTrue(ktSpans.any { it.type == TokenType.COMMENT })
    }
}
