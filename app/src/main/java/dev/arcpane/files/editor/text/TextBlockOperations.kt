package dev.arcpane.files.editor.text

data class BlockEditResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int
)

data class CursorPosition(
    val lineOneBased: Int,
    val columnOneBased: Int
)

/**
 * Pure Kotlin block selection, line duplication, indent/outdent, and cursor coordinate helpers.
 */
object TextBlockOperations {

    fun cursorLineAndColumn(text: String, offset: Int, firstLineOffset: Int = 1): CursorPosition {
        val safe = offset.coerceIn(0, text.length)
        var line = firstLineOffset
        var lastNewline = -1
        for (i in 0 until safe) {
            if (text[i] == '\n') {
                line++
                lastNewline = i
            }
        }
        return CursorPosition(lineOneBased = line, columnOneBased = safe - lastNewline)
    }

    fun expandSelectionToFullLines(text: String, start: Int, end: Int): IntRange {
        val lo = minOf(start, end).coerceIn(0, text.length)
        val hi = maxOf(start, end).coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (lo - 1).coerceAtLeast(0)).let {
            if (lo == 0 || it < 0) 0 else it + 1
        }
        val effectiveHi = if (hi > lo && hi > 0 && text[hi - 1] == '\n') hi - 1 else hi
        val lineEnd = text.indexOf('\n', effectiveHi).let {
            if (it < 0) text.length else it
        }
        return lineStart..lineEnd
    }

    fun duplicateSelectedLines(text: String, start: Int, end: Int): BlockEditResult {
        val range = expandSelectionToFullLines(text, start, end)
        val block = text.substring(range.first, range.last)
        val insertion = "\n$block"
        val updated = text.substring(0, range.last) + insertion + text.substring(range.last)
        val newStart = range.last + 1
        val newEnd = newStart + block.length
        return BlockEditResult(updated, newStart, newEnd)
    }

    fun indentLines(text: String, start: Int, end: Int, indent: String = "    "): BlockEditResult {
        val range = expandSelectionToFullLines(text, start, end)
        val block = text.substring(range.first, range.last)
        val indented = block.split('\n').joinToString("\n") { indent + it }
        val updated = text.substring(0, range.first) + indented + text.substring(range.last)
        return BlockEditResult(updated, range.first, range.first + indented.length)
    }

    fun outdentLines(text: String, start: Int, end: Int, indentWidth: Int = 4): BlockEditResult {
        val range = expandSelectionToFullLines(text, start, end)
        val block = text.substring(range.first, range.last)
        val outdented = block.split('\n').joinToString("\n") { line ->
            when {
                line.startsWith("\t") -> line.substring(1)
                else -> {
                    var remove = 0
                    while (remove < indentWidth && remove < line.length && line[remove] == ' ') {
                        remove++
                    }
                    line.substring(remove)
                }
            }
        }
        val updated = text.substring(0, range.first) + outdented + text.substring(range.last)
        return BlockEditResult(updated, range.first, range.first + outdented.length)
    }
}
