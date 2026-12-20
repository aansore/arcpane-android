package dev.arcpane.files.editor.text

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

data class TextMatch(
    val lineIndex: Int,
    val startCol: Int,
    val endCol: Int
)

/**
 * Line-based mutable document engine with bounded Undo/Redo stack and regex Search/Replace.
 */
class TextDocumentEngine(
    initialText: String = "",
    encoding: SupportedEncoding = SupportedEncoding.UTF_8,
    lineEnding: LineEnding = LineEnding.LF,
    var includeBom: Boolean = false,
    private val maxUndoDepth: Int = 100
) {
    private data class Snapshot(
        val lines: List<String>,
        val lineEnding: LineEnding
    )

    private var _lines: MutableList<String> = splitLines(initialText).toMutableList()
    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var savedSnapshot = Snapshot(_lines.toList(), lineEnding)

    var encoding: SupportedEncoding = encoding
        private set

    var lineEnding: LineEnding = lineEnding
        private set

    val lines: List<String>
        get() = _lines

    val lineCount: Int
        get() = _lines.size

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val isDirty: Boolean
        get() = Snapshot(_lines, lineEnding) != savedSnapshot

    fun fullText(): String = _lines.joinToString("\n")

    fun encodeBytes(): ByteArray = TextEncoding.encode(fullText(), encoding, lineEnding, includeBom)

    fun loadText(text: String, newEncoding: SupportedEncoding, newLineEnding: LineEnding, hadBom: Boolean) {
        _lines = splitLines(text).toMutableList()
        encoding = newEncoding
        lineEnding = newLineEnding
        includeBom = hadBom
        undoStack.clear()
        redoStack.clear()
        savedSnapshot = Snapshot(_lines.toList(), newLineEnding)
    }

    fun markSaved() {
        savedSnapshot = Snapshot(_lines.toList(), lineEnding)
    }

    fun setEncodingOnly(newEncoding: SupportedEncoding) {
        encoding = newEncoding
    }

    fun setLineEnding(newLineEnding: LineEnding) {
        if (lineEnding == newLineEnding) return
        pushUndo()
        lineEnding = newLineEnding
    }

    fun updateLine(index: Int, newContent: String): Int {
        if (index !in _lines.indices) return index
        if (_lines[index] == newContent) return index
        pushUndo()
        if (newContent.contains('\n')) {
            val parts = newContent.replace("\r\n", "\n").split('\n')
            _lines.removeAt(index)
            _lines.addAll(index, parts)
            return index + parts.lastIndex
        } else {
            _lines[index] = newContent
            return index
        }
    }

    fun insertLineBelow(index: Int, text: String = ""): Int {
        val insertAt = (index + 1).coerceIn(0, _lines.size)
        pushUndo()
        _lines.add(insertAt, text)
        return insertAt
    }

    fun mergeWithPreviousLine(index: Int): Int {
        if (index <= 0 || index >= _lines.size) return index
        pushUndo()
        val prev = _lines[index - 1]
        _lines[index - 1] = prev + _lines[index]
        _lines.removeAt(index)
        return index - 1
    }

    fun deleteLine(index: Int) {
        if (index !in _lines.indices) return
        pushUndo()
        if (_lines.size == 1) {
            _lines[0] = ""
        } else {
            _lines.removeAt(index)
        }
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(Snapshot(_lines.toList(), lineEnding))
        val prev = undoStack.removeLast()
        _lines = prev.lines.toMutableList()
        lineEnding = prev.lineEnding
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(Snapshot(_lines.toList(), lineEnding))
        val next = redoStack.removeLast()
        _lines = next.lines.toMutableList()
        lineEnding = next.lineEnding
        return true
    }

    fun findAll(query: String, caseSensitive: Boolean, useRegex: Boolean): List<TextMatch> {
        if (query.isEmpty()) return emptyList()
        val pattern = compilePattern(query, caseSensitive, useRegex) ?: return emptyList()
        val matches = mutableListOf<TextMatch>()
        _lines.forEachIndexed { lineIdx, line ->
            val matcher = pattern.matcher(line)
            while (matcher.find()) {
                if (matcher.end() > matcher.start()) {
                    matches += TextMatch(lineIdx, matcher.start(), matcher.end())
                } else {
                    break
                }
            }
        }
        return matches
    }

    fun replaceMatch(
        match: TextMatch,
        query: String,
        replacement: String,
        caseSensitive: Boolean,
        useRegex: Boolean
    ): Boolean {
        if (match.lineIndex !in _lines.indices) return false
        val line = _lines[match.lineIndex]
        if (match.startCol < 0 || match.endCol > line.length || match.startCol >= match.endCol) return false

        val replacedSegment = if (useRegex) {
            val pattern = compilePattern(query, caseSensitive, true) ?: return false
            val sub = line.substring(match.startCol, match.endCol)
            runCatching { pattern.matcher(sub).replaceFirst(replacement) }.getOrDefault(replacement)
        } else {
            replacement
        }

        pushUndo()
        val next = line.substring(0, match.startCol) + replacedSegment + line.substring(match.endCol)
        if (next.contains('\n')) {
            val parts = next.replace("\r\n", "\n").split('\n')
            _lines.removeAt(match.lineIndex)
            _lines.addAll(match.lineIndex, parts)
        } else {
            _lines[match.lineIndex] = next
        }
        return true
    }

    fun replaceAll(
        query: String,
        replacement: String,
        caseSensitive: Boolean,
        useRegex: Boolean
    ): Int {
        if (query.isEmpty()) return 0
        val pattern = compilePattern(query, caseSensitive, useRegex) ?: return 0
        var totalReplaced = 0
        val newLines = mutableListOf<String>()
        for (line in _lines) {
            val matcher = pattern.matcher(line)
            var countInLine = 0
            val sb = StringBuffer()
            while (matcher.find()) {
                countInLine++
                if (useRegex) {
                    runCatching { matcher.appendReplacement(sb, replacement) }
                        .onFailure { matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(replacement)) }
                } else {
                    matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(replacement))
                }
            }
            if (countInLine > 0) {
                matcher.appendTail(sb)
                totalReplaced += countInLine
                newLines.addAll(sb.toString().replace("\r\n", "\n").split('\n'))
            } else {
                newLines.add(line)
            }
        }
        if (totalReplaced > 0) {
            pushUndo()
            _lines = newLines
        }
        return totalReplaced
    }

    private fun pushUndo() {
        undoStack.addLast(Snapshot(_lines.toList(), lineEnding))
        while (undoStack.size > maxUndoDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun compilePattern(query: String, caseSensitive: Boolean, useRegex: Boolean): Pattern? {
        val flags = if (caseSensitive) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        val expr = if (useRegex) query else Pattern.quote(query)
        return try {
            Pattern.compile(expr, flags)
        } catch (_: PatternSyntaxException) {
            null
        }
    }

    companion object {
        fun splitLines(text: String): List<String> {
            if (text.isEmpty()) return listOf("")
            return text.replace("\r\n", "\n").split('\n')
        }
    }
}
