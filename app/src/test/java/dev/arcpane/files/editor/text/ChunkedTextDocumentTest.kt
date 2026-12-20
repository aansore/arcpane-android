package dev.arcpane.files.editor.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChunkedTextDocumentTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun splitsLargeFileAcrossNewlineAlignedChunksSearchesAndStitches() {
        val content = buildString {
            for (i in 1..600) {
                append("line-%04d: ArcPane chunk test payload %02d\n".format(i, i % 97))
            }
        }
        val file = tempFolder.newFile("large.log").apply { writeText(content) }
        val doc = ChunkedTextDocument(file, chunkSizeBytes = 4096)

        assertTrue(doc.isMultiChunk)
        assertTrue(doc.chunkCount >= 5)
        assertEquals(600, doc.totalLines)

        val targetChunk = doc.findChunkForLine(450)
        assertTrue(450 in targetChunk.firstLineOneBased..targetChunk.lastLineOneBased)

        val matches = doc.searchAllChunks("line-0450", SupportedEncoding.UTF_8, caseSensitive = true, useRegex = false)
        assertEquals(1, matches.size)
        assertEquals(450, matches.first().lineOneBased)
        assertEquals(targetChunk.index, matches.first().chunkIndex)

        // Override chunk 1 and verify byte-exact stitched output
        val origChunk1 = doc.loadChunkBytes(1).decodeToString()
        val modifiedChunk1 = origChunk1.replaceFirst("ArcPane", "MODIFIED")
        doc.setChunkOverride(1, modifiedChunk1.toByteArray(Charsets.UTF_8))
        assertTrue(doc.isChunkDirty(1))

        val stitched = tempFolder.newFile("stitched.log")
        doc.writeStitchedFile(stitched)
        assertEquals(content.replaceFirst("ArcPane", "ArcPane").replace(origChunk1, modifiedChunk1), stitched.readText())
    }
}
