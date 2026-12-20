package dev.arcpane.files.vfs.archive

import com.github.junrar.Archive
import com.github.junrar.rarfile.FileHeader
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Read-only VFS provider allowing seamless virtual browsing and streaming extraction of
 * ZIP, 7Z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ, and RAR archives across any ArcPane VFS source.
 */
class ArchiveFileSystemProvider(
    private val vfsRegistryProvider: () -> VfsRegistry,
    private val cacheDir: File
) : FileSystemProvider {

    override val scheme: FileScheme = FileScheme.ARCHIVE
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = false,
        canDelete = false,
        canRename = false,
        canChmod = false,
        canChown = false,
        requiresStagingForEditor = true
    )

    private val passwordCache = ConcurrentHashMap<String, CharArray>()
    private val entryCache = ConcurrentHashMap<String, CachedEntries>()

    private data class CachedEntries(
        val fileLength: Long,
        val fileMtime: Long,
        val entries: List<RawArchiveEntry>
    )

    fun setPassword(containerUri: String, password: String) {
        passwordCache[containerUri] = password.toCharArray()
        entryCache.remove(containerUri)
    }

    fun getPassword(containerUri: String): CharArray? = passwordCache[containerUri]

    fun clearPassword(containerUri: String) {
        passwordCache.remove(containerUri)
        entryCache.remove(containerUri)
    }

    fun invalidate(containerUri: String) {
        entryCache.remove(containerUri)
    }

    override suspend fun list(uri: String): List<FileNode> = withContext(Dispatchers.IO) {
        val parsed = VfsUri.parse(uri)
        val containerUri = parsed.archiveContainerUri
            ?: throw IllegalArgumentException("Invalid archive URI: $uri")
        val localArchive = resolveLocalArchiveFile(containerUri)
        val entries = loadRawEntries(containerUri, localArchive)
        val children = ArchivePathParser.listChildren(entries, parsed.path)
        children.map { entry ->
            FileNode(
                uri = VfsUri.archive(containerUri, entry.normalizedPath),
                path = entry.normalizedPath,
                name = entry.name,
                isDirectory = entry.isDirectory,
                size = entry.size,
                lastModified = entry.lastModified,
                mimeType = MimeTypeResolver.resolve(entry.name, entry.isDirectory),
                scheme = FileScheme.ARCHIVE,
                isReadOnly = true
            )
        }
    }

    override suspend fun stat(uri: String): FileNode = withContext(Dispatchers.IO) {
        val parsed = VfsUri.parse(uri)
        val containerUri = parsed.archiveContainerUri
            ?: throw IllegalArgumentException("Invalid archive URI: $uri")
        if (parsed.path == "/") {
            val containerName = VfsUri.name(containerUri)
            return@withContext FileNode(
                uri = VfsUri.archive(containerUri, "/"),
                path = "/",
                name = containerName,
                isDirectory = true,
                size = 0L,
                lastModified = 0L,
                mimeType = MimeTypeResolver.DIRECTORY,
                scheme = FileScheme.ARCHIVE,
                isReadOnly = true
            )
        }
        val localArchive = resolveLocalArchiveFile(containerUri)
        val entries = loadRawEntries(containerUri, localArchive)
        val found = ArchivePathParser.findEntry(entries, parsed.path)
            ?: throw FileNotFoundException("Archive entry not found: ${parsed.path}")
        FileNode(
            uri = VfsUri.archive(containerUri, found.normalizedPath),
            path = found.normalizedPath,
            name = found.name,
            isDirectory = found.isDirectory,
            size = found.size,
            lastModified = found.lastModified,
            mimeType = MimeTypeResolver.resolve(found.name, found.isDirectory),
            scheme = FileScheme.ARCHIVE,
            isReadOnly = true
        )
    }

    override suspend fun exists(uri: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { stat(uri); true }.getOrDefault(false)
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val parsed = VfsUri.parse(uri)
        val containerUri = parsed.archiveContainerUri
            ?: throw IllegalArgumentException("Invalid archive URI: $uri")
        val localArchive = resolveLocalArchiveFile(containerUri)
        val format = ArchiveFormat.detect(localArchive.name)
            ?: throw IOException("Unsupported archive format: ${localArchive.name}")
        val password = passwordCache[containerUri]
        val targetPath = ArchivePathParser.normalizeEntryPath(parsed.path)

        when (format) {
            ArchiveFormat.ZIP -> openZipEntryStream(localArchive, targetPath, password)
            ArchiveFormat.SEVEN_Z -> openSevenZEntryStream(localArchive, targetPath, password)
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ ->
                openTarEntryStream(localArchive, format, targetPath)
            ArchiveFormat.RAR -> openRarEntryStream(localArchive, targetPath, password)
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream {
        throw UnsupportedOperationException("Archive browsing is read-only. Extract files or create a new ZIP.")
    }

    override suspend fun createDirectory(uri: String): FileNode {
        throw UnsupportedOperationException("Archive browsing is read-only")
    }

    override suspend fun createFile(uri: String): FileNode {
        throw UnsupportedOperationException("Archive browsing is read-only")
    }

    override suspend fun delete(uri: String, recursive: Boolean) {
        throw UnsupportedOperationException("Archive browsing is read-only")
    }

    override suspend fun rename(uri: String, newName: String): FileNode {
        throw UnsupportedOperationException("Archive browsing is read-only")
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withContext(Dispatchers.IO) {
        val parsed = VfsUri.parse(uri)
        val containerUri = parsed.archiveContainerUri ?: return@withContext 0L
        val localArchive = resolveLocalArchiveFile(containerUri)
        val entries = loadRawEntries(containerUri, localArchive)
        val prefix = if (parsed.path == "/") "/" else "${parsed.path}/"
        entries.filter {
            !it.isDirectory && ArchivePathParser.normalizeEntryPath(it.entryPath).startsWith(prefix)
        }.sumOf { it.size.coerceAtLeast(0L) }
    }

    internal suspend fun resolveLocalArchiveFile(containerUri: String): File =
        withContext(Dispatchers.IO) {
            val parsed = VfsUri.parse(containerUri)
            if (parsed.scheme == FileScheme.LOCAL) {
                val localProvider = vfsRegistryProvider().providerForScheme(FileScheme.LOCAL) as LocalFileSystemProvider
                val f = localProvider.resolveFile(containerUri)
                if (!f.exists()) throw FileNotFoundException("Archive file not found: ${f.absolutePath}")
                return@withContext f
            }
            // Stage remote/root archive into local cache
            val stagingDir = File(cacheDir, "archives").apply { mkdirs() }
            val safeName = VfsUri.name(containerUri).replace(Regex("[^A-Za-z0-9._-]"), "_")
            val hash = sha256Short(containerUri)
            val staged = File(stagingDir, "${hash}_$safeName")
            val remoteProvider = vfsRegistryProvider().providerForUri(containerUri)
            val remoteStat = remoteProvider.stat(containerUri)
            if (staged.exists() && staged.length() == remoteStat.size && remoteStat.size > 0L) {
                return@withContext staged
            }
            val tmp = File(stagingDir, "${hash}_$safeName.tmp")
            remoteProvider.openInputStream(containerUri).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (!tmp.renameTo(staged)) {
                tmp.copyTo(staged, overwrite = true)
                tmp.delete()
            }
            staged
        }

    internal fun loadRawEntries(containerUri: String, file: File): List<RawArchiveEntry> {
        val cached = entryCache[containerUri]
        if (cached != null && cached.fileLength == file.length() && cached.fileMtime == file.lastModified()) {
            return cached.entries
        }
        val format = ArchiveFormat.detect(file.name)
            ?: throw IOException("Unsupported archive format: ${file.name}")
        val password = passwordCache[containerUri]
        val entries = when (format) {
            ArchiveFormat.ZIP -> listZipEntries(file, password)
            ArchiveFormat.SEVEN_Z -> listSevenZEntries(file, password)
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ ->
                listTarEntries(file, format)
            ArchiveFormat.RAR -> listRarEntries(file, password)
        }
        entryCache[containerUri] = CachedEntries(file.length(), file.lastModified(), entries)
        return entries
    }

    private fun listZipEntries(file: File, password: CharArray?): List<RawArchiveEntry> {
        val zip = ZipFile(file)
        if (password != null) zip.setPassword(password)
        return zip.fileHeaders.map { header ->
            RawArchiveEntry(
                entryPath = header.fileName,
                isDirectory = header.isDirectory,
                size = header.uncompressedSize,
                lastModified = header.lastModifiedTimeEpoch,
                isEncrypted = header.isEncrypted
            )
        }
    }

    private fun openZipEntryStream(file: File, targetPath: String, password: CharArray?): InputStream {
        val zip = ZipFile(file)
        if (password != null) zip.setPassword(password)
        val header = zip.fileHeaders.firstOrNull {
            !it.isDirectory && ArchivePathParser.normalizeEntryPath(it.fileName) == targetPath
        } ?: throw FileNotFoundException("ZIP entry not found: $targetPath")
        if (header.isEncrypted && password == null) {
            throw ArchivePasswordRequiredException("Password required for encrypted ZIP entry: ${header.fileName}")
        }
        return try {
            zip.getInputStream(header)
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD || header.isEncrypted) {
                throw ArchivePasswordRequiredException("Incorrect password for ZIP entry: ${header.fileName}")
            }
            throw IOException("Failed to read ZIP entry: ${e.message}", e)
        }
    }

    private fun listSevenZEntries(file: File, password: CharArray?): List<RawArchiveEntry> {
        return try {
            val builder = SevenZFile.Builder().setFile(file)
            if (password != null) builder.setPassword(password)
            builder.get().use { sevenZ ->
                val list = mutableListOf<RawArchiveEntry>()
                for (entry in sevenZ.entries) {
                    list += RawArchiveEntry(
                        entryPath = entry.name,
                        isDirectory = entry.isDirectory,
                        size = entry.size,
                        lastModified = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else 0L
                    )
                }
                list
            }
        } catch (e: PasswordRequiredException) {
            throw ArchivePasswordRequiredException("Password required for 7Z archive: ${file.name}")
        }
    }

    private fun openSevenZEntryStream(file: File, targetPath: String, password: CharArray?): InputStream {
        val builder = SevenZFile.Builder().setFile(file)
        if (password != null) builder.setPassword(password)
        val sevenZ = try {
            builder.get()
        } catch (e: PasswordRequiredException) {
            throw ArchivePasswordRequiredException("Password required for 7Z archive: ${file.name}")
        }
        var entry = sevenZ.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && ArchivePathParser.normalizeEntryPath(entry.name) == targetPath) {
                val baseStream = sevenZ.getInputStream(entry)
                return object : FilterInputStream(baseStream) {
                    override fun close() {
                        try {
                            super.close()
                        } finally {
                            sevenZ.close()
                        }
                    }
                }
            }
            entry = sevenZ.nextEntry
        }
        sevenZ.close()
        throw FileNotFoundException("7Z entry not found: $targetPath")
    }

    private fun openTarStream(file: File, format: ArchiveFormat): TarArchiveInputStream {
        val buffered = BufferedInputStream(FileInputStream(file))
        val decompressed: InputStream = when (format) {
            ArchiveFormat.TAR -> buffered
            ArchiveFormat.TAR_GZ -> GzipCompressorInputStream(buffered)
            ArchiveFormat.TAR_BZ2 -> BZip2CompressorInputStream(buffered)
            ArchiveFormat.TAR_XZ -> XZInputStream(buffered)
            else -> throw IllegalArgumentException("Not a tar format: $format")
        }
        return TarArchiveInputStream(decompressed)
    }

    private fun listTarEntries(file: File, format: ArchiveFormat): List<RawArchiveEntry> {
        openTarStream(file, format).use { tis ->
            val list = mutableListOf<RawArchiveEntry>()
            var entry = tis.nextEntry
            while (entry != null) {
                list += RawArchiveEntry(
                    entryPath = entry.name,
                    isDirectory = entry.isDirectory,
                    size = entry.size,
                    lastModified = entry.lastModifiedDate?.time ?: 0L
                )
                entry = tis.nextEntry
            }
            return list
        }
    }

    private fun openTarEntryStream(file: File, format: ArchiveFormat, targetPath: String): InputStream {
        val tis = openTarStream(file, format)
        var entry = tis.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && ArchivePathParser.normalizeEntryPath(entry.name) == targetPath) {
                return tis
            }
            entry = tis.nextEntry
        }
        tis.close()
        throw FileNotFoundException("TAR entry not found: $targetPath")
    }

    private fun listRarEntries(file: File, password: CharArray?): List<RawArchiveEntry> {
        val rar = if (password != null) Archive(file, String(password)) else Archive(file)
        rar.use { archive ->
            if (archive.isEncrypted && password == null) {
                throw ArchivePasswordRequiredException("Password required for RAR archive: ${file.name}")
            }
            return archive.fileHeaders.map { header: FileHeader ->
                RawArchiveEntry(
                    entryPath = header.fileName.replace('\\', '/'),
                    isDirectory = header.isDirectory,
                    size = header.fullUnpackSize,
                    lastModified = header.mTime?.time ?: 0L,
                    isEncrypted = header.isEncrypted
                )
            }
        }
    }

    private fun openRarEntryStream(file: File, targetPath: String, password: CharArray?): InputStream {
        val rar = if (password != null) Archive(file, String(password)) else Archive(file)
        val header = rar.fileHeaders.firstOrNull {
            !it.isDirectory && ArchivePathParser.normalizeEntryPath(it.fileName) == targetPath
        } ?: run {
            rar.close()
            throw FileNotFoundException("RAR entry not found: $targetPath")
        }
        if (header.isEncrypted && password == null) {
            rar.close()
            throw ArchivePasswordRequiredException("Password required for encrypted RAR entry: ${header.fileName}")
        }
        val stream = rar.getInputStream(header)
        return object : FilterInputStream(stream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    rar.close()
                }
            }
        }
    }

    private fun sha256Short(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
