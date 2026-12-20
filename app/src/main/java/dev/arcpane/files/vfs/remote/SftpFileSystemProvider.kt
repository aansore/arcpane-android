package dev.arcpane.files.vfs.remote

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpException
import dev.arcpane.files.data.KnownHostsRepository
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.root.UnixStatParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties

/**
 * SFTP FileSystemProvider backed by mwiede/jsch featuring:
 * - TOFU `known_hosts` host-key verification with `StrictHostKeyChecking=yes`
 * - Multiplexed pooled SSH sessions with ServerAlive keep-alive probes
 * - Password and Ed25519/RSA private key authentication
 */
class SftpFileSystemProvider(
    private val connection: RemoteConnection,
    private val pool: RemoteConnectionPool = RemoteConnectionPool(),
    private val knownHostsRepo: KnownHostsRepository? = null,
    private val hostKeyPromptHandler: HostKeyPromptHandler? = null
) : FileSystemProvider {

    override val scheme: FileScheme = FileScheme.SFTP
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = true,
        canDelete = true,
        canRename = true,
        canChmod = true,
        canChown = false,
        requiresStagingForEditor = true
    )

    private fun createSession(): Session {
        val jsch = JSch()
        if (knownHostsRepo != null && hostKeyPromptHandler != null) {
            jsch.setHostKeyRepository(
                ArcPaneHostKeyRepository(
                    targetHost = connection.host,
                    targetPort = connection.port,
                    knownHostsRepo = knownHostsRepo,
                    promptHandler = hostKeyPromptHandler
                )
            )
        }
        if (connection.privateKeyPem.isNotBlank()) {
            val passphraseBytes = if (connection.passphrase.isNotEmpty()) {
                connection.passphrase.toByteArray(Charsets.UTF_8)
            } else {
                null
            }
            jsch.addIdentity(
                "arcpane-${connection.id}",
                connection.privateKeyPem.toByteArray(Charsets.UTF_8),
                null,
                passphraseBytes
            )
        }
        val session = jsch.getSession(connection.username, connection.host, connection.port)
        if (connection.password.isNotEmpty()) {
            session.setPassword(connection.password)
        }
        val config = Properties().apply {
            put(
                "StrictHostKeyChecking",
                if (knownHostsRepo != null && hostKeyPromptHandler != null) "yes" else "no"
            )
        }
        session.setConfig(config)
        session.timeout = 15_000
        session.serverAliveInterval = 20_000
        session.serverAliveCountMax = 3
        session.connect(15_000)
        return session
    }

    private fun openChannel(): ChannelSftp {
        val session = pool.sftpPool.getOrCreate(connection.id) { createSession() }
        val channel = try {
            session.openChannel("sftp") as ChannelSftp
        } catch (e: Throwable) {
            pool.sftpPool.invalidate(connection.id)
            val fresh = pool.sftpPool.getOrCreate(connection.id) { createSession() }
            fresh.openChannel("sftp") as ChannelSftp
        }
        channel.connect(15_000)
        return channel
    }

    private suspend fun <T> withSftp(block: (ChannelSftp) -> T): T = withContext(Dispatchers.IO) {
        val channel = openChannel()
        try {
            block(channel)
        } finally {
            runCatching { channel.disconnect() }
        }
    }

    override suspend fun list(uri: String): List<FileNode> = withSftp { sftp ->
        val path = VfsUri.parse(uri).path
        @Suppress("UNCHECKED_CAST")
        val entries = sftp.ls(path) as? List<ChannelSftp.LsEntry>
            ?: throw IOException("Failed to list SFTP directory: $path")
        entries
            .filter { it.filename != "." && it.filename != ".." }
            .map { entry ->
                val childPath = VfsUri.joinPath(path, entry.filename)
                toFileNode(sftp, childPath, entry.filename, entry.attrs)
            }
    }

    override suspend fun stat(uri: String): FileNode = withSftp { sftp ->
        val path = VfsUri.parse(uri).path
        val attrs = sftp.lstat(path)
        toFileNode(sftp, path, VfsUri.name(uri), attrs)
    }

    override suspend fun exists(uri: String): Boolean = withSftp { sftp ->
        try {
            sftp.lstat(VfsUri.parse(uri).path)
            true
        } catch (e: SftpException) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) false else throw e
        }
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val channel = openChannel()
        val raw = try {
            channel.get(path)
        } catch (e: Throwable) {
            runCatching { channel.disconnect() }
            throw e
        }
        object : FilterInputStream(raw) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    runCatching { channel.disconnect() }
                }
            }
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val path = VfsUri.parse(uri).path
            val channel = openChannel()
            val mode = if (append) ChannelSftp.APPEND else ChannelSftp.OVERWRITE
            val raw = try {
                channel.put(path, mode)
            } catch (e: Throwable) {
                runCatching { channel.disconnect() }
                throw e
            }
            object : FilterOutputStream(raw) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        super.close()
                    } finally {
                        runCatching { channel.disconnect() }
                    }
                }
            }
        }

    override suspend fun createDirectory(uri: String): FileNode = withSftp { sftp ->
        val path = VfsUri.parse(uri).path
        val parts = path.split('/').filter { it.isNotEmpty() }
        var cur = ""
        for (p in parts) {
            cur += "/$p"
            try {
                sftp.lstat(cur)
            } catch (_: SftpException) {
                sftp.mkdir(cur)
            }
        }
        toFileNode(sftp, path, VfsUri.name(uri), sftp.lstat(path))
    }

    override suspend fun createFile(uri: String): FileNode {
        openOutputStream(uri, append = false).use { it.flush() }
        return stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withSftp { sftp ->
        deleteRecursive(sftp, VfsUri.parse(uri).path, recursive)
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withSftp { sftp ->
        val oldPath = VfsUri.parse(uri).path
        val newUri = VfsUri.replaceName(uri, newName)
        val newPath = VfsUri.parse(newUri).path
        sftp.rename(oldPath, newPath)
        toFileNode(sftp, newPath, newName, sftp.lstat(newPath))
    }

    override suspend fun chmod(uri: String, octalMode: Int): Boolean = withSftp { sftp ->
        runCatching {
            sftp.chmod(octalMode and 0xFFF, VfsUri.parse(uri).path)
            true
        }.getOrDefault(false)
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withSftp { sftp ->
        sumRecursive(sftp, VfsUri.parse(uri).path)
    }

    private fun deleteRecursive(sftp: ChannelSftp, path: String, recursive: Boolean) {
        val attrs = sftp.lstat(path)
        if (!attrs.isDir) {
            sftp.rm(path)
            return
        }
        if (recursive) {
            @Suppress("UNCHECKED_CAST")
            val children = sftp.ls(path) as? List<ChannelSftp.LsEntry> ?: emptyList()
            for (child in children) {
                if (child.filename == "." || child.filename == "..") continue
                deleteRecursive(sftp, VfsUri.joinPath(path, child.filename), true)
            }
        }
        sftp.rmdir(path)
    }

    private fun sumRecursive(sftp: ChannelSftp, path: String): Long {
        val attrs = sftp.lstat(path)
        if (!attrs.isDir) return attrs.size.coerceAtLeast(0L)
        @Suppress("UNCHECKED_CAST")
        val children = sftp.ls(path) as? List<ChannelSftp.LsEntry> ?: return 0L
        var total = 0L
        for (child in children) {
            if (child.filename == "." || child.filename == "..") continue
            val childPath = VfsUri.joinPath(path, child.filename)
            total += if (child.attrs.isDir) {
                sumRecursive(sftp, childPath)
            } else {
                child.attrs.size.coerceAtLeast(0L)
            }
        }
        return total
    }

    private fun toFileNode(
        sftp: ChannelSftp,
        path: String,
        name: String,
        attrs: SftpATTRS
    ): FileNode {
        val isSymlink = attrs.isLink
        val target = if (isSymlink) runCatching { sftp.readlink(path) }.getOrNull() else null
        val isDir = attrs.isDir || (isSymlink && runCatching { sftp.stat(path).isDir }.getOrDefault(false))
        val mode = attrs.permissions and 0xFFF
        return FileNode(
            uri = VfsUri.remote(FileScheme.SFTP, connection.id, path),
            path = path,
            name = name.ifEmpty { "/" },
            isDirectory = isDir,
            size = if (isDir) 0L else attrs.size.coerceAtLeast(0L),
            lastModified = attrs.mTime.toLong() * 1000L,
            unixMode = mode,
            permissionsDisplay = UnixStatParser.formatUnixMode(mode, isDir, isSymlink),
            uid = attrs.uId,
            gid = attrs.gId,
            symlinkTarget = target,
            mimeType = MimeTypeResolver.resolve(name, isDir),
            scheme = FileScheme.SFTP,
            connectionId = connection.id,
            isReadOnly = false
        )
    }
}
