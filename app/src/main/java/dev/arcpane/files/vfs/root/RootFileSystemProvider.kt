package dev.arcpane.files.vfs.root

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Root-privileged FileSystemProvider backed by libsu FileSystemManager + shell stat metadata.
 */
class RootFileSystemProvider(
    private val rootShell: RootShellManager
) : FileSystemProvider {

    override val scheme: FileScheme = FileScheme.ROOT
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = true,
        canDelete = true,
        canRename = true,
        canChmod = true,
        canChown = true,
        requiresStagingForEditor = true
    )

    override suspend fun list(uri: String): List<FileNode> = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val q = UnixStatParser.shellQuote(path)

        // Prefer stat for exact octal mode, uid/gid, epoch mtime, and symlink targets.
        val statCmd = "find $q -mindepth 1 -maxdepth 1 -exec stat -c '%a|%u|%g|%s|%Y|%F|%n|%N' {} +"
        val statRes = rootShell.exec(statCmd)
        if (statRes.isSuccess) {
            val parsed = statRes.out.mapNotNull { UnixStatParser.parseStatLine(it) }
            if (parsed.isNotEmpty() || statRes.out.isEmpty()) {
                return@withContext parsed.map { meta ->
                    val childPath = VfsUri.joinPath(path, meta.name)
                    FileNode(
                        uri = VfsUri.root(childPath),
                        path = childPath,
                        name = meta.name,
                        isDirectory = meta.isDirectory,
                        size = meta.size,
                        lastModified = meta.lastModifiedMillis,
                        unixMode = meta.octalMode,
                        permissionsDisplay = meta.permissionsDisplay,
                        uid = meta.uid,
                        gid = meta.gid,
                        symlinkTarget = meta.symlinkTarget,
                        mimeType = MimeTypeResolver.resolve(meta.name, meta.isDirectory),
                        scheme = FileScheme.ROOT,
                        isReadOnly = false
                    )
                }
            }
        }

        // Fallback to ls -la for older toybox/busybox environments
        val lsRes = rootShell.exec("ls -la $q")
        if (!lsRes.isSuccess) {
            val err = lsRes.err.joinToString("\n").ifBlank { lsRes.out.joinToString("\n") }
            throw IOException(friendlyError("list $path", err))
        }
        lsRes.out.mapNotNull { UnixStatParser.parseLsLine(it) }.map { meta ->
            val childPath = VfsUri.joinPath(path, meta.name)
            FileNode(
                uri = VfsUri.root(childPath),
                path = childPath,
                name = meta.name,
                isDirectory = meta.isDirectory,
                size = meta.size,
                lastModified = meta.lastModifiedMillis,
                unixMode = meta.octalMode,
                permissionsDisplay = meta.permissionsDisplay,
                uid = meta.uid,
                gid = meta.gid,
                symlinkTarget = meta.symlinkTarget,
                mimeType = MimeTypeResolver.resolve(meta.name, meta.isDirectory),
                scheme = FileScheme.ROOT,
                isReadOnly = false
            )
        }
    }

    override suspend fun stat(uri: String): FileNode = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val q = UnixStatParser.shellQuote(path)
        val res = rootShell.exec("stat -c '%a|%u|%g|%s|%Y|%F|%n|%N' $q")
        val meta = res.out.firstOrNull()?.let { UnixStatParser.parseStatLine(it) }
        if (meta != null) {
            return@withContext FileNode(
                uri = VfsUri.root(path),
                path = path,
                name = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" },
                isDirectory = meta.isDirectory,
                size = meta.size,
                lastModified = meta.lastModifiedMillis,
                unixMode = meta.octalMode,
                permissionsDisplay = meta.permissionsDisplay,
                uid = meta.uid,
                gid = meta.gid,
                symlinkTarget = meta.symlinkTarget,
                mimeType = MimeTypeResolver.resolve(meta.name, meta.isDirectory),
                scheme = FileScheme.ROOT,
                isReadOnly = false
            )
        }

        val fs = rootShell.ensureFileSystemManager()
        val extFile = fs.getFile(path)
        if (!extFile.exists()) throw FileNotFoundException("Root path not found: $path")
        val isDir = extFile.isDirectory
        val name = extFile.name.ifEmpty { "/" }
        FileNode(
            uri = VfsUri.root(path),
            path = path,
            name = name,
            isDirectory = isDir,
            size = if (isDir) 0L else extFile.length(),
            lastModified = extFile.lastModified(),
            mimeType = MimeTypeResolver.resolve(name, isDir),
            scheme = FileScheme.ROOT,
            isReadOnly = false
        )
    }

    override suspend fun exists(uri: String): Boolean = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val q = UnixStatParser.shellQuote(path)
        rootShell.exec("test -e $q || test -L $q").isSuccess
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val fs = rootShell.ensureFileSystemManager()
        val extFile = fs.getFile(path)
        if (!extFile.exists()) throw FileNotFoundException("Root file not found: $path")
        extFile.newInputStream()
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val path = VfsUri.parse(uri).path
            val fs = rootShell.ensureFileSystemManager()
            val extFile = fs.getFile(path)
            try {
                extFile.newOutputStream(append)
            } catch (e: IOException) {
                throw IOException(friendlyError("write $path", e.message), e)
            }
        }

    override suspend fun createDirectory(uri: String): FileNode = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val res = rootShell.exec("mkdir -p ${UnixStatParser.shellQuote(path)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("mkdir $path", res.err.joinToString("\n")))
        }
        stat(uri)
    }

    override suspend fun createFile(uri: String): FileNode = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val res = rootShell.exec("touch ${UnixStatParser.shellQuote(path)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("create file $path", res.err.joinToString("\n")))
        }
        stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val flag = if (recursive) "-rf" else "-f"
        val res = rootShell.exec("rm $flag ${UnixStatParser.shellQuote(path)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("delete $path", res.err.joinToString("\n")))
        }
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withContext(Dispatchers.IO) {
        val oldPath = VfsUri.parse(uri).path
        val newUri = VfsUri.replaceName(uri, newName)
        val newPath = VfsUri.parse(newUri).path
        val res = rootShell.exec(
            "mv ${UnixStatParser.shellQuote(oldPath)} ${UnixStatParser.shellQuote(newPath)}"
        )
        if (!res.isSuccess) {
            throw IOException(friendlyError("rename $oldPath", res.err.joinToString("\n")))
        }
        stat(newUri)
    }

    override suspend fun chmod(uri: String, octalMode: Int): Boolean {
        val path = VfsUri.parse(uri).path
        return rootShell.chmod(path, octalMode)
    }

    override suspend fun chown(uri: String, uid: Int, gid: Int): Boolean {
        val path = VfsUri.parse(uri).path
        return rootShell.chown(path, uid, gid)
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withContext(Dispatchers.IO) {
        val path = VfsUri.parse(uri).path
        val res = rootShell.exec("du -sb ${UnixStatParser.shellQuote(path)} 2>/dev/null")
        val firstToken = res.out.firstOrNull()?.trim()?.split(Regex("\\s+"))?.firstOrNull()
        firstToken?.toLongOrNull() ?: 0L
    }

    private fun friendlyError(action: String, detail: String?): String {
        return if (UnixStatParser.isReadOnlyFilesystemError(detail)) {
            "Read-only partition (EROFS) while trying to $action. Remount rw if supported by your kernel/system."
        } else {
            "Root operation failed ($action): ${detail.orEmpty().ifBlank { "unknown error" }}"
        }
    }
}
