package dev.arcpane.files.vfs.archive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivePathParserTest {
    @Test
    fun synthesizesMissingIntermediateDirectories() {
        val raw = listOf(
            RawArchiveEntry("docs/guides/intro.md", false, 120L, 1000L),
            RawArchiveEntry("docs/guides/advanced.md", false, 340L, 2000L),
            RawArchiveEntry("README.txt", false, 50L, 3000L)
        )

        val rootChildren = ArchivePathParser.listChildren(raw, "/")
        assertEquals(2, rootChildren.size)
        val docs = rootChildren.first { it.name == "docs" }
        assertTrue(docs.isDirectory)
        assertEquals("/docs", docs.normalizedPath)

        val docsChildren = ArchivePathParser.listChildren(raw, "/docs")
        assertEquals(1, docsChildren.size)
        assertEquals("guides", docsChildren.first().name)
        assertTrue(docsChildren.first().isDirectory)

        val guidesChildren = ArchivePathParser.listChildren(raw, "/docs/guides")
        assertEquals(2, guidesChildren.size)
        assertNotNull(ArchivePathParser.findEntry(raw, "/docs/guides/intro.md"))
    }

    @Test
    fun preventsZipSlipTraversal() {
        assertEquals("etc/passwd", ArchivePathParser.safeRelativePath("../../etc/passwd"))
        assertEquals("a/c.txt", ArchivePathParser.safeRelativePath("./a/b/../c.txt"))
    }

    @Test
    fun detectsSupportedFormats() {
        assertEquals(ArchiveFormat.ZIP, ArchiveFormat.detect("sample.zip"))
        assertEquals(ArchiveFormat.SEVEN_Z, ArchiveFormat.detect("data.7z"))
        assertEquals(ArchiveFormat.TAR_GZ, ArchiveFormat.detect("backup.tar.gz"))
        assertEquals(ArchiveFormat.TAR_XZ, ArchiveFormat.detect("kernel.tar.xz"))
        assertEquals(ArchiveFormat.RAR, ArchiveFormat.detect("pack.rar"))
    }
}
