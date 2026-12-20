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
 * SMB2 / SMB3 FileSystemProvider backed by hierynomus/smbj with pooled sessions,
 * explicit BCSecurityProvider, and automatic share enumeration when `share` is left blank.
 */
class SmbFileSystemProvider(
    private val connection: RemoteConnection,
    private val pool: RemoteConnectionPool = RemoteConnectionPool()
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

    private val isShareRootMode: Boolean
        get() = connection.share.trim().trim('/', '\\').isEmpty()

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

    private fun createBundle(): PooledSmbBundle {
        val client = buildClient()
        val conn = try {
            client.connect(connection.host, connection.port)
        } catch (e: Throwable) {
            runCatching { client.close() }
            throw e
        }
        val session = try {
            conn.authenticate(authContext())
        } catch (e: Throwable) {
            runCatching { conn.close(); client.close() }
            throw e
        }
        return PooledSmbBundle(client, conn, session)
    }

    private fun resolveShareAndRelativePath(vfsPath: String): Pair<String, String> {
        val norm = VfsUri.normalizePath(vfsPath)
        val configuredShare = connection.share.trim().trim('/', '\\')
        if (configuredShare.isNotEmpty()) {
            return configuredShare to toSmbPath(norm)
        }
        val trimmed = norm.trim('/')
        if (trimmed.isEmpty()) return "" to ""
        val firstSlash = trimmed.indexOf('/')
        return if (firstSlash < 0) {
            trimmed to ""
        } else {
            val shareName = trimmed.substring(0, firstSlash)
            val rel = trimmed.substring(firstSlash + 1).replace('/', '\\')
            shareName to rel
        }
    }

    private suspend fun <T> withShare(vfsPath: String, block: (DiskShare, String) -> T): T =
        withContext(Dispatchers.IO) {
            val (shareName, smbRelPath) = resolveShareAndRelativePath(vfsPath)
            if (shareName.isEmpty()) {
                throw IOException("Select an SMB share first")
            }
            val bundle = pool.smbPool.getOrCreate(connection.id) { createBundle() }
            try {
                val share = bundle.getOrConnectShare(shareName)
                block(share, smbRelPath)
            } catch (e: Throwable) {
                if (!bundle.isAlive()) {
                    pool.smbPool.invalidate(connection.id)
                }
                throw e
            }
        }

    override suspend fun list(uri: String): List<FileNode> {
        val vfsPath = VfsUri.parse(uri).path
        if (isShareRootMode && vfsPath == "/") {
            val shares = SmbShareEnumerator.discoverShares(connection, includeSpecial = false)
            return shares.map { info ->
                val childPath = VfsUri.joinPath("/", info.name)
                FileNode(
                    uri = VfsUri.remote(FileScheme.SMB, connection.id, childPath),
                    path = childPath,
                    name = info.name,
                    isDirectory = true,
                    size = 0L,
                    lastModified = 0L,
                    mimeType = MimeTypeResolver.DIRECTORY,
                    scheme = FileScheme.SMB,
                    connectionId = connection.id,
                    isReadOnly = false
                )
            }
        }

        return withShare(vfsPath) { share, smbPath ->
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
    }

    override suspend fun stat(uri: String): FileNode {
        val vfsPath = VfsUri.parse(uri).path
        if (vfsPath == "/" || (isShareRootMode && vfsPath.trim('/').indexOf('/') < 0)) {
            return FileNode(
                uri = VfsUri.remote(FileScheme.SMB, connection.id, vfsPath),
                path = vfsPath,
                name = if (vfsPath == "/") (connection.share.ifBlank { connection.name }) else VfsUri.name(uri),
                isDirectory = true,
                size = 0L,
                lastModified = 0L,
                mimeType = MimeTypeResolver.DIRECTORY,
                scheme = FileScheme.SMB,
                connectionId = connection.id
            )
        }
        return withShare(vfsPath) { share, smbPath ->
            val allInfo = share.getFileInformation(smbPath)
            val info = allInfo.basicInformation
            val std = allInfo.standardInformation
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
    }

    override suspend fun exists(uri: String): Boolean {
        val vfsPath = VfsUri.parse(uri).path
        if (vfsPath == "/") return true
        return withShare(vfsPath) { share, smbPath ->
            if (smbPath.isEmpty()) true else share.fileExists(smbPath) || share.folderExists(smbPath)
        }
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val vfsPath = VfsUri.parse(uri).path
        val (shareName, smbPath) = resolveShareAndRelativePath(vfsPath)
        val bundle = pool.smbPool.getOrCreate(connection.id) { createBundle() }
        val share = bundle.getOrConnectShare(shareName)
        val smbFile: SmbFile = share.openFile(
            smbPath,
            EnumSet.of(AccessMask.FILE_READ_DATA),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null
        )
        object : FilterInputStream(smbFile.inputStream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    runCatching { smbFile.close() }
                }
            }
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val vfsPath = VfsUri.parse(uri).path
            val (shareName, smbPath) = resolveShareAndRelativePath(vfsPath)
            val bundle = pool.smbPool.getOrCreate(connection.id) { createBundle() }
            val share = bundle.getOrConnectShare(shareName)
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
            val smbFile: SmbFile = share.openFile(
                smbPath,
                masks,
                EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                SMB2ShareAccess.ALL,
                disposition,
                EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
            )
            object : FilterOutputStream(smbFile.getOutputStream(append)) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        super.close()
                    } finally {
                        runCatching { smbFile.close() }
                    }
                }
            }
        }

    override suspend fun createDirectory(uri: String): FileNode {
        val vfsPath = VfsUri.parse(uri).path
        return withShare(vfsPath) { share, smbPath ->
            val parts = smbPath.split('\\').filter { it.isNotEmpty() }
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
    }

    override suspend fun createFile(uri: String): FileNode {
        openOutputStream(uri, append = false).use { it.flush() }
        return stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) {
        val vfsPath = VfsUri.parse(uri).path
        withShare(vfsPath) { share, smbPath ->
            if (share.fileExists(smbPath)) {
                share.rm(smbPath)
            } else if (share.folderExists(smbPath)) {
                share.rmdir(smbPath, recursive)
            }
        }
    }

    override suspend fun rename(uri: String, newName: String): FileNode {
        val vfsPath = VfsUri.parse(uri).path
        val newUri = VfsUri.replaceName(uri, newName)
        return withShare(vfsPath) { share, oldSmbPath ->
            val (_, newSmbPath) = resolveShareAndRelativePath(VfsUri.parse(newUri).path)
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
    }

    override suspend fun calculateDirectorySize(uri: String): Long {
        val vfsPath = VfsUri.parse(uri).path
        return withShare(vfsPath) { share, smbPath ->
            sumRecursive(share, smbPath)
        }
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
