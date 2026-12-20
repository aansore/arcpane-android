package dev.arcpane.files.editor.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextBlockOperationsTest {
    @Test
    fun cursorExpandDuplicateIndentAndOutdent() {
        val sample = "alpha\nbeta\ngamma"
        val pos = TextBlockOperations.cursorLineAndColumn(sample, 8, firstLineOffset = 1)
        assertEquals(2, pos.lineOneBased)
        assertEquals(3, pos.columnOneBased)

        val expanded = TextBlockOperations.expandSelectionToFullLines(sample, 7, 13)
        assertEquals("beta\ngamma", sample.substring(expanded.first, expanded.last))

        val dup = TextBlockOperations.duplicateSelectedLines(sample, 7, 9)
        assertEquals("alpha\nbeta\nbeta\ngamma", dup.text)

        val ind = TextBlockOperations.indentLines(sample, 0, 8, "  ")
        assertEquals("  alpha\n  beta\ngamma", ind.text)

        val out = TextBlockOperations.outdentLines(ind.text, 0, ind.selectionEnd, 2)
        assertEquals(sample, out.text)
    }
}
