package dev.arcpane.files.terminal

data class AnsiSpan(
    val text: String,
    val fgColorHex: Long? = null,
    val bgColorHex: Long? = null,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val underline: Boolean = false
)

/**
 * Pure Kotlin ANSI escape parser translating SGR color/style codes into styled spans
 * and stripping OSC / cursor control sequences cleanly.
 */
object AnsiParser {
    private val oscRegex = Regex("\u001B\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)")
    private val sgrOrCsiRegex = Regex("\u001B\\[([0-9;?]*)([A-Za-z])")

    private val standardColors = longArrayOf(
        0xFF1E293B, // 0 black
        0xFFF87171, // 1 red
        0xFF4ADE80, // 2 green
        0xFFFBBF24, // 3 yellow
        0xFF60A5FA, // 4 blue
        0xFFC084FC, // 5 magenta
        0xFF2DD4BF, // 6 cyan
        0xFFE2E8F0  // 7 white
    )

    private val brightColors = longArrayOf(
        0xFF64748B, // 8 bright black
        0xFFFCA5A5, // 9 bright red
        0xFF86EFAC, // 10 bright green
        0xFFFDE047, // 11 bright yellow
        0xFF93C5FD, // 12 bright blue
        0xFFD8B4FE, // 13 bright magenta
        0xFF5EEAD4, // 14 bright cyan
        0xFFFFFFFF  // 15 bright white
    )

    fun parse(input: String): List<AnsiSpan> {
        if (input.isEmpty()) return emptyList()
        val cleaned = oscRegex.replace(input, "").replace("\r", "")
        val spans = mutableListOf<AnsiSpan>()

        var fg: Long? = null
        var bg: Long? = null
        var bold = false
        var dim = false
        var underline = false

        var cursor = 0
        for (match in sgrOrCsiRegex.findAll(cleaned)) {
            if (match.range.first > cursor) {
                val seg = cleaned.substring(cursor, match.range.first)
                if (seg.isNotEmpty()) {
                    spans += AnsiSpan(seg, fg, bg, bold, dim, underline)
                }
            }
            val paramsStr = match.groupValues[1]
            val finalChar = match.groupValues[2]
            if (finalChar == "m") {
                val codes = if (paramsStr.isEmpty()) listOf(0)
                else paramsStr.split(';').map { it.toIntOrNull() ?: 0 }
                var i = 0
                while (i < codes.size) {
                    val code = codes[i]
                    when (code) {
                        0 -> {
                            fg = null; bg = null; bold = false; dim = false; underline = false
                        }
                        1 -> bold = true
                        2 -> dim = true
                        4 -> underline = true
                        22 -> { bold = false; dim = false }
                        24 -> underline = false
                        in 30..37 -> fg = standardColors[code - 30]
                        39 -> fg = null
                        in 40..47 -> bg = standardColors[code - 40]
                        49 -> bg = null
                        in 90..97 -> fg = brightColors[code - 90]
                        in 100..107 -> bg = brightColors[code - 100]
                        38 -> {
                            if (i + 2 < codes.size && codes[i + 1] == 5) {
                                fg = xterm256ToHex(codes[i + 2])
                                i += 2
                            }
                        }
                        48 -> {
                            if (i + 2 < codes.size && codes[i + 1] == 5) {
                                bg = xterm256ToHex(codes[i + 2])
                                i += 2
                            }
                        }
                    }
                    i++
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < cleaned.length) {
            val tail = cleaned.substring(cursor)
            if (tail.isNotEmpty()) {
                spans += AnsiSpan(tail, fg, bg, bold, dim, underline)
            }
        }
        return spans
    }

    fun strip(input: String): String = parse(input).joinToString("") { it.text }

    private fun xterm256ToHex(index: Int): Long {
        val c = index.coerceIn(0, 255)
        return when {
            c in 0..7 -> standardColors[c]
            c in 8..15 -> brightColors[c - 8]
            c in 16..231 -> {
                val n = c - 16
                val r = cubeChannel(n / 36)
                val g = cubeChannel((n % 36) / 6)
                val b = cubeChannel(n % 6)
                0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            }
            else -> {
                val gray = 8 + (c - 232) * 10
                0xFF000000L or (gray.toLong() shl 16) or (gray.toLong() shl 8) or gray.toLong()
            }
        }
    }

    private fun cubeChannel(level: Int): Int = if (level == 0) 0 else 55 + level * 40
}
