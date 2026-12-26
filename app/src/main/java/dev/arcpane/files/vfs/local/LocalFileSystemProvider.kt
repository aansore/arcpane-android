package dev.arcpane.files.vfs.local

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

class LocalFileSystemProvider : FileSystemProvider {
    override val scheme: FileScheme = FileScheme.LOCAL
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canWrite = true,
        canDelete = true,
        canRename = true,
        canChmod = true,
        canChown = false,
        requiresStagingForEditor = false
    )

    override suspend fun list(uri: String): List<FileNode> = withContext(Dispatchers.IO) {
        val dir = resolveFile(uri)
        if (!dir.exists()) throw FileNotFoundException("Directory not found: ${dir.absolutePath}")
        if (!dir.isDirectory) throw IOException("Not a directory: ${dir.absolutePath}")
        val children = dir.listFiles()
            ?: throw IOException("Permission denied or unreadable directory: ${dir.absolutePath}")
        val includeChildCount = children.size <= 120
        children.map { toFileNode(it, includeChildCount) }
    }

    override suspend fun stat(uri: String): FileNode = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        if (!file.exists() && !Files.isSymbolicLink(file.toPath())) {
            throw FileNotFoundException("File not found: ${file.absolutePath}")
        }
        toFileNode(file)
    }

    override suspend fun exists(uri: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        file.exists() || Files.isSymbolicLink(file.toPath())
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        if (!file.exists()) throw FileNotFoundException("File not found: ${file.absolutePath}")
        FileInputStream(file)
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val file = resolveFile(uri)
            file.parentFile?.let { parent ->
                if (!parent.exists() && !parent.mkdirs()) {
                    throw IOException("Failed to create parent directory: ${parent.absolutePath}")
                }
            }
            FileOutputStream(file, append)
        }

    override suspend fun createDirectory(uri: String): FileNode = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        if (!file.exists() && !file.mkdirs()) {
            throw IOException("Failed to create directory: ${file.absolutePath}")
        }
        toFileNode(file)
    }

    override suspend fun createFile(uri: String): FileNode = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        file.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) {
                throw IOException("Failed to create parent directory: ${parent.absolutePath}")
            }
        }
        if (!file.exists() && !file.createNewFile()) {
            throw IOException("Failed to create file: ${file.absolutePath}")
        }
        toFileNode(file)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        if (!file.exists() && !Files.isSymbolicLink(file.toPath())) return@withContext
        val deleted = if (recursive) file.deleteRecursively() else file.delete()
        if (!deleted) {
            throw IOException("Failed to delete: ${file.absolutePath}")
        }
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withContext(Dispatchers.IO) {
        val file = resolveFile(uri)
        if (!file.exists() && !Files.isSymbolicLink(file.toPath())) {
            throw FileNotFoundException("File not found: ${file.absolutePath}")
        }
        val parent = file.parentFile ?: throw IOException("Cannot rename root directory")
        val target = File(parent, newName)
        if (target.exists()) {
            throw IOException("Target already exists: ${target.name}")
        }
        if (!file.renameTo(target)) {
            throw IOException("Failed to rename ${file.name} to $newName")
        }
        toFileNode(target)
    }

    override suspend fun chmod(uri: String, octalMode: Int): Boolean = withContext(Dispatchers.IO) {
        val path = resolveFile(uri).toPath()
        runCatching {
            val perms = octalToPosixPermissions(octalMode)
            Files.setPosixFilePermissions(path, perms)
            true
        }.getOrDefault(false)
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withContext(Dispatchers.IO) {
        val root = resolveFile(uri)
        if (!root.exists()) return@withContext 0L
        if (!root.isDirectory) return@withContext root.length()
        var total = 0L
        root.walkTopDown()
            .onFail { _, _ -> }
            .forEach { file ->
                if (file.isFile && !Files.isSymbolicLink(file.toPath())) {
                    total += file.length()
                }
            }
        total
    }

    fun resolveFile(uri: String): File {
        val parsed = VfsUri.parse(uri)
        return File(parsed.path)
    }

    private fun toFileNode(file: File, includeChildCount: Boolean = false): FileNode {
        val nioPath = file.toPath()
        val symlinkTarget = runCatching {
            if (Files.isSymbolicLink(nioPath)) Files.readSymbolicLink(nioPath).toString() else null
        }.getOrNull()

        var unixMode: Int? = null
        var permDisplay: String? = null
        val isDir = file.isDirectory

        runCatching {
            val attrs = Files.readAttributes(
                nioPath,
                PosixFileAttributes::class.java,
                LinkOption.NOFOLLOW_LINKS
            )
            val perms = attrs.permissions()
            unixMode = posixPermissionsToOctal(perms)
            val prefix = when {
                symlinkTarget != null -> 'l'
                attrs.isDirectory -> 'd'
                else -> '-'
            }
            permDisplay = prefix + PosixFilePermissions.toString(perms)
        }

        val childCount = if (isDir && includeChildCount) {
            runCatching { file.list()?.size }.getOrNull()
        } else {
            null
        }

        val name = file.name.ifEmpty { "/" }
        val normalizedPath = VfsUri.normalizePath(file.absolutePath)
        return FileNode(
            uri = VfsUri.local(normalizedPath),
            path = normalizedPath,
            name = name,
            isDirectory = isDir,
            size = if (isDir) 0L else file.length(),
            lastModified = file.lastModified(),
            unixMode = unixMode,
            permissionsDisplay = permDisplay,
            uid = null,
            gid = null,
            symlinkTarget = symlinkTarget,
            mimeType = MimeTypeResolver.resolve(name, isDir),
            scheme = FileScheme.LOCAL,
            connectionId = null,
            isReadOnly = !file.canWrite(),
            childCount = childCount
        )
    }

    companion object {
        fun posixPermissionsToOctal(perms: Set<PosixFilePermission>): Int {
            var mode = 0
            if (PosixFilePermission.OWNER_READ in perms) mode = mode or 0x100
            if (PosixFilePermission.OWNER_WRITE in perms) mode = mode or 0x80
            if (PosixFilePermission.OWNER_EXECUTE in perms) mode = mode or 0x40
            if (PosixFilePermission.GROUP_READ in perms) mode = mode or 0x20
            if (PosixFilePermission.GROUP_WRITE in perms) mode = mode or 0x10
            if (PosixFilePermission.GROUP_EXECUTE in perms) mode = mode or 0x8
            if (PosixFilePermission.OTHERS_READ in perms) mode = mode or 0x4
            if (PosixFilePermission.OTHERS_WRITE in perms) mode = mode or 0x2
            if (PosixFilePermission.OTHERS_EXECUTE in perms) mode = mode or 0x1
            return mode
        }

        fun octalToPosixPermissions(octalMode: Int): Set<PosixFilePermission> {
            val result = mutableSetOf<PosixFilePermission>()
            if ((octalMode and 0x100) != 0) result += PosixFilePermission.OWNER_READ
            if ((octalMode and 0x80) != 0) result += PosixFilePermission.OWNER_WRITE
            if ((octalMode and 0x40) != 0) result += PosixFilePermission.OWNER_EXECUTE
            if ((octalMode and 0x20) != 0) result += PosixFilePermission.GROUP_READ
            if ((octalMode and 0x10) != 0) result += PosixFilePermission.GROUP_WRITE
            if ((octalMode and 0x8) != 0) result += PosixFilePermission.GROUP_EXECUTE
            if ((octalMode and 0x4) != 0) result += PosixFilePermission.OTHERS_READ
            if ((octalMode and 0x2) != 0) result += PosixFilePermission.OTHERS_WRITE
            if ((octalMode and 0x1) != 0) result += PosixFilePermission.OTHERS_EXECUTE
            return result
        }
    }
}
