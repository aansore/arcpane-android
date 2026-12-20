package dev.arcpane.files.vfs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VfsUriTest {
    @Test
    fun parseAndBuildLocalUri() {
        val uri = VfsUri.local("/storage/emulated/0/Download/")
        assertEquals("local:///storage/emulated/0/Download", uri)
        val parsed = VfsUri.parse(uri)
        assertEquals(FileScheme.LOCAL, parsed.scheme)
        assertEquals("/storage/emulated/0/Download", parsed.path)
        assertEquals("Download", VfsUri.name(uri))
        assertEquals("local:///storage/emulated/0", VfsUri.parent(uri))
    }

    @Test
    fun normalizeRelativeSegments() {
        assertEquals("/a/c", VfsUri.normalizePath("/a/b/../c/./"))
        assertEquals("/", VfsUri.normalizePath("/../../"))
        assertEquals("root:///system/build.prop", VfsUri.root("//system/./build.prop"))
    }

    @Test
    fun archiveUriRoundTrip() {
        val container = VfsUri.local("/sdcard/test archive.zip")
        val uri = VfsUri.archive(container, "/dir/hello world.txt")
        val parsed = VfsUri.parse(uri)
        assertEquals(FileScheme.ARCHIVE, parsed.scheme)
        assertEquals(container, parsed.archiveContainerUri)
        assertEquals("/dir/hello world.txt", parsed.path)
        assertEquals("hello world.txt", VfsUri.name(uri))
        assertEquals(VfsUri.archive(container, "/dir"), VfsUri.parent(uri))
        assertEquals(VfsUri.local("/sdcard"), VfsUri.parent(VfsUri.archive(container, "/")))
    }

    @Test
    fun remoteUriRoundTrip() {
        val sftp = VfsUri.remote(FileScheme.SFTP, "conn-1", "/etc/ssh")
        assertEquals("sftp://conn-1/etc/ssh", sftp)
        val parsed = VfsUri.parse(sftp)
        assertEquals(FileScheme.SFTP, parsed.scheme)
        assertEquals("conn-1", parsed.connectionId)
        assertEquals("/etc/ssh", parsed.path)
        assertEquals("sftp://conn-1/etc/ssh/sshd_config", VfsUri.child(sftp, "sshd_config"))
        assertEquals("sftp://conn-1/etc/hosts", VfsUri.replaceName("sftp://conn-1/etc/ssh", "hosts"))
        assertNull(VfsUri.parent("sftp://conn-1/"))
    }
}
