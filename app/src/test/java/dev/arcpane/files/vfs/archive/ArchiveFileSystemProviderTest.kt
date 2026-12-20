package dev.arcpane.files.vfs.archive

import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveFileSystemProviderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun setupVfs(): Pair<VfsRegistry, ArchiveFileSystemProvider> {
        val local = LocalFileSystemProvider()
        lateinit var registry: VfsRegistry
        val archive = ArchiveFileSystemProvider({ registry }, tempFolder.newFolder("cache"))
        registry = VfsRegistry().apply {
            register(local)
            register(archive)
        }
        return registry to archive
    }

    @Test
    fun zipCompressBrowseAndEncryptedExtract() = runTest {
        val (registry, archiveProvider) = setupVfs()
        val local = registry.providerForScheme(dev.arcpane.files.vfs.FileScheme.LOCAL) as LocalFileSystemProvider

        val srcDir = tempFolder.newFolder("src")
        val f1 = File(srcDir, "hello.txt").apply { writeText("Hello Archive!") }
        val zipPath = File(tempFolder.root, "secret.zip")
        val zipUri = VfsUri.local(zipPath.absolutePath)

        ArchiveOperations.compressToZip(
            sourceNodes = listOf(local.stat(VfsUri.local(f1.absolutePath))),
            destZipUri = zipUri,
            vfsRegistry = registry,
            tempDir = tempFolder.newFolder("tmp1"),
            preset = ZipCompressionPreset.NORMAL,
            password = "arc-password"
        )
        assertTrue(zipPath.exists())

        val entries = archiveProvider.list(VfsUri.archive(zipUri, "/"))
        assertEquals(1, entries.size)
        assertEquals("hello.txt", entries.first().name)

        // Reading encrypted entry without password must throw ArchivePasswordRequiredException
        try {
            archiveProvider.openInputStream(VfsUri.archive(zipUri, "/hello.txt")).use { it.readBytes() }
            fail("Expected ArchivePasswordRequiredException")
        } catch (_: ArchivePasswordRequiredException) {
            // expected
        }

        // Extract with password
        val outDir = tempFolder.newFolder("out_zip")
        ArchiveOperations.extractAll(
            archiveContainerUri = zipUri,
            destDirUri = VfsUri.local(outDir.absolutePath),
            archiveProvider = archiveProvider,
            vfsRegistry = registry,
            password = "arc-password"
        )
        assertEquals("Hello Archive!", File(outDir, "hello.txt").readText())
    }

    @Test
    fun tarGzAnd7zBrowseAndExtract() = runTest {
        val (registry, archiveProvider) = setupVfs()

        // Create tar.gz
        val tarGzFile = File(tempFolder.root, "bundle.tar.gz")
        TarArchiveOutputStream(GzipCompressorOutputStream(tarGzFile.outputStream())).use { tos ->
            val payload = "TarGz Content".toByteArray()
            val entry = TarArchiveEntry("sub/note.txt").apply { size = payload.size.toLong() }
            tos.putArchiveEntry(entry)
            tos.write(payload)
            tos.closeArchiveEntry()
        }
        val tarUri = VfsUri.local(tarGzFile.absolutePath)
        val tarRoot = archiveProvider.list(VfsUri.archive(tarUri, "/"))
        assertEquals(1, tarRoot.size)
        assertEquals("sub", tarRoot.first().name)
        val tarSub = archiveProvider.list(VfsUri.archive(tarUri, "/sub"))
        assertEquals("note.txt", tarSub.first().name)
        val tarText = archiveProvider.openInputStream(tarSub.first().uri).use { it.readBytes().decodeToString() }
        assertEquals("TarGz Content", tarText)

        // Create 7z
        val sevenZFile = File(tempFolder.root, "pack.7z")
        val srcFile = File(tempFolder.root, "seven.txt").apply { writeText("7Z Payload!") }
        SevenZOutputFile(sevenZFile).use { sz ->
            val entry = sz.createArchiveEntry(srcFile, "inner/seven.txt")
            sz.putArchiveEntry(entry)
            sz.write(srcFile.readBytes())
            sz.closeArchiveEntry()
        }
        val szUri = VfsUri.local(sevenZFile.absolutePath)
        val szOut = tempFolder.newFolder("out_7z")
        ArchiveOperations.extractSelected(
            archiveContainerUri = szUri,
            selectedInnerPaths = listOf("/inner/seven.txt"),
            destDirUri = VfsUri.local(szOut.absolutePath),
            archiveProvider = archiveProvider,
            vfsRegistry = registry
        )
        assertEquals("7Z Payload!", File(szOut, "inner/seven.txt").readText())
    }
}
