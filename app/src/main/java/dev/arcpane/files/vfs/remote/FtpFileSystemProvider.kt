package dev.arcpane.files.vfs.remote

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration

/**
 * FTP / FTPS FileSystemProvider backed by Apache Commons Net with pooled session reuse
 * and NOOP keep-alive health validation.
 */
class FtpFileSystemProvider(
    private val connection: RemoteConnection,
    private val pool: RemoteConnectionPool = RemoteConnectionPool()
) : FileSystemProvider {

    override val scheme: FileScheme = FileScheme.FTP
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = true,
        canDelete = true,
        canRename = true,
        canChmod = false,
        canChown = false,
        requiresStagingForEditor = true
    )

    private fun connectNewClient(): FTPClient {
        val client = if (connection.protocol == RemoteProtocol.FTPS) {
            FTPSClient(false)
        } else {
            FTPClient()
        }
        client.controlEncoding = connection.charset.ifBlank { "UTF-8" }
        client.connectTimeout = 15_000
        client.defaultTimeout = 20_000
        client.setDataTimeout(Duration.ofSeconds(30))
        client.setControlKeepAliveTimeout(Duration.ofSeconds(30))
        client.connect(connection.host, connection.port)

        val reply = client.replyCode
        if (!FTPReply.isPositiveCompletion(reply)) {
            client.disconnect()
            throw IOException("FTP server refused connection (reply $reply)")
        }

        val user = if (connection.anonymous) "anonymous" else connection.username
        val pass = if (connection.anonymous) "arcpane@local" else connection.password
        if (!client.login(user, pass)) {
            val msg = client.replyString?.trim().orEmpty()
            client.disconnect()
            throw IOException("FTP login failed: $msg")
        }

        if (client is FTPSClient) {
            runCatching {
                client.execPBSZ(0)
                client.execPROT("P")
            }
        }
        client.setFileType(FTP.BINARY_FILE_TYPE)
        if (connection.passiveMode) {
            client.enterLocalPassiveMode()
        } else {
            client.enterLocalActiveMode()
        }
        return client
    }

    private suspend fun <T> withClient(block: (FTPClient) -> T): T = withContext(Dispatchers.IO) {
        pool.ftpPool.withResource(
            key = connection.id,
            factory = { connectNewClient() },
            block = { client ->
                client.setFileType(FTP.BINARY_FILE_TYPE)
                if (connection.passiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
                block(client)
            }
        )
    }

    override suspend fun list(uri: String): List<FileNode> = withClient { client ->
        val path = VfsUri.parse(uri).path
        val files = client.listFiles(path)
            ?: throw IOException("Failed to list FTP path '$path': ${client.replyString?.trim()}")
        files.filter { it.name != "." && it.name != ".." }.map { toFileNode(path, it) }
    }

    override suspend fun stat(uri: String): FileNode = withClient { client ->
        val path = VfsUri.parse(uri).path
        if (path == "/") {
            return@withClient FileNode(
                uri = VfsUri.remote(FileScheme.FTP, connection.id, "/"),
                path = "/",
                name = "/",
                isDirectory = true,
                size = 0L,
                lastModified = 0L,
                mimeType = MimeTypeResolver.DIRECTORY,
                scheme = FileScheme.FTP,
                connectionId = connection.id
            )
        }
        val parentPath = VfsUri.parent(uri)?.let { VfsUri.parse(it).path } ?: "/"
        val targetName = VfsUri.name(uri)
        val match = client.listFiles(parentPath)?.firstOrNull { it.name == targetName }
            ?: throw FileNotFoundException("FTP file not found: $path")
        toFileNode(parentPath, match)
    }

    override suspend fun exists(uri: String): Boolean = runCatching {
        stat(uri)
        true
    }.getOrDefault(false)

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        // Data streams use a dedicated short-lived client so concurrent transfers never clobber the pooled control socket.
        val path = VfsUri.parse(uri).path
        val client = connectNewClient()
        val raw = client.retrieveFileStream(path)
        if (raw == null) {
            val msg = client.replyString?.trim().orEmpty()
            runCatching { client.logout(); client.disconnect() }
            throw IOException("Failed to open FTP file '$path': $msg")
        }
        object : FilterInputStream(raw) {
            override fun close() {
                try {
                    super.close()
                    runCatching { client.completePendingCommand() }
                } finally {
                    runCatching { client.logout(); client.disconnect() }
                }
            }
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val path = VfsUri.parse(uri).path
            val client = connectNewClient()
            val raw = if (append) client.appendFileStream(path) else client.storeFileStream(path)
            if (raw == null) {
                val msg = client.replyString?.trim().orEmpty()
                runCatching { client.logout(); client.disconnect() }
                throw IOException("Failed to write FTP file '$path': $msg")
            }
            object : FilterOutputStream(raw) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        super.close()
                        val ok = runCatching { client.completePendingCommand() }.getOrDefault(false)
                        if (!ok) {
                            throw IOException("FTP upload did not complete cleanly: ${client.replyString?.trim()}")
                        }
                    } finally {
                        runCatching { client.logout(); client.disconnect() }
                    }
                }
            }
        }

    override suspend fun createDirectory(uri: String): FileNode = withClient { client ->
        val path = VfsUri.parse(uri).path
        makeDirectoriesRecursive(client, path)
        FileNode(
            uri = VfsUri.remote(FileScheme.FTP, connection.id, path),
            path = path,
            name = VfsUri.name(uri),
            isDirectory = true,
            size = 0L,
            lastModified = System.currentTimeMillis(),
            mimeType = MimeTypeResolver.DIRECTORY,
            scheme = FileScheme.FTP,
            connectionId = connection.id
        )
    }

    override suspend fun createFile(uri: String): FileNode {
        openOutputStream(uri, append = false).use { it.flush() }
        return stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withClient { client ->
        val path = VfsUri.parse(uri).path
        deleteRecursive(client, path, recursive)
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withClient { client ->
        val oldPath = VfsUri.parse(uri).path
        val newUri = VfsUri.replaceName(uri, newName)
        val newPath = VfsUri.parse(newUri).path
        if (!client.rename(oldPath, newPath)) {
            throw IOException("FTP rename failed: ${client.replyString?.trim()}")
        }
        FileNode(
            uri = newUri,
            path = newPath,
            name = newName,
            isDirectory = false,
            size = 0L,
            lastModified = System.currentTimeMillis(),
            mimeType = MimeTypeResolver.resolve(newName, false),
            scheme = FileScheme.FTP,
            connectionId = connection.id
        )
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withClient { client ->
        sumRecursive(client, VfsUri.parse(uri).path)
    }

    private fun makeDirectoriesRecursive(client: FTPClient, path: String) {
        val segments = path.split('/').filter { it.isNotEmpty() }
        var current = ""
        for (seg in segments) {
            current += "/$seg"
            if (!client.changeWorkingDirectory(current)) {
                client.makeDirectory(current)
            }
        }
    }

    private fun deleteRecursive(client: FTPClient, path: String, recursive: Boolean) {
        if (client.deleteFile(path)) return
        if (recursive) {
            val children = client.listFiles(path) ?: emptyArray()
            for (child in children) {
                if (child.name == "." || child.name == "..") continue
                val childPath = VfsUri.joinPath(path, child.name)
                if (child.isDirectory) {
                    deleteRecursive(client, childPath, true)
                } else {
                    client.deleteFile(childPath)
                }
            }
        }
        if (!client.removeDirectory(path)) {
            throw IOException("FTP delete failed for '$path': ${client.replyString?.trim()}")
        }
    }

    private fun sumRecursive(client: FTPClient, path: String): Long {
        val children = client.listFiles(path) ?: return 0L
        var total = 0L
        for (child in children) {
            if (child.name == "." || child.name == "..") continue
            if (child.isDirectory) {
                total += sumRecursive(client, VfsUri.joinPath(path, child.name))
            } else {
                total += child.size.coerceAtLeast(0L)
            }
        }
        return total
    }

    private fun toFileNode(parentPath: String, file: FTPFile): FileNode {
        val childPath = VfsUri.joinPath(parentPath, file.name)
        val isDir = file.isDirectory
        return FileNode(
            uri = VfsUri.remote(FileScheme.FTP, connection.id, childPath),
            path = childPath,
            name = file.name,
            isDirectory = isDir,
            size = if (isDir) 0L else file.size.coerceAtLeast(0L),
            lastModified = file.timestamp?.timeInMillis ?: 0L,
            symlinkTarget = if (file.isSymbolicLink) file.link else null,
            mimeType = MimeTypeResolver.resolve(file.name, isDir),
            scheme = FileScheme.FTP,
            connectionId = connection.id,
            isReadOnly = false
        )
    }
}
