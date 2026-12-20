package dev.arcpane.files.editor.text

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class SupportedEncoding(val charsetName: String, val displayName: String) {
    UTF_8("UTF-8", "UTF-8"),
    GBK("GBK", "GBK (简体中文)"),
    UTF_16LE("UTF-16LE", "UTF-16 LE"),
    ISO_8859_1("ISO-8859-1", "ISO-8859-1 (Latin-1)");

    val charset: Charset
        get() = Charset.forName(charsetName)
}

enum class LineEnding(val separator: String, val label: String) {
    LF("\n", "LF"),
    CRLF("\r\n", "CRLF")
}

data class DecodedText(
    val text: String,
    val encoding: SupportedEncoding,
    val lineEnding: LineEnding,
    val hadBom: Boolean
)

/**
 * Character encoding detection, decoding, and encoding utilities for the built-in text editor.
 */
object TextEncoding {
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private val UTF16LE_BOM = byteArrayOf(0xFF.toByte(), 0xFE.toByte())

    fun detectEncoding(bytes: ByteArray): SupportedEncoding {
        if (bytes.isEmpty()) return SupportedEncoding.UTF_8
        if (bytes.size >= 3 && bytes[0] == UTF8_BOM[0] && bytes[1] == UTF8_BOM[1] && bytes[2] == UTF8_BOM[2]) {
            return SupportedEncoding.UTF_8
        }
        if (bytes.size >= 2 && bytes[0] == UTF16LE_BOM[0] && bytes[1] == UTF16LE_BOM[1]) {
            return SupportedEncoding.UTF_16LE
        }
        if (isValidUtf8(bytes)) {
            return SupportedEncoding.UTF_8
        }
        if (looksLikeGbk(bytes)) {
            return SupportedEncoding.GBK
        }
        return SupportedEncoding.ISO_8859_1
    }

    fun decode(bytes: ByteArray, encoding: SupportedEncoding = detectEncoding(bytes)): DecodedText {
        var hadBom = false
        val payload = when {
            encoding == SupportedEncoding.UTF_8 &&
                bytes.size >= 3 &&
                bytes[0] == UTF8_BOM[0] && bytes[1] == UTF8_BOM[1] && bytes[2] == UTF8_BOM[2] -> {
                hadBom = true
                bytes.copyOfRange(3, bytes.size)
            }
            encoding == SupportedEncoding.UTF_16LE &&
                bytes.size >= 2 &&
                bytes[0] == UTF16LE_BOM[0] && bytes[1] == UTF16LE_BOM[1] -> {
                hadBom = true
                bytes.copyOfRange(2, bytes.size)
            }
            else -> bytes
        }

        val rawText = String(payload, encoding.charset)
        val lineEnding = if (rawText.contains("\r\n")) LineEnding.CRLF else LineEnding.LF
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        return DecodedText(
            text = normalized,
            encoding = encoding,
            lineEnding = lineEnding,
            hadBom = hadBom
        )
    }

    fun encode(
        text: String,
        encoding: SupportedEncoding,
        lineEnding: LineEnding,
        includeBom: Boolean = false
    ): ByteArray {
        val converted = if (lineEnding == LineEnding.CRLF) {
            text.replace("\r\n", "\n").replace("\n", "\r\n")
        } else {
            text.replace("\r\n", "\n")
        }
        val body = converted.toByteArray(encoding.charset)
        if (!includeBom) return body
        val bom = when (encoding) {
            SupportedEncoding.UTF_8 -> UTF8_BOM
            SupportedEncoding.UTF_16LE -> UTF16LE_BOM
            else -> return body
        }
        return bom + body
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean {
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun looksLikeGbk(bytes: ByteArray): Boolean {
        var i = 0
        var gbkPairs = 0
        var badBytes = 0
        while (i < bytes.size) {
            val b1 = bytes[i].toInt() and 0xFF
            if (b1 < 0x80) {
                i++
                continue
            }
            if (b1 in 0x81..0xFE && i + 1 < bytes.size) {
                val b2 = bytes[i + 1].toInt() and 0xFF
                if ((b2 in 0x40..0x7E) || (b2 in 0x80..0xFE)) {
                    gbkPairs++
                    i += 2
                    continue
                }
            }
            badBytes++
            i++
        }
        return gbkPairs > 0 && badBytes == 0
    }
}
