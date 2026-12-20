package dev.arcpane.files.editor.hex

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HexDocumentEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pagedReadLruBoundDirtyOverlayUndoAndCrossPageSearch() {
        val totalSize = 256 * 1024 // 256KB = 64 pages of 4KB
        val raw = ByteArray(totalSize) { (it % 251).toByte() }
        // Place cross-page magic signature spanning page boundary 4094..4098
        val magic = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        System.arraycopy(magic, 0, raw, 4094, magic.size)
        // Place ASCII marker across page boundary 8190..8197
        val marker = "ArcPane!".toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(marker, 0, raw, 8190, marker.size)

        val engine = HexDocumentEngine(
            source = ByteArrayPagedByteSource(raw),
            isReadOnly = false,
            pageSize = 4096,
            maxCachedCleanPages = 8
        )

        // Read all pages and verify LRU cache stays bounded
        for (p in 0 until 64) {
            engine.readByte(p.toLong() * 4096L)
        }
        assertTrue(engine.cachedCleanPageCount <= 8)

        // Cross-page searches
        assertEquals(4094L, engine.searchHex(magic, 0L))
        assertEquals(8190L, engine.searchAscii("arcpane!", 0L, ignoreCase = true))
        assertNull(engine.searchHex(byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()), 0L))

        // Dirty byte write + undo/redo
        assertFalse(engine.isDirty)
        val orig = engine.readByte(100L)
        engine.writeByte(100L, 0x7F)
        assertTrue(engine.isDirty)
        assertEquals(1, engine.dirtyByteCount)
        assertEquals(0x7F.toByte(), engine.readByte(100L))
        assertTrue(engine.isOffsetDirty(100L))

        engine.undo()
        assertFalse(engine.isDirty)
        assertEquals(orig, engine.readByte(100L))

        engine.redo()
        assertTrue(engine.isDirty)
        assertEquals(0x7F.toByte(), engine.readByte(100L))

        // Write patched copy and assert byte-exact match
        val out = tempFolder.newFile("patched.bin")
        engine.writePatchedCopy(out)
        val expected = raw.copyOf().apply { this[100] = 0x7F }
        assertArrayEquals(expected, out.readBytes())
        engine.close()
    }

    @Test
    fun parsesHexQueryAndEnforcesReadOnly() {
        assertArrayEquals(
            byteArrayOf(0x4D, 0x5A, 0x90.toByte()),
            HexDocumentEngine.parseHexQuery("4D 5A 90")
        )
        assertArrayEquals(
            byteArrayOf(0x4D, 0x5A),
            HexDocumentEngine.parseHexQuery("4d5a")
        )
        assertNull(HexDocumentEngine.parseHexQuery("4D5"))

        val ro = HexDocumentEngine(ByteArrayPagedByteSource(byteArrayOf(1, 2, 3)), isReadOnly = true)
        try {
            ro.writeByte(0L, 9)
            fail("Expected UnsupportedOperationException for read-only hex document")
        } catch (_: UnsupportedOperationException) {
            // expected
        }
    }
}
