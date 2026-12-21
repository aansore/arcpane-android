package dev.arcpane.files.terminal

import kotlin.math.max
import kotlin.math.min

object TermStyleFlags {
    const val BOLD = 1 shl 0
    const val DIM = 1 shl 1
    const val ITALIC = 1 shl 2
    const val UNDERLINE = 1 shl 3
    const val INVERSE = 1 shl 4
}

data class RenderedSpan(
    val text: String,
    val startCol: Int,
    val cellCount: Int,
    val fgArgb: Long,
    val bgArgb: Long,
    val flags: Int
)

data class RenderedTerminalRow(
    val spans: List<RenderedSpan>,
    val plain: String
)

data class TerminalScreenSnapshot(
    val rows: Int,
    val cols: Int,
    val scrollbackCount: Int,
    val lines: List<RenderedTerminalRow>,
    val cursorRow: Int,
    val cursorCol: Int,
    val cursorVisible: Boolean,
    val cursorChar: String = " ",
    val isAltScreen: Boolean,
    val title: String,
    val applicationCursorKeys: Boolean,
    val bracketedPaste: Boolean,
    val revision: Long
)

/**
 * Pure Kotlin VT100/xterm screen buffer emulator with:
 * - Main and alternate screen buffers (`?1049h/l`, `?47h/l`, `?1047h/l`)
 * - Bounded scrollback ring buffer
 * - Incremental multi-byte UTF-8 decoding across chunk boundaries
 * - Full SGR 16/256/24-bit truecolor & text attributes
 * - Scroll regions (`CSI r`), cursor save/restore, insert/delete lines & chars, DSR (`CSI 6 n`)
 * - Wide CJK / fullwidth character cell tracking
 */
class VtTerminalEmulator(
    initialRows: Int = 24,
    initialCols: Int = 80,
    private val maxScrollback: Int = DEFAULT_MAX_SCROLLBACK,
    private val onDeviceResponse: ((ByteArray) -> Unit)? = null
) {
    private class GridRow(var cols: Int) {
        var codePoints = IntArray(cols) { ' '.code }
        var widths = ByteArray(cols) { 1 }
        var fg = LongArray(cols) { COLOR_DEFAULT }
        var bg = LongArray(cols) { COLOR_DEFAULT }
        var flags = IntArray(cols) { 0 }

        fun clearRange(from: Int, toExclusive: Int, fillFg: Long = COLOR_DEFAULT, fillBg: Long = COLOR_DEFAULT) {
            val s = from.coerceIn(0, cols)
            val e = toExclusive.coerceIn(s, cols)
            for (i in s until e) {
                codePoints[i] = ' '.code
                widths[i] = 1
                fg[i] = fillFg
                bg[i] = fillBg
                flags[i] = 0
            }
        }

        fun resize(newCols: Int) {
            if (newCols == cols) return
            val copy = min(cols, newCols)
            codePoints = codePoints.copyOf(newCols).also { arr ->
                for (i in copy until newCols) arr[i] = ' '.code
            }
            widths = widths.copyOf(newCols).also { arr ->
                for (i in copy until newCols) arr[i] = 1
            }
            fg = fg.copyOf(newCols).also { arr ->
                for (i in copy until newCols) arr[i] = COLOR_DEFAULT
            }
            bg = bg.copyOf(newCols).also { arr ->
                for (i in copy until newCols) arr[i] = COLOR_DEFAULT
            }
            flags = flags.copyOf(newCols)
            cols = newCols
        }

        fun isBlank(): Boolean {
            for (i in 0 until cols) {
                val cp = codePoints[i]
                if (cp != ' '.code && cp != 0) return false
                if (bg[i] != COLOR_DEFAULT) return false
                if ((flags[i] and TermStyleFlags.INVERSE) != 0) return false
            }
            return true
        }

        fun render(): RenderedTerminalRow {
            val spans = ArrayList<RenderedSpan>()
            val plain = StringBuilder(cols)
            var col = 0
            var runStartCol = 0
            var runFg = COLOR_DEFAULT
            var runBg = COLOR_DEFAULT
            var runFlags = 0
            val runText = StringBuilder()

            fun flushRun() {
                if (runText.isNotEmpty()) {
                    spans.add(
                        RenderedSpan(
                            text = runText.toString(),
                            startCol = runStartCol,
                            cellCount = (col - runStartCol).coerceAtLeast(0),
                            fgArgb = runFg,
                            bgArgb = runBg,
                            flags = runFlags
                        )
                    )
                    runText.setLength(0)
                }
            }

            while (col < cols) {
                val w = widths[col].toInt()
                if (w == 0) {
                    col++
                    continue
                }
                val cellFg = fg[col]
                val cellBg = bg[col]
                val cellFlags = flags[col]
                if (runText.isNotEmpty() && (cellFg != runFg || cellBg != runBg || cellFlags != runFlags)) {
                    flushRun()
                }
                if (runText.isEmpty()) {
                    runStartCol = col
                    runFg = cellFg
                    runBg = cellBg
                    runFlags = cellFlags
                }
                val cp = codePoints[col]
                if (cp in 0..Character.MAX_CODE_POINT) {
                    runText.appendCodePoint(cp)
                    plain.appendCodePoint(cp)
                } else {
                    runText.append(' ')
                    plain.append(' ')
                }
                col += if (w == 2) 2 else 1
            }
            flushRun()
            return RenderedTerminalRow(spans = spans, plain = plain.toString().trimEnd())
        }
    }

    private enum class ParserState {
        GROUND,
        ESCAPE,
        ESCAPE_CHARSET,
        CSI_ENTRY,
        OSC_STRING,
        OSC_ESCAPE
    }

    private var rows = initialRows.coerceIn(2, 500)
    private var cols = initialCols.coerceIn(10, 500)

    private var mainScreen = ArrayList<GridRow>(rows)
    private var altScreen = ArrayList<GridRow>(rows)
    private val scrollback = ArrayDeque<RenderedTerminalRow>()
    private var isAltScreen = false

    private var cursorRow = 0
    private var cursorCol = 0
    private var pendingWrap = false
    private var scrollTop = 0
    private var scrollBottom = rows - 1

    private var savedRow = 0
    private var savedCol = 0
    private var savedFg = COLOR_DEFAULT
    private var savedBg = COLOR_DEFAULT
    private var savedFlags = 0

    private var altSavedRow = 0
    private var altSavedCol = 0

    private var curFg = COLOR_DEFAULT
    private var curBg = COLOR_DEFAULT
    private var curFlags = 0

    private var cursorVisible = true
    private var applicationCursorKeys = false
    private var bracketedPaste = false
    private var title = ""
    private var revision = 1L

    private var state = ParserState.GROUND
    private val csiBuf = StringBuilder(64)
    private val oscBuf = StringBuilder(128)

    // Incremental UTF-8 decoder state
    private val utf8Buf = ByteArray(4)
    private var utf8Len = 0
    private var utf8Expected = 0

    init {
        for (i in 0 until rows) {
            mainScreen.add(GridRow(cols))
            altScreen.add(GridRow(cols))
        }
    }

    private val activeScreen: ArrayList<GridRow>
        get() = if (isAltScreen) altScreen else mainScreen

    fun feed(bytes: ByteArray, length: Int = bytes.size) {
        synchronized(this) {
            for (i in 0 until length) {
                decodeUtf8Byte(bytes[i].toInt() and 0xFF)
            }
            revision++
        }
    }

    fun feedText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        feed(bytes, bytes.size)
    }

    fun resize(newRows: Int, newCols: Int) {
        synchronized(this) {
            val targetRows = newRows.coerceIn(2, 500)
            val targetCols = newCols.coerceIn(10, 500)
            if (targetRows == rows && targetCols == cols) return

            resizeScreen(mainScreen, targetRows, targetCols, pushScrollback = !isAltScreen)
            resizeScreen(altScreen, targetRows, targetCols, pushScrollback = false)

            rows = targetRows
            cols = targetCols
            scrollTop = 0
            scrollBottom = rows - 1
            cursorRow = cursorRow.coerceIn(0, rows - 1)
            cursorCol = cursorCol.coerceIn(0, cols - 1)
            pendingWrap = false
            revision++
        }
    }

    private fun resizeScreen(screen: ArrayList<GridRow>, targetRows: Int, targetCols: Int, pushScrollback: Boolean) {
        for (row in screen) row.resize(targetCols)
        while (screen.size < targetRows) {
            screen.add(GridRow(targetCols))
        }
        // First trim blank trailing rows below the active cursor so IME open/resize
        // does not push row 0 (shell prompt + cursor) off-screen into scrollback.
        while (screen.size > targetRows && screen.lastIndex > cursorRow && screen.last().isBlank()) {
            screen.removeAt(screen.lastIndex)
        }
        while (screen.size > targetRows) {
            if (pushScrollback) {
                val top = screen.removeAt(0)
                pushScrollbackRow(top.render())
                cursorRow = (cursorRow - 1).coerceAtLeast(0)
            } else {
                screen.removeAt(screen.lastIndex)
            }
        }
    }

    fun clearAll() = synchronized(this) {
        scrollback.clear()
        for (row in mainScreen) row.clearRange(0, cols)
        for (row in altScreen) row.clearRange(0, cols)
        cursorRow = 0
        cursorCol = 0
        pendingWrap = false
        scrollTop = 0
        scrollBottom = rows - 1
        revision++
    }

    fun snapshot(): TerminalScreenSnapshot = synchronized(this) {
        val lines = ArrayList<RenderedTerminalRow>(scrollback.size + rows)
        if (!isAltScreen) {
            lines.addAll(scrollback)
        }
        val screen = activeScreen
        for (i in 0 until rows) {
            lines.add(screen[i].render())
        }
        val curRowObj = screen.getOrNull(cursorRow.coerceIn(0, (rows - 1).coerceAtLeast(0)))
        val safeCursorCol = cursorCol.coerceIn(0, (cols - 1).coerceAtLeast(0))
        val curCp = if (curRowObj != null && safeCursorCol < curRowObj.codePoints.size) {
            val w = curRowObj.widths[safeCursorCol].toInt()
            if (w == 0 && safeCursorCol > 0) curRowObj.codePoints[safeCursorCol - 1]
            else curRowObj.codePoints[safeCursorCol]
        } else {
            ' '.code
        }
        val cursorCharStr = if (curCp in 0x20..Character.MAX_CODE_POINT) {
            String(Character.toChars(curCp))
        } else {
            " "
        }
        TerminalScreenSnapshot(
            rows = rows,
            cols = cols,
            scrollbackCount = if (isAltScreen) 0 else scrollback.size,
            lines = lines,
            cursorRow = cursorRow,
            cursorCol = cursorCol,
            cursorVisible = cursorVisible,
            cursorChar = cursorCharStr,
            isAltScreen = isAltScreen,
            title = title,
            applicationCursorKeys = applicationCursorKeys,
            bracketedPaste = bracketedPaste,
            revision = revision
        )
    }

    fun plainText(): String = synchronized(this) {
        val sb = StringBuilder()
        for (row in scrollback) {
            sb.appendLine(row.plain)
        }
        val screen = activeScreen
        var lastNonEmpty = rows - 1
        while (lastNonEmpty >= 0 && screen[lastNonEmpty].render().plain.isEmpty()) {
            lastNonEmpty--
        }
        for (i in 0..lastNonEmpty) {
            sb.appendLine(screen[i].render().plain)
        }
        sb.toString().trimEnd('\n')
    }

    private fun decodeUtf8Byte(b: Int) {
        if (utf8Expected == 0) {
            when {
                b < 0x80 -> processCodePoint(b)
                b in 0xC2..0xDF -> {
                    utf8Buf[0] = b.toByte()
                    utf8Len = 1
                    utf8Expected = 2
                }
                b in 0xE0..0xEF -> {
                    utf8Buf[0] = b.toByte()
                    utf8Len = 1
                    utf8Expected = 3
                }
                b in 0xF0..0xF4 -> {
                    utf8Buf[0] = b.toByte()
                    utf8Len = 1
                    utf8Expected = 4
                }
                else -> processCodePoint(0xFFFD)
            }
            return
        }

        if (b in 0x80..0xBF) {
            utf8Buf[utf8Len++] = b.toByte()
            if (utf8Len == utf8Expected) {
                val cp = when (utf8Expected) {
                    2 -> ((utf8Buf[0].toInt() and 0x1F) shl 6) or (utf8Buf[1].toInt() and 0x3F)
                    3 -> ((utf8Buf[0].toInt() and 0x0F) shl 12) or
                        ((utf8Buf[1].toInt() and 0x3F) shl 6) or
                        (utf8Buf[2].toInt() and 0x3F)
                    4 -> ((utf8Buf[0].toInt() and 0x07) shl 18) or
                        ((utf8Buf[1].toInt() and 0x3F) shl 12) or
                        ((utf8Buf[2].toInt() and 0x3F) shl 6) or
                        (utf8Buf[3].toInt() and 0x3F)
                    else -> 0xFFFD
                }
                utf8Len = 0
                utf8Expected = 0
                processCodePoint(if (cp in 0..Character.MAX_CODE_POINT) cp else 0xFFFD)
            }
        } else {
            // Malformed sequence: emit replacement char and re-process current byte
            utf8Len = 0
            utf8Expected = 0
            processCodePoint(0xFFFD)
            decodeUtf8Byte(b)
        }
    }

    private fun processCodePoint(cp: Int) {
        when (state) {
            ParserState.GROUND -> handleGround(cp)
            ParserState.ESCAPE -> handleEscape(cp)
            ParserState.ESCAPE_CHARSET -> state = ParserState.GROUND
            ParserState.CSI_ENTRY -> handleCsi(cp)
            ParserState.OSC_STRING -> handleOsc(cp)
            ParserState.OSC_ESCAPE -> {
                if (cp == '\\'.code) {
                    finishOsc()
                    state = ParserState.GROUND
                } else {
                    oscBuf.append('\u001B')
                    if (cp == 0x07) {
                        finishOsc()
                        state = ParserState.GROUND
                    } else {
                        oscBuf.appendCodePoint(cp)
                        state = ParserState.OSC_STRING
                    }
                }
            }
        }
    }

    private fun handleGround(cp: Int) {
        when (cp) {
            0x1B -> state = ParserState.ESCAPE
            0x0D -> { // CR
                cursorCol = 0
                pendingWrap = false
            }
            0x0A, 0x0B, 0x0C -> lineFeed()
            0x08 -> { // BS
                pendingWrap = false
                if (cursorCol > 0) cursorCol--
            }
            0x09 -> { // HT
                pendingWrap = false
                val nextStop = ((cursorCol / 8) + 1) * 8
                cursorCol = min(nextStop, cols - 1)
            }
            0x07, 0x00, 0x0E, 0x0F -> Unit // BEL / NUL / SO / SI
            else -> if (cp >= 0x20) printCodePoint(cp)
        }
    }

    private fun handleEscape(cp: Int) {
        when (cp) {
            '['.code -> {
                csiBuf.setLength(0)
                state = ParserState.CSI_ENTRY
            }
            ']'.code -> {
                oscBuf.setLength(0)
                state = ParserState.OSC_STRING
            }
            '('.code, ')'.code -> state = ParserState.ESCAPE_CHARSET
            '7'.code -> {
                saveCursor()
                state = ParserState.GROUND
            }
            '8'.code -> {
                restoreCursor()
                state = ParserState.GROUND
            }
            'D'.code -> {
                lineFeed()
                state = ParserState.GROUND
            }
            'E'.code -> {
                cursorCol = 0
                lineFeed()
                state = ParserState.GROUND
            }
            'M'.code -> {
                reverseIndex()
                state = ParserState.GROUND
            }
            'c'.code -> {
                resetTerminal()
                state = ParserState.GROUND
            }
            else -> state = ParserState.GROUND
        }
    }

    private fun handleCsi(cp: Int) {
        when {
            cp == 0x1B -> state = ParserState.ESCAPE
            cp in 0x40..0x7E -> {
                dispatchCsi(csiBuf.toString(), cp.toChar())
                state = ParserState.GROUND
            }
            cp in 0x20..0x3F -> {
                if (csiBuf.length < 128) csiBuf.appendCodePoint(cp)
            }
            else -> state = ParserState.GROUND
        }
    }

    private fun handleOsc(cp: Int) {
        when (cp) {
            0x07 -> {
                finishOsc()
                state = ParserState.GROUND
            }
            0x1B -> state = ParserState.OSC_ESCAPE
            else -> if (oscBuf.length < 512) oscBuf.appendCodePoint(cp)
        }
    }

    private fun finishOsc() {
        val raw = oscBuf.toString()
        val semi = raw.indexOf(';')
        if (semi > 0) {
            val code = raw.substring(0, semi)
            if (code == "0" || code == "2") {
                title = raw.substring(semi + 1)
            }
        }
        oscBuf.setLength(0)
    }

    private fun dispatchCsi(rawParams: String, finalChar: Char) {
        val isPrivate = rawParams.startsWith("?")
        val clean = if (isPrivate) rawParams.substring(1) else rawParams
        val params = if (clean.isEmpty()) {
            emptyList()
        } else {
            clean.split(';', ':').map { it.toIntOrNull() ?: 0 }
        }
        fun p(index: Int, defaultVal: Int): Int {
            val v = params.getOrNull(index) ?: 0
            return if (v == 0) defaultVal else v
        }

        if (isPrivate) {
            when (finalChar) {
                'h' -> params.forEach { setPrivateMode(it, true) }
                'l' -> params.forEach { setPrivateMode(it, false) }
            }
            return
        }

        when (finalChar) {
            'A' -> { cursorRow = (cursorRow - p(0, 1)).coerceAtLeast(scrollTop); pendingWrap = false }
            'B' -> { cursorRow = (cursorRow + p(0, 1)).coerceAtMost(scrollBottom); pendingWrap = false }
            'C' -> { cursorCol = (cursorCol + p(0, 1)).coerceAtMost(cols - 1); pendingWrap = false }
            'D' -> { cursorCol = (cursorCol - p(0, 1)).coerceAtLeast(0); pendingWrap = false }
            'E' -> { cursorRow = (cursorRow + p(0, 1)).coerceAtMost(rows - 1); cursorCol = 0; pendingWrap = false }
            'F' -> { cursorRow = (cursorRow - p(0, 1)).coerceAtLeast(0); cursorCol = 0; pendingWrap = false }
            'G' -> { cursorCol = (p(0, 1) - 1).coerceIn(0, cols - 1); pendingWrap = false }
            'd' -> { cursorRow = (p(0, 1) - 1).coerceIn(0, rows - 1); pendingWrap = false }
            'H', 'f' -> {
                cursorRow = (p(0, 1) - 1).coerceIn(0, rows - 1)
                cursorCol = (p(1, 1) - 1).coerceIn(0, cols - 1)
                pendingWrap = false
            }
            'J' -> eraseDisplay(params.getOrNull(0) ?: 0)
            'K' -> eraseLine(params.getOrNull(0) ?: 0)
            'X' -> {
                val count = p(0, 1)
                activeScreen[cursorRow].clearRange(cursorCol, cursorCol + count, curFg, curBg)
            }
            'L' -> insertLines(p(0, 1))
            'M' -> deleteLines(p(0, 1))
            '@' -> insertChars(p(0, 1))
            'P' -> deleteChars(p(0, 1))
            'S' -> scrollUp(p(0, 1))
            'T' -> scrollDown(p(0, 1))
            'r' -> {
                val top = (p(0, 1) - 1).coerceIn(0, rows - 1)
                val bottom = (p(1, rows) - 1).coerceIn(0, rows - 1)
                if (top < bottom) {
                    scrollTop = top
                    scrollBottom = bottom
                } else {
                    scrollTop = 0
                    scrollBottom = rows - 1
                }
                cursorRow = 0
                cursorCol = 0
                pendingWrap = false
            }
            's' -> saveCursor()
            'u' -> restoreCursor()
            'm' -> applySgr(if (params.isEmpty()) listOf(0) else params)
            'n' -> {
                if ((params.getOrNull(0) ?: 0) == 6) {
                    val reply = "\u001B[${cursorRow + 1};${cursorCol + 1}R"
                    onDeviceResponse?.invoke(reply.toByteArray(Charsets.US_ASCII))
                }
            }
        }
    }

    private fun setPrivateMode(mode: Int, enabled: Boolean) {
        when (mode) {
            1 -> applicationCursorKeys = enabled
            25 -> cursorVisible = enabled
            2004 -> bracketedPaste = enabled
            47, 1047, 1049 -> {
                if (enabled && !isAltScreen) {
                    altSavedRow = cursorRow
                    altSavedCol = cursorCol
                    isAltScreen = true
                    for (row in altScreen) row.clearRange(0, cols)
                    cursorRow = 0
                    cursorCol = 0
                    scrollTop = 0
                    scrollBottom = rows - 1
                    pendingWrap = false
                } else if (!enabled && isAltScreen) {
                    isAltScreen = false
                    cursorRow = altSavedRow.coerceIn(0, rows - 1)
                    cursorCol = altSavedCol.coerceIn(0, cols - 1)
                    scrollTop = 0
                    scrollBottom = rows - 1
                    pendingWrap = false
                }
            }
        }
    }

    private fun printCodePoint(cp: Int) {
        val w = charWidth(cp)
        if (w == 0) return

        if (pendingWrap || cursorCol >= cols) {
            cursorCol = 0
            lineFeed()
            pendingWrap = false
        }
        if (w == 2 && cursorCol == cols - 1) {
            activeScreen[cursorRow].clearRange(cursorCol, cols, curFg, curBg)
            cursorCol = 0
            lineFeed()
        }

        val row = activeScreen[cursorRow]
        // Clear remnants if overwriting half of a previous wide char
        if (row.widths[cursorCol].toInt() == 0 && cursorCol > 0) {
            row.codePoints[cursorCol - 1] = ' '.code
            row.widths[cursorCol - 1] = 1
        }
        if (cursorCol + 1 < cols && row.widths[cursorCol].toInt() == 2) {
            row.codePoints[cursorCol + 1] = ' '.code
            row.widths[cursorCol + 1] = 1
        }

        row.codePoints[cursorCol] = cp
        row.widths[cursorCol] = w.toByte()
        row.fg[cursorCol] = curFg
        row.bg[cursorCol] = curBg
        row.flags[cursorCol] = curFlags

        if (w == 2 && cursorCol + 1 < cols) {
            val next = cursorCol + 1
            if (row.widths[next].toInt() == 2 && next + 1 < cols) {
                row.codePoints[next + 1] = ' '.code
                row.widths[next + 1] = 1
            }
            row.codePoints[next] = 0
            row.widths[next] = 0
            row.fg[next] = curFg
            row.bg[next] = curBg
            row.flags[next] = curFlags
        }

        if (cursorCol + w >= cols) {
            cursorCol = cols - 1
            pendingWrap = true
        } else {
            cursorCol += w
        }
    }

    private fun lineFeed() {
        pendingWrap = false
        if (cursorRow == scrollBottom) {
            scrollUp(1)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
    }

    private fun reverseIndex() {
        pendingWrap = false
        if (cursorRow == scrollTop) {
            scrollDown(1)
        } else if (cursorRow > 0) {
            cursorRow--
        }
    }

    private fun scrollUp(count: Int) {
        val screen = activeScreen
        val n = count.coerceIn(1, (scrollBottom - scrollTop + 1).coerceAtLeast(1))
        repeat(n) {
            val evicted = screen.removeAt(scrollTop)
            if (!isAltScreen && scrollTop == 0) {
                pushScrollbackRow(evicted.render())
            }
            screen.add(scrollBottom, GridRow(cols))
        }
    }

    private fun scrollDown(count: Int) {
        val screen = activeScreen
        val n = count.coerceIn(1, (scrollBottom - scrollTop + 1).coerceAtLeast(1))
        repeat(n) {
            screen.removeAt(scrollBottom)
            screen.add(scrollTop, GridRow(cols))
        }
    }

    private fun pushScrollbackRow(row: RenderedTerminalRow) {
        if (maxScrollback <= 0) return
        if (scrollback.size >= maxScrollback) scrollback.removeFirst()
        scrollback.addLast(row)
    }

    private fun eraseDisplay(mode: Int) {
        val screen = activeScreen
        when (mode) {
            0 -> {
                screen[cursorRow].clearRange(cursorCol, cols, curFg, curBg)
                for (r in (cursorRow + 1) until rows) screen[r].clearRange(0, cols, curFg, curBg)
            }
            1 -> {
                for (r in 0 until cursorRow) screen[r].clearRange(0, cols, curFg, curBg)
                screen[cursorRow].clearRange(0, cursorCol + 1, curFg, curBg)
            }
            2 -> {
                for (r in 0 until rows) screen[r].clearRange(0, cols, curFg, curBg)
            }
            3 -> {
                for (r in 0 until rows) screen[r].clearRange(0, cols, curFg, curBg)
                if (!isAltScreen) scrollback.clear()
            }
        }
    }

    private fun eraseLine(mode: Int) {
        val row = activeScreen[cursorRow]
        when (mode) {
            0 -> row.clearRange(cursorCol, cols, curFg, curBg)
            1 -> row.clearRange(0, cursorCol + 1, curFg, curBg)
            2 -> row.clearRange(0, cols, curFg, curBg)
        }
    }

    private fun insertLines(count: Int) {
        if (cursorRow !in scrollTop..scrollBottom) return
        val screen = activeScreen
        val n = count.coerceIn(1, scrollBottom - cursorRow + 1)
        repeat(n) {
            screen.removeAt(scrollBottom)
            screen.add(cursorRow, GridRow(cols))
        }
    }

    private fun deleteLines(count: Int) {
        if (cursorRow !in scrollTop..scrollBottom) return
        val screen = activeScreen
        val n = count.coerceIn(1, scrollBottom - cursorRow + 1)
        repeat(n) {
            screen.removeAt(cursorRow)
            screen.add(scrollBottom, GridRow(cols))
        }
    }

    private fun insertChars(count: Int) {
        val row = activeScreen[cursorRow]
        val n = count.coerceIn(1, cols - cursorCol)
        for (c in (cols - 1) downTo (cursorCol + n)) {
            row.codePoints[c] = row.codePoints[c - n]
            row.widths[c] = row.widths[c - n]
            row.fg[c] = row.fg[c - n]
            row.bg[c] = row.bg[c - n]
            row.flags[c] = row.flags[c - n]
        }
        row.clearRange(cursorCol, cursorCol + n, curFg, curBg)
    }

    private fun deleteChars(count: Int) {
        val row = activeScreen[cursorRow]
        val n = count.coerceIn(1, cols - cursorCol)
        for (c in cursorCol until (cols - n)) {
            row.codePoints[c] = row.codePoints[c + n]
            row.widths[c] = row.widths[c + n]
            row.fg[c] = row.fg[c + n]
            row.bg[c] = row.bg[c + n]
            row.flags[c] = row.flags[c + n]
        }
        row.clearRange(cols - n, cols, curFg, curBg)
    }

    private fun saveCursor() {
        savedRow = cursorRow
        savedCol = cursorCol
        savedFg = curFg
        savedBg = curBg
        savedFlags = curFlags
    }

    private fun restoreCursor() {
        cursorRow = savedRow.coerceIn(0, rows - 1)
        cursorCol = savedCol.coerceIn(0, cols - 1)
        curFg = savedFg
        curBg = savedBg
        curFlags = savedFlags
        pendingWrap = false
    }

    private fun resetTerminal() {
        isAltScreen = false
        for (r in mainScreen) r.clearRange(0, cols)
        for (r in altScreen) r.clearRange(0, cols)
        cursorRow = 0
        cursorCol = 0
        scrollTop = 0
        scrollBottom = rows - 1
        curFg = COLOR_DEFAULT
        curBg = COLOR_DEFAULT
        curFlags = 0
        cursorVisible = true
        applicationCursorKeys = false
        bracketedPaste = false
        pendingWrap = false
        state = ParserState.GROUND
    }

    private fun applySgr(params: List<Int>) {
        var i = 0
        while (i < params.size) {
            when (val code = params[i]) {
                0 -> {
                    curFg = COLOR_DEFAULT
                    curBg = COLOR_DEFAULT
                    curFlags = 0
                }
                1 -> curFlags = curFlags or TermStyleFlags.BOLD
                2 -> curFlags = curFlags or TermStyleFlags.DIM
                3 -> curFlags = curFlags or TermStyleFlags.ITALIC
                4 -> curFlags = curFlags or TermStyleFlags.UNDERLINE
                7 -> curFlags = curFlags or TermStyleFlags.INVERSE
                22 -> curFlags = curFlags and (TermStyleFlags.BOLD or TermStyleFlags.DIM).inv()
                23 -> curFlags = curFlags and TermStyleFlags.ITALIC.inv()
                24 -> curFlags = curFlags and TermStyleFlags.UNDERLINE.inv()
                27 -> curFlags = curFlags and TermStyleFlags.INVERSE.inv()
                in 30..37 -> curFg = STANDARD_PALETTE[code - 30]
                39 -> curFg = COLOR_DEFAULT
                in 40..47 -> curBg = STANDARD_PALETTE[code - 40]
                49 -> curBg = COLOR_DEFAULT
                in 90..97 -> curFg = BRIGHT_PALETTE[code - 90]
                in 100..107 -> curBg = BRIGHT_PALETTE[code - 100]
                38, 48 -> {
                    val isFg = code == 38
                    val mode = params.getOrNull(i + 1)
                    if (mode == 5 && i + 2 < params.size) {
                        val color = xterm256ToArgb(params[i + 2].coerceIn(0, 255))
                        if (isFg) curFg = color else curBg = color
                        i += 2
                    } else if (mode == 2 && i + 4 < params.size) {
                        val r = params[i + 2].coerceIn(0, 255)
                        val g = params[i + 3].coerceIn(0, 255)
                        val b = params[i + 4].coerceIn(0, 255)
                        val color = 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
                        if (isFg) curFg = color else curBg = color
                        i += 4
                    }
                }
            }
            i++
        }
    }

    companion object {
        const val DEFAULT_MAX_SCROLLBACK = 2000
        const val COLOR_DEFAULT = -1L

        private val STANDARD_PALETTE = longArrayOf(
            0xFF1E293BL, // black
            0xFFF87171L, // red
            0xFF4ADE80L, // green
            0xFFFBBF24L, // yellow
            0xFF60A5FAL, // blue
            0xFFC084FCL, // magenta
            0xFF2DD4BFL, // cyan
            0xFFE2E8F0L  // white
        )

        private val BRIGHT_PALETTE = longArrayOf(
            0xFF64748BL,
            0xFFFCA5A5L,
            0xFF86EFACL,
            0xFFFDE047L,
            0xFF93C5FDL,
            0xFFD8B4FEL,
            0xFF5EEAD4L,
            0xFFF8FAFCL
        )

        fun xterm256ToArgb(idx: Int): Long {
            if (idx < 8) return STANDARD_PALETTE[idx]
            if (idx < 16) return BRIGHT_PALETTE[idx - 8]
            if (idx < 232) {
                val n = idx - 16
                val rIdx = n / 36
                val gIdx = (n % 36) / 6
                val bIdx = n % 6
                val r = if (rIdx == 0) 0 else rIdx * 40 + 55
                val g = if (gIdx == 0) 0 else gIdx * 40 + 55
                val b = if (bIdx == 0) 0 else bIdx * 40 + 55
                return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            }
            val gray = 8 + (idx - 232) * 10
            return 0xFF000000L or (gray.toLong() shl 16) or (gray.toLong() shl 8) or gray.toLong()
        }

        fun charWidth(cp: Int): Int {
            if (cp == 0 || cp < 0x20 || cp == 0x7F) return 0
            if (cp in 0x0300..0x036F || cp in 0xFE00..0xFE0F || cp in 0x200B..0x200D) return 0
            if (cp in 0x1100..0x115F ||
                cp in 0x2E80..0xA4CF ||
                cp in 0xAC00..0xD7A3 ||
                cp in 0xF900..0xFAFF ||
                cp in 0xFE10..0xFE19 ||
                cp in 0xFE30..0xFE6F ||
                cp in 0xFF01..0xFF60 ||
                cp in 0xFFE0..0xFFE6 ||
                cp in 0x20000..0x2FFFD ||
                cp in 0x30000..0x3FFFD ||
                cp in 0x1F300..0x1FAFF ||
                cp in 0x2600..0x27BF
            ) {
                return 2
            }
            return 1
        }
    }
}
