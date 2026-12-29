package dev.arcpane.files.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultOpenRulesLogicTest {
    @Test
    fun normalizesExtensionsAndCrudOperations() {
        assertEquals("pdf", DefaultOpenRulesLogic.normalizeExtension(" .PDF "))
        assertEquals("", DefaultOpenRulesLogic.normalizeExtension("   ... "))

        val initial = emptyMap<String, DefaultOpenRule>()
        val pdfRule = DefaultOpenRule(
            extension = ".PDF",
            targetType = DefaultOpenTargetType.EXTERNAL_APP,
            packageName = "com.example.reader",
            activityName = "com.example.reader.MainActivity",
            appLabel = "Reader"
        )
        val updated = DefaultOpenRulesLogic.withRule(initial, pdfRule)
        assertEquals(1, updated.size)
        assertEquals("pdf", DefaultOpenRulesLogic.findRule(updated, "PDF")?.extension)
        assertEquals("com.example.reader", DefaultOpenRulesLogic.findRule(updated, ".pdf")?.packageName)
        assertNull(DefaultOpenRulesLogic.findRule(updated, "txt"))
        assertNull(DefaultOpenRulesLogic.findRule(updated, ""))

        // Blank extension rule is ignored
        val blankIgnored = DefaultOpenRulesLogic.withRule(
            updated,
            DefaultOpenRule(extension = " . ", targetType = DefaultOpenTargetType.BUILT_IN_HEX)
        )
        assertEquals(updated, blankIgnored)

        // Overwrite existing rule
        val replaced = DefaultOpenRulesLogic.withRule(
            updated,
            DefaultOpenRule(extension = "pdf", targetType = DefaultOpenTargetType.BUILT_IN_TEXT, appLabel = "Text")
        )
        assertEquals(DefaultOpenTargetType.BUILT_IN_TEXT, DefaultOpenRulesLogic.findRule(replaced, "pdf")?.targetType)

        // Remove rule
        val removed = DefaultOpenRulesLogic.withoutExtension(replaced, ".PDF")
        assertEquals(0, removed.size)
        assertEquals(removed, DefaultOpenRulesLogic.withoutExtension(removed, "missing"))
    }
}
