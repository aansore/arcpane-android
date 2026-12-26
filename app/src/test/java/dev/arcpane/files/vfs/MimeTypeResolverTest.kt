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
        assertEquals(null, MimeTypeResolver.mediaKind(node))
    }

    @Test
    fun classifiesMultiFormatMediaFiles() {
        fun fileNode(name: String) = FileNode(
            uri = "local:///tmp/$name",
            path = "/tmp/$name",
            name = name,
            isDirectory = false,
            size = 1024L,
            lastModified = 0L,
            mimeType = MimeTypeResolver.resolve(name),
            scheme = FileScheme.LOCAL
        )

        val images = listOf("a.png", "b.JPG", "c.gif", "d.webp", "e.svg", "f.heic", "g.avif", "h.tiff", "i.dng")
        for (name in images) {
            val n = fileNode(name)
            assertTrue("Expected image for $name", MimeTypeResolver.isImage(n))
            assertEquals(MediaKind.IMAGE, MimeTypeResolver.mediaKind(n))
        }

        val videos = listOf("a.mp4", "b.m4v", "c.mkv", "d.webm", "e.avi", "f.mov", "g.3gp", "h.flv", "i.mpeg", "j.ts")
        for (name in videos) {
            val n = fileNode(name)
            assertTrue("Expected video for $name", MimeTypeResolver.isVideo(n))
            assertEquals(MediaKind.VIDEO, MimeTypeResolver.mediaKind(n))
        }

        val audios = listOf("a.mp3", "b.wav", "c.flac", "d.ogg", "e.opus", "f.m4a", "g.aac", "h.amr", "i.ac3", "j.mka")
        for (name in audios) {
            val n = fileNode(name)
            assertTrue("Expected audio for $name", MimeTypeResolver.isAudio(n))
            assertEquals(MediaKind.AUDIO, MimeTypeResolver.mediaKind(n))
        }

        val dirNode = fileNode("video.mp4").copy(isDirectory = true, mimeType = MimeTypeResolver.DIRECTORY)
        assertEquals(null, MimeTypeResolver.mediaKind(dirNode))
        assertFalse(MimeTypeResolver.isVideo(dirNode))
    }
}
