package dev.arcpane.files.vfs.archive

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * High-level extraction and ZIP creation utilities working across all VFS destinations.
 */
object ArchiveOperations {

    suspend fun extractAll(
        archiveContainerUri: String,
        destDirUri: String,
        archiveProvider: ArchiveFileSystemProvider,
        vfsRegistry: VfsRegistry,
        password: String? = null,
        onProgress: (currentFile: String, processed: Int, total: Int, bytes: Long, totalBytes: Long) -> Unit = { _, _, _, _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (!password.isNullOrEmpty()) {
            archiveProvider.setPassword(archiveContainerUri, password)
        }
        val localArchive = archiveProvider.resolveLocalArchiveFile(archiveContainerUri)
        val entries = archiveProvider.loadRawEntries(archiveContainerUri, localArchive)
        val entryPaths = entries.map { ArchivePathParser.normalizeEntryPath(it.entryPath) }
        extractEntriesInternal(
            archiveContainerUri = archiveContainerUri,
            allEntries = entries,
            selectedNormalizedPaths = entryPaths,
            destDirUri = destDirUri,
            archiveProvider = archiveProvider,
            vfsRegistry = vfsRegistry,
            onProgress = onProgress
        )
    }

    suspend fun extractSelected(
        archiveContainerUri: String,
        selectedInnerPaths: List<String>,
        destDirUri: String,
        archiveProvider: ArchiveFileSystemProvider,
        vfsRegistry: VfsRegistry,
        password: String? = null,
        onProgress: (currentFile: String, processed: Int, total: Int, bytes: Long, totalBytes: Long) -> Unit = { _, _, _, _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (!password.isNullOrEmpty()) {
            archiveProvider.setPassword(archiveContainerUri, password)
        }
        val localArchive = archiveProvider.resolveLocalArchiveFile(archiveContainerUri)
        val entries = archiveProvider.loadRawEntries(archiveContainerUri, localArchive)
        extractEntriesInternal(
            archiveContainerUri = archiveContainerUri,
            allEntries = entries,
            selectedNormalizedPaths = selectedInnerPaths.map { ArchivePathParser.normalizeEntryPath(it) },
            destDirUri = destDirUri,
            archiveProvider = archiveProvider,
            vfsRegistry = vfsRegistry,
            onProgress = onProgress
        )
    }

    private suspend fun extractEntriesInternal(
        archiveContainerUri: String,
        allEntries: List<RawArchiveEntry>,
        selectedNormalizedPaths: List<String>,
        destDirUri: String,
        archiveProvider: ArchiveFileSystemProvider,
        vfsRegistry: VfsRegistry,
        onProgress: (currentFile: String, processed: Int, total: Int, bytes: Long, totalBytes: Long) -> Unit
    ) {
        val selectedSet = selectedNormalizedPaths.toSet()
        val matchedEntries = allEntries.filter { raw ->
            val norm = ArchivePathParser.normalizeEntryPath(raw.entryPath)
            norm in selectedSet || selectedNormalizedPaths.any { sel ->
                sel != "/" && norm.startsWith("$sel/")
            }
        }
        val destProvider = vfsRegistry.providerForUri(destDirUri)
        destProvider.createDirectory(destDirUri)

        val totalBytes = matchedEntries.sumOf { if (it.isDirectory) 0L else it.size.coerceAtLeast(0L) }
        var bytesDone = 0L
        val buffer = ByteArray(64 * 1024)

        matchedEntries.forEachIndexed { index, raw ->
            coroutineContext.ensureActive()
            val norm = ArchivePathParser.normalizeEntryPath(raw.entryPath)
            val rel = ArchivePathParser.safeRelativePath(norm)
            if (rel.isEmpty()) return@forEachIndexed

            val targetUri = VfsUri.joinPath(VfsUri.parse(destDirUri).path, rel).let { targetPath ->
                val parsedDest = VfsUri.parse(destDirUri)
                when (parsedDest.scheme) {
                    FileScheme.LOCAL -> VfsUri.local(targetPath)
                    FileScheme.ROOT -> VfsUri.root(targetPath)
                    FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP ->
                        VfsUri.remote(parsedDest.scheme, parsedDest.connectionId ?: "", targetPath)
                    FileScheme.ARCHIVE -> throw IOException("Cannot extract into another archive")
                }
            }

            onProgress(rel.substringAfterLast('/'), index, matchedEntries.size, bytesDone, totalBytes)

            if (raw.isDirectory) {
                destProvider.createDirectory(targetUri)
            } else {
                VfsUri.parent(targetUri)?.let { parentUri ->
                    destProvider.createDirectory(parentUri)
                }
                val entryUri = VfsUri.archive(archiveContainerUri, norm)
                archiveProvider.openInputStream(entryUri).use { input ->
                    destProvider.openOutputStream(targetUri, append = false).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            bytesDone += read
                            onProgress(
                                rel.substringAfterLast('/'),
                                index,
                                matchedEntries.size,
                                bytesDone,
                                totalBytes
                            )
                        }
                        output.flush()
                    }
                }
            }
        }
        onProgress("", matchedEntries.size, matchedEntries.size, bytesDone, maxOf(totalBytes, bytesDone))
    }

    suspend fun compressToZip(
        sourceNodes: List<FileNode>,
        destZipUri: String,
        vfsRegistry: VfsRegistry,
        tempDir: File,
        preset: ZipCompressionPreset = ZipCompressionPreset.NORMAL,
        password: String? = null,
        onProgress: (currentFile: String, processed: Int, total: Int, bytes: Long, totalBytes: Long) -> Unit = { _, _, _, _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val parsedDest = VfsUri.parse(destZipUri)
        val localOutFile = if (parsedDest.scheme == FileScheme.LOCAL) {
            val local = vfsRegistry.providerForScheme(FileScheme.LOCAL) as LocalFileSystemProvider
            local.resolveFile(destZipUri).also { it.parentFile?.mkdirs() }
        } else {
            File(tempDir, "compress_${System.currentTimeMillis()}.zip")
        }
        if (localOutFile.exists()) localOutFile.delete()

        val stagingDir = File(tempDir, "zip_stage_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val zip = if (!password.isNullOrEmpty()) {
                ZipFile(localOutFile, password.toCharArray())
            } else {
                ZipFile(localOutFile)
            }

            val params = ZipParameters().apply {
                compressionMethod = if (preset == ZipCompressionPreset.STORE) {
                    CompressionMethod.STORE
                } else {
                    CompressionMethod.DEFLATE
                }
                compressionLevel = when (preset) {
                    ZipCompressionPreset.STORE -> CompressionLevel.NO_COMPRESSION
                    ZipCompressionPreset.FAST -> CompressionLevel.FAST
                    ZipCompressionPreset.NORMAL -> CompressionLevel.NORMAL
                    ZipCompressionPreset.MAXIMUM -> CompressionLevel.MAXIMUM
                }
                if (!password.isNullOrEmpty()) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }

            var processed = 0
            val total = sourceNodes.size
            for (node in sourceNodes) {
                coroutineContext.ensureActive()
                onProgress(node.name, processed, total, 0L, 0L)
                val parsedSrc = VfsUri.parse(node.uri)
                if (parsedSrc.scheme == FileScheme.LOCAL) {
                    val local = vfsRegistry.providerForScheme(FileScheme.LOCAL) as LocalFileSystemProvider
                    val srcFile = local.resolveFile(node.uri)
                    if (srcFile.isDirectory) {
                        zip.addFolder(srcFile, params)
                    } else {
                        zip.addFile(srcFile, params)
                    }
                } else {
                    // Stage non-local node first
                    val stagedTarget = File(stagingDir, node.name)
                    stageVfsNode(node, stagedTarget, vfsRegistry)
                    if (stagedTarget.isDirectory) {
                        zip.addFolder(stagedTarget, params)
                    } else {
                        zip.addFile(stagedTarget, params)
                    }
                }
                processed++
                onProgress(node.name, processed, total, localOutFile.length(), localOutFile.length())
            }

            if (parsedDest.scheme != FileScheme.LOCAL) {
                val destProvider = vfsRegistry.providerForUri(destZipUri)
                localOutFile.inputStream().use { input ->
                    destProvider.openOutputStream(destZipUri, append = false).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
            }
        } finally {
            stagingDir.deleteRecursively()
            if (parsedDest.scheme != FileScheme.LOCAL) {
                localOutFile.delete()
            }
        }
    }

    private suspend fun stageVfsNode(node: FileNode, target: File, vfsRegistry: VfsRegistry) {
        val provider = vfsRegistry.providerForUri(node.uri)
        if (node.isDirectory) {
            target.mkdirs()
            for (child in provider.list(node.uri)) {
                stageVfsNode(child, File(target, child.name), vfsRegistry)
            }
        } else {
            target.parentFile?.mkdirs()
            provider.openInputStream(node.uri).use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }
}
