package dev.arcpane.files.editor.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEncodingTest {
    @Test
    fun detectsAndRoundTripsUtf8BomGbkUtf16LeAndLineEndings() {
        val sample = "你好，ArcPane!\nLine 2"

        val utf8Bytes = TextEncoding.encode(sample, SupportedEncoding.UTF_8, LineEnding.CRLF, includeBom = true)
        assertEquals(SupportedEncoding.UTF_8, TextEncoding.detectEncoding(utf8Bytes))
        val decodedUtf8 = TextEncoding.decode(utf8Bytes)
        assertTrue(decodedUtf8.hadBom)
        assertEquals(LineEnding.CRLF, decodedUtf8.lineEnding)
        assertEquals(sample, decodedUtf8.text)

        val gbkBytes = TextEncoding.encode("中文测试ABC", SupportedEncoding.GBK, LineEnding.LF)
        assertEquals(SupportedEncoding.GBK, TextEncoding.detectEncoding(gbkBytes))
        assertEquals("中文测试ABC", TextEncoding.decode(gbkBytes, SupportedEncoding.GBK).text)

        val utf16Bytes = TextEncoding.encode("ArcPane", SupportedEncoding.UTF_16LE, LineEnding.LF, includeBom = true)
        assertEquals(SupportedEncoding.UTF_16LE, TextEncoding.detectEncoding(utf16Bytes))
        val decoded16 = TextEncoding.decode(utf16Bytes)
        assertTrue(decoded16.hadBom)
        assertEquals("ArcPane", decoded16.text)

        assertFalse(TextEncoding.decode("plain\nline".toByteArray()).hadBom)
    }
}
