package dev.arcpane.files.vfs.remote

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * SMB2 / SMB3 FileSystemProvider backed by hierynomus/smbj.
 */
class SmbFileSystemProvider(
    private val connection: RemoteConnection
) : FileSystemProvider {

    override val scheme: FileScheme = FileScheme.SMB
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = true,
        canDelete = true,
        canRename = true,
        canChmod = false,
        canChown = false,
        requiresStagingForEditor = true
    )

    private fun buildClient(): SMBClient {
        val config = SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build()
        return SMBClient(config)
    }

    private fun authContext(): AuthenticationContext {
        return if (connection.anonymous || connection.username.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(
                connection.username,
                connection.password.toCharArray(),
                connection.domain.ifBlank { null }
            )
        }
    }

    private suspend fun <T> withShare(block: (DiskShare) -> T): T = withContext(Dispatchers.IO) {
        val shareName = connection.share.trim().trim('/', '\\')
        if (shareName.isEmpty()) {
            throw IOException("SMB share name is required")
        }
        val client = buildClient()
        try {
            val conn = client.connect(connection.host, connection.port)
            try {
                val session = conn.authenticate(authContext())
                try {
                    val share = session.connectShare(shareName) as? DiskShare
                        ?: throw IOException("Share '$shareName' is not a disk share")
                    share.use { block(it) }
                } finally {
                    runCatching { session.close() }
                }
            } finally {
                runCatching { conn.close() }
            }
        } finally {
            runCatching { client.close() }
        }
    }

    override suspend fun list(uri: String): List<FileNode> = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        val smbPath = toSmbPath(vfsPath)
        val entries: List<FileIdBothDirectoryInformation> = share.list(smbPath)
        entries
            .filter { it.fileName != "." && it.fileName != ".." }
            .map { info ->
                val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                val childPath = VfsUri.joinPath(vfsPath, info.fileName)
                FileNode(
                    uri = VfsUri.remote(FileScheme.SMB, connection.id, childPath),
                    path = childPath,
                    name = info.fileName,
                    isDirectory = isDir,
                    size = if (isDir) 0L else info.endOfFile.coerceAtLeast(0L),
                    lastModified = info.lastWriteTime.toEpochMillis(),
                    mimeType = MimeTypeResolver.resolve(info.fileName, isDir),
                    scheme = FileScheme.SMB,
                    connectionId = connection.id,
                    isReadOnly = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_READONLY.value) != 0L
                )
            }
    }

    override suspend fun stat(uri: String): FileNode = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        if (vfsPath == "/") {
            return@withShare FileNode(
                uri = VfsUri.remote(FileScheme.SMB, connection.id, "/"),
                path = "/",
                name = connection.share.ifBlank { "/" },
                isDirectory = true,
                size = 0L,
                lastModified = 0L,
                mimeType = MimeTypeResolver.DIRECTORY,
                scheme = FileScheme.SMB,
                connectionId = connection.id
            )
        }
        val smbPath = toSmbPath(vfsPath)
        val info = share.getFileInformation(smbPath).basicInformation
        val std = share.getFileInformation(smbPath).standardInformation
        val isDir = std.isDirectory
        val name = VfsUri.name(uri)
        FileNode(
            uri = VfsUri.remote(FileScheme.SMB, connection.id, vfsPath),
            path = vfsPath,
            name = name,
            isDirectory = isDir,
            size = if (isDir) 0L else std.endOfFile.coerceAtLeast(0L),
            lastModified = info.lastWriteTime.toEpochMillis(),
            mimeType = MimeTypeResolver.resolve(name, isDir),
            scheme = FileScheme.SMB,
            connectionId = connection.id
        )
    }

    override suspend fun exists(uri: String): Boolean = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        if (vfsPath == "/") return@withShare true
        val smbPath = toSmbPath(vfsPath)
        share.fileExists(smbPath) || share.folderExists(smbPath)
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val shareName = connection.share.trim().trim('/', '\\')
        val smbPath = toSmbPath(VfsUri.parse(uri).path)
        val client = buildClient()
        val conn = client.connect(connection.host, connection.port)
        val session = conn.authenticate(authContext())
        val share = session.connectShare(shareName) as? DiskShare
            ?: run {
                runCatching { session.close(); conn.close(); client.close() }
                throw IOException("Share '$shareName' is not a disk share")
            }
        val smbFile: SmbFile = try {
            share.openFile(
                smbPath,
                EnumSet.of(AccessMask.FILE_READ_DATA),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
        } catch (e: Throwable) {
            runCatching { share.close(); session.close(); conn.close(); client.close() }
            throw e
        }
        object : FilterInputStream(smbFile.inputStream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    runCatching { smbFile.close() }
                    runCatching { share.close() }
                    runCatching { session.close() }
                    runCatching { conn.close() }
                    runCatching { client.close() }
                }
            }
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val shareName = connection.share.trim().trim('/', '\\')
            val smbPath = toSmbPath(VfsUri.parse(uri).path)
            val client = buildClient()
            val conn = client.connect(connection.host, connection.port)
            val session = conn.authenticate(authContext())
            val share = session.connectShare(shareName) as? DiskShare
                ?: run {
                    runCatching { session.close(); conn.close(); client.close() }
                    throw IOException("Share '$shareName' is not a disk share")
                }
            val disposition = if (append) {
                SMB2CreateDisposition.FILE_OPEN_IF
            } else {
                SMB2CreateDisposition.FILE_OVERWRITE_IF
            }
            val masks = if (append) {
                EnumSet.of(AccessMask.FILE_APPEND_DATA, AccessMask.FILE_WRITE_ATTRIBUTES)
            } else {
                EnumSet.of(AccessMask.FILE_WRITE_DATA, AccessMask.FILE_WRITE_ATTRIBUTES)
            }
            val smbFile: SmbFile = try {
                share.openFile(
                    smbPath,
                    masks,
                    EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                    SMB2ShareAccess.ALL,
                    disposition,
                    EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                )
            } catch (e: Throwable) {
                runCatching { share.close(); session.close(); conn.close(); client.close() }
                throw e
            }
            object : FilterOutputStream(smbFile.getOutputStream(append)) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        super.close()
                    } finally {
                        runCatching { smbFile.close() }
                        runCatching { share.close() }
                        runCatching { session.close() }
                        runCatching { conn.close() }
                        runCatching { client.close() }
                    }
                }
            }
        }

    override suspend fun createDirectory(uri: String): FileNode = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        val parts = vfsPath.split('/').filter { it.isNotEmpty() }
        var cur = ""
        for (p in parts) {
            cur = if (cur.isEmpty()) p else "$cur\\$p"
            if (!share.folderExists(cur)) {
                share.mkdir(cur)
            }
        }
        FileNode(
            uri = VfsUri.remote(FileScheme.SMB, connection.id, vfsPath),
            path = vfsPath,
            name = VfsUri.name(uri),
            isDirectory = true,
            size = 0L,
            lastModified = System.currentTimeMillis(),
            mimeType = MimeTypeResolver.DIRECTORY,
            scheme = FileScheme.SMB,
            connectionId = connection.id
        )
    }

    override suspend fun createFile(uri: String): FileNode {
        openOutputStream(uri, append = false).use { it.flush() }
        return stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        val smbPath = toSmbPath(vfsPath)
        if (share.fileExists(smbPath)) {
            share.rm(smbPath)
        } else if (share.folderExists(smbPath)) {
            share.rmdir(smbPath, recursive)
        }
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withShare { share ->
        val vfsPath = VfsUri.parse(uri).path
        val oldSmbPath = toSmbPath(vfsPath)
        val newUri = VfsUri.replaceName(uri, newName)
        val newSmbPath = toSmbPath(VfsUri.parse(newUri).path)

        val isDir = share.folderExists(oldSmbPath)
        val entry = if (isDir) {
            share.openDirectory(
                oldSmbPath,
                EnumSet.of(AccessMask.DELETE),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
        } else {
            share.openFile(
                oldSmbPath,
                EnumSet.of(AccessMask.DELETE),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
        }
        entry.use { it.rename(newSmbPath, true) }
        FileNode(
            uri = newUri,
            path = VfsUri.parse(newUri).path,
            name = newName,
            isDirectory = isDir,
            size = 0L,
            lastModified = System.currentTimeMillis(),
            mimeType = MimeTypeResolver.resolve(newName, isDir),
            scheme = FileScheme.SMB,
            connectionId = connection.id
        )
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withShare { share ->
        sumRecursive(share, toSmbPath(VfsUri.parse(uri).path))
    }

    private fun sumRecursive(share: DiskShare, smbPath: String): Long {
        var total = 0L
        for (info in share.list(smbPath)) {
            if (info.fileName == "." || info.fileName == "..") continue
            val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
            val child = if (smbPath.isEmpty()) info.fileName else "$smbPath\\${info.fileName}"
            total += if (isDir) sumRecursive(share, child) else info.endOfFile.coerceAtLeast(0L)
        }
        return total
    }

    companion object {
        fun toSmbPath(vfsPath: String): String {
            return VfsUri.normalizePath(vfsPath).trim('/').replace('/', '\\')
        }
    }
}
