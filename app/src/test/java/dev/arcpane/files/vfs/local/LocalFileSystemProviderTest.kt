package dev.arcpane.files.vfs.local

import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalFileSystemProviderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val provider = LocalFileSystemProvider()

    @Test
    fun crudRenameAndDirectorySize() = runTest {
        val rootUri = VfsUri.local(tempFolder.root.absolutePath)
        val subDirUri = VfsUri.child(rootUri, "sub")
        provider.createDirectory(subDirUri)
        assertTrue(provider.exists(subDirUri))

        val fileUri = VfsUri.child(subDirUri, "hello.txt")
        provider.openOutputStream(fileUri).use { it.write("ArcPane!".toByteArray()) }

        val listing = provider.list(subDirUri)
        assertEquals(1, listing.size)
        assertEquals("hello.txt", listing.first().name)
        assertEquals(8L, listing.first().size)

        val renamed = provider.rename(fileUri, "world.txt")
        assertEquals("world.txt", renamed.name)
        assertFalse(provider.exists(fileUri))
        assertTrue(provider.exists(renamed.uri))

        val content = provider.openInputStream(renamed.uri).use { it.readBytes().decodeToString() }
        assertEquals("ArcPane!", content)

        assertEquals(8L, provider.calculateDirectorySize(rootUri))

        provider.delete(subDirUri, recursive = true)
        assertFalse(provider.exists(subDirUri))
    }

    @Test
    fun posixOctalRoundTrip() {
        val perms = LocalFileSystemProvider.octalToPosixPermissions(0b111_101_001)
        assertEquals(0b111_101_001, LocalFileSystemProvider.posixPermissionsToOctal(perms))
    }
}
