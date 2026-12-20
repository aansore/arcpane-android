package dev.arcpane.files.vfs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MimeTypeResolverTest {
    @Test
    fun resolvesCommonMimeTypes() {
        assertEquals("inode/directory", MimeTypeResolver.resolve("Download", isDirectory = true))
        assertEquals("text/x-kotlin", MimeTypeResolver.resolve("MainActivity.kt"))
        assertEquals("application/json", MimeTypeResolver.resolve("config.json"))
        assertEquals("application/x-tar", MimeTypeResolver.resolve("backup.tar.gz"))
        assertEquals("image/png", MimeTypeResolver.resolve("photo.PNG"))
        assertEquals("application/octet-stream", MimeTypeResolver.resolve("unknownfile"))
    }

    @Test
    fun detectsArchivesAndText() {
        assertTrue(MimeTypeResolver.isBrowseableArchive("mod.zip"))
        assertTrue(MimeTypeResolver.isBrowseableArchive("bundle.tar.xz"))
        assertTrue(MimeTypeResolver.isBrowseableArchive("dump.7z"))
        assertTrue(MimeTypeResolver.isBrowseableArchive("pack.rar"))
        assertFalse(MimeTypeResolver.isBrowseableArchive("notes.txt"))

        val node = FileNode(
            uri = "local:///tmp/build.prop",
            path = "/tmp/build.prop",
            name = "build.prop",
            isDirectory = false,
            size = 100L,
            lastModified = 0L,
            mimeType = MimeTypeResolver.resolve("build.prop"),
            scheme = FileScheme.LOCAL
        )
        assertTrue(MimeTypeResolver.isLikelyText(node))
        assertFalse(MimeTypeResolver.isImage(node))
    }
}
