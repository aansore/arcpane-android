package dev.arcpane.files.vfs.remote

import dev.arcpane.files.data.RemoteConnectionRepository
import dev.arcpane.files.data.SoftwareAesGcmCipherEngine
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RemoteConnectionTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun smbPathNormalizationAndRepositoryPersistence() = runTest {
        assertEquals("", SmbFileSystemProvider.toSmbPath("/"))
        assertEquals("Media\\Movies\\demo.mkv", SmbFileSystemProvider.toSmbPath("/Media/Movies/demo.mkv"))

        val storage = tempFolder.newFile("connections.enc").apply { delete() }
        val cipher = SoftwareAesGcmCipherEngine()
        val registry = VfsRegistry()
        val repo = RemoteConnectionRepository(storage, cipher, registry)

        val conn = RemoteConnection(
            id = "nas-1",
            name = "Home NAS",
            protocol = RemoteProtocol.SMB,
            host = "192.168.1.10",
            share = "Public",
            username = "admin",
            password = "secret"
        )
        assertEquals(445, conn.port)
        assertEquals("smb://nas-1/", conn.rootUri())
        assertEquals(FileScheme.SMB, conn.protocol.fileScheme)

        repo.upsert(conn)
        assertNotNull(registry.remoteProvider("nas-1"))

        val reloadedRegistry = VfsRegistry()
        val reloaded = RemoteConnectionRepository(storage, cipher, reloadedRegistry)
        reloaded.load()
        assertEquals(1, reloaded.connections.value.size)
        assertEquals("Home NAS", reloaded.connections.value.first().name)
        assertNotNull(reloadedRegistry.remoteProvider("nas-1"))
    }
}
