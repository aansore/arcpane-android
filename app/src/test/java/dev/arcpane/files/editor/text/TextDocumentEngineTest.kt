package dev.arcpane.files.editor.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDocumentEngineTest {
    @Test
    fun editUndoRedoAndRegexReplace() {
        val engine = TextDocumentEngine("alpha 123\nbeta 456\nAlpha 789")
        assertFalse(engine.isDirty)

        engine.updateLine(1, "beta 456\ngamma 000")
        assertEquals(4, engine.lineCount)
        assertTrue(engine.isDirty)
        assertTrue(engine.canUndo)

        assertTrue(engine.undo())
        assertEquals(3, engine.lineCount)
        assertTrue(engine.canRedo)
        assertTrue(engine.redo())
        assertEquals(4, engine.lineCount)

        val matches = engine.findAll("alpha", caseSensitive = false, useRegex = false)
        assertEquals(2, matches.size)

        val replaced = engine.replaceAll("\\d+", "NUM", caseSensitive = true, useRegex = true)
        assertEquals(4, replaced)
        assertEquals("alpha NUM\nbeta NUM\ngamma NUM\nAlpha NUM", engine.fullText())

        assertTrue(engine.undo())
        assertEquals("alpha 123\nbeta 456\ngamma 000\nAlpha 789", engine.fullText())

        engine.markSaved()
        assertFalse(engine.isDirty)
    }
}
