package dev.arcpane.files.vfs.root

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.FileSystemProvider
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.ProviderCapabilities
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64

/**
 * Root-privileged FileSystemProvider supporting all system directories (/, /system, /vendor, /data,
 * /proc, /sys, /apex, /mnt, etc.) plus Android 11–15 Android/data & Android/obb via /data/media/<userId>/.
 * Parses stdout even when `ls` exits non-zero on partial mountpoint errors, and chunks shell fallback writes.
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

    private suspend fun resolveEffectivePath(vfsPath: String): String {
        val norm = VfsUri.normalizePath(vfsPath)
        if (RootPathResolver.isAndroidRestrictedPath(norm)) {
            val mapped = RootPathResolver.toDataMediaPath(norm)
            if (mapped != null) {
                val qMapped = UnixStatParser.shellQuote(mapped)
                if (rootShell.exec("test -e $qMapped || test -L $qMapped").isSuccess) {
                    return mapped
                }
            }
        }
        return norm
    }

    override suspend fun list(uri: String): List<FileNode> = withContext(Dispatchers.IO) {
        val vfsPath = VfsUri.parse(uri).path
        val effPath = resolveEffectivePath(vfsPath)
        val dirArg = if (effPath == "/") "/" else "${effPath.trimEnd('/')}/"
        val qDir = UnixStatParser.shellQuote(dirArg)
        val qEff = UnixStatParser.shellQuote(effPath)

        // Tier 1: toybox/coreutils ls -lan --full-time (ignore exit code if valid lines were produced,
        // because /, /mnt, /proc, /sys, /apex often return exit code 1 for one unreadable mountpoint)
        val fullTimeRes = rootShell.exec("ls -lan --full-time $qDir 2>/dev/null")
        val fullTimeParsed = fullTimeRes.out.mapNotNull { UnixStatParser.parseLsLine(it) }

        val rawMetas = when {
            fullTimeParsed.isNotEmpty() -> fullTimeParsed
            else -> {
                // Tier 2: universal ls -lan fallback
                val lsLanRes = rootShell.exec("ls -lan $qDir 2>/dev/null")
                val lsLanParsed = lsLanRes.out.mapNotNull { UnixStatParser.parseLsLine(it) }
                if (lsLanParsed.isNotEmpty()) {
                    lsLanParsed
                } else {
                    // Tier 2.5: minimal busybox ls -la fallback (no -n flag)
                    val lsLaRes = rootShell.exec("ls -la $qDir 2>/dev/null")
                    val lsLaParsed = lsLaRes.out.mapNotNull { UnixStatParser.parseLsLine(it) }
                    if (lsLaParsed.isNotEmpty()) {
                        lsLaParsed
                    } else {
                        // All ls tiers returned empty: verify whether this is actually a directory
                        val isRealDir = rootShell.exec("test -d $qEff 2>/dev/null").isSuccess
                        if (isRealDir) {
                            // Tier 3: libsu FileSystemManager fallback
                            val fsFallback = runCatching {
                                val fs = rootShell.ensureFileSystemManager()
                                val extDir = fs.getFile(effPath)
                                val children = extDir.listFiles() ?: return@runCatching null
                                children.map { f ->
                                    val isDir = f.isDirectory
                                    val childPath = VfsUri.joinPath(vfsPath, f.name)
                                    FileNode(
                                        uri = VfsUri.root(childPath),
                                        path = childPath,
                                        name = f.name,
                                        isDirectory = isDir,
                                        size = if (isDir) 0L else f.length(),
                                        lastModified = f.lastModified(),
                                        mimeType = MimeTypeResolver.resolve(f.name, isDir),
                                        scheme = FileScheme.ROOT,
                                        isReadOnly = false
                                    )
                                }
                            }.getOrNull()
                            if (!fsFallback.isNullOrEmpty()) return@withContext fsFallback

                            // Tier 4: ls -1A fallback for virtual filesystems like /proc or /sys
                            val simpleNames = rootShell.exec("ls -1A $qDir 2>/dev/null").out
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && it != "." && it != ".." }
                            if (simpleNames.isNotEmpty()) {
                                val dirNames = rootShell.exec(
                                    simpleNames.joinToString("; ") { name ->
                                        val childEff = UnixStatParser.shellQuote(VfsUri.joinPath(effPath, name))
                                        "test -d $childEff 2>/dev/null && echo ${UnixStatParser.shellQuote(name)}"
                                    }
                                ).out.map { it.trim() }.toSet()
                                return@withContext simpleNames.map { name ->
                                    val childPath = VfsUri.joinPath(vfsPath, name)
                                    val isDir = name in dirNames
                                    FileNode(
                                        uri = VfsUri.root(childPath),
                                        path = childPath,
                                        name = name,
                                        isDirectory = isDir,
                                        size = 0L,
                                        lastModified = 0L,
                                        mimeType = MimeTypeResolver.resolve(name, isDir),
                                        scheme = FileScheme.ROOT,
                                        isReadOnly = false
                                    )
                                }
                            }
                            return@withContext emptyList()
                        }

                        // Not verified as directory by shell; try FileSystemManager before failing
                        val fsFallback = runCatching {
                            val fs = rootShell.ensureFileSystemManager()
                            val extDir = fs.getFile(effPath)
                            val children = extDir.listFiles() ?: return@runCatching null
                            children.map { f ->
                                val isDir = f.isDirectory
                                val childPath = VfsUri.joinPath(vfsPath, f.name)
                                FileNode(
                                    uri = VfsUri.root(childPath),
                                    path = childPath,
                                    name = f.name,
                                    isDirectory = isDir,
                                    size = if (isDir) 0L else f.length(),
                                    lastModified = f.lastModified(),
                                    mimeType = MimeTypeResolver.resolve(f.name, isDir),
                                    scheme = FileScheme.ROOT,
                                    isReadOnly = false
                                )
                            }
                        }.getOrNull()
                        if (fsFallback != null) return@withContext fsFallback

                        val err = lsLanRes.err.joinToString("\n")
                            .ifBlank { lsLaRes.err.joinToString("\n") }
                            .ifBlank { fullTimeRes.err.joinToString("\n") }
                        throw IOException(friendlyError("list $vfsPath", err))
                    }
                }
            }
        }

        // Resolve which symlinks point to directories in one fast shell command
        val symlinkNames = rawMetas.filter { it.symlinkTarget != null }.map { it.name }
        val dirSymlinks = if (symlinkNames.isNotEmpty()) {
            val checkScript = symlinkNames.joinToString("; ") { name ->
                val childEff = UnixStatParser.shellQuote(VfsUri.joinPath(effPath, name))
                "test -d $childEff 2>/dev/null && echo ${UnixStatParser.shellQuote(name)}"
            }
            rootShell.exec(checkScript).out.map { it.trim() }.toSet()
        } else {
            emptySet()
        }

        rawMetas.map { meta ->
            val childPath = VfsUri.joinPath(vfsPath, meta.name)
            val isDir = meta.isDirectory || meta.name in dirSymlinks
            FileNode(
                uri = VfsUri.root(childPath),
                path = childPath,
                name = meta.name,
                isDirectory = isDir,
                size = if (isDir) 0L else meta.size,
                lastModified = meta.lastModifiedMillis,
                unixMode = meta.octalMode,
                permissionsDisplay = meta.permissionsDisplay,
                uid = meta.uid,
                gid = meta.gid,
                symlinkTarget = meta.symlinkTarget,
                mimeType = MimeTypeResolver.resolve(meta.name, isDir),
                scheme = FileScheme.ROOT,
                isReadOnly = false
            )
        }
    }

    override suspend fun stat(uri: String): FileNode = withContext(Dispatchers.IO) {
        val vfsPath = VfsUri.parse(uri).path
        val effPath = resolveEffectivePath(vfsPath)
        val q = UnixStatParser.shellQuote(effPath)

        val statRes = rootShell.exec("stat -c '%a|%u|%g|%s|%Y|%F|%n' $q 2>/dev/null")
        val rawLine = statRes.out.firstOrNull()
        val symlinkTarget = if (rawLine != null && rawLine.lowercase().contains("symbolic link")) {
            rootShell.exec("readlink $q 2>/dev/null").out.firstOrNull()?.trim()
        } else null

        val meta = rawLine?.let { UnixStatParser.parseSimpleStatLine(it, symlinkTarget) }
        if (meta != null) {
            val isDir = meta.isDirectory || (symlinkTarget != null && rootShell.exec("test -d $q 2>/dev/null").isSuccess)
            val displayName = vfsPath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
            return@withContext FileNode(
                uri = VfsUri.root(vfsPath),
                path = vfsPath,
                name = displayName,
                isDirectory = isDir,
                size = if (isDir) 0L else meta.size,
                lastModified = meta.lastModifiedMillis,
                unixMode = meta.octalMode,
                permissionsDisplay = meta.permissionsDisplay,
                uid = meta.uid,
                gid = meta.gid,
                symlinkTarget = meta.symlinkTarget,
                mimeType = MimeTypeResolver.resolve(displayName, isDir),
                scheme = FileScheme.ROOT,
                isReadOnly = false
            )
        }

        // Fallback to ls -land
        val lsRes = rootShell.exec("ls -land $q 2>/dev/null")
        val lsMeta = lsRes.out.firstOrNull()?.let { UnixStatParser.parseLsLine(it) }
        if (lsMeta != null) {
            val displayName = vfsPath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
            val isDir = lsMeta.isDirectory || (lsMeta.symlinkTarget != null && rootShell.exec("test -d $q 2>/dev/null").isSuccess)
            return@withContext FileNode(
                uri = VfsUri.root(vfsPath),
                path = vfsPath,
                name = displayName,
                isDirectory = isDir,
                size = if (isDir) 0L else lsMeta.size,
                lastModified = lsMeta.lastModifiedMillis,
                unixMode = lsMeta.octalMode,
                permissionsDisplay = lsMeta.permissionsDisplay,
                uid = lsMeta.uid,
                gid = lsMeta.gid,
                symlinkTarget = lsMeta.symlinkTarget,
                mimeType = MimeTypeResolver.resolve(displayName, isDir),
                scheme = FileScheme.ROOT,
                isReadOnly = false
            )
        }

        // Fallback to libsu FileSystemManager
        val fs = rootShell.ensureFileSystemManager()
        val extFile = fs.getFile(effPath)
        if (!extFile.exists()) throw FileNotFoundException("Root path not found: $vfsPath")
        val isDir = extFile.isDirectory
        val name = vfsPath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
        FileNode(
            uri = VfsUri.root(vfsPath),
            path = vfsPath,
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
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        val q = UnixStatParser.shellQuote(effPath)
        rootShell.exec("test -e $q || test -L $q").isSuccess
    }

    override suspend fun openInputStream(uri: String): InputStream = withContext(Dispatchers.IO) {
        val vfsPath = VfsUri.parse(uri).path
        val effPath = resolveEffectivePath(vfsPath)
        runCatching {
            val fs = rootShell.ensureFileSystemManager()
            val extFile = fs.getFile(effPath)
            if (!extFile.exists()) throw FileNotFoundException("Root file not found: $vfsPath")
            extFile.newInputStream()
        }.getOrElse {
            // Shell base64 fallback for restricted SELinux / KernelSU environments
            val q = UnixStatParser.shellQuote(effPath)
            val res = rootShell.exec("base64 -w0 $q 2>/dev/null || base64 $q")
            if (!res.isSuccess) {
                throw IOException(friendlyError("read $vfsPath", res.err.joinToString("\n")))
            }
            val joined = res.out.joinToString("").trim()
            val bytes = Base64.getDecoder().decode(joined)
            ByteArrayInputStream(bytes)
        }
    }

    override suspend fun openOutputStream(uri: String, append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            val vfsPath = VfsUri.parse(uri).path
            val effPath = resolveEffectivePath(vfsPath)
            try {
                val fs = rootShell.ensureFileSystemManager()
                val extFile = fs.getFile(effPath)
                extFile.newOutputStream(append)
            } catch (_: Throwable) {
                // Chunked base64 fallback so large files never exceed Linux ARG_MAX
                val q = UnixStatParser.shellQuote(effPath)
                object : ByteArrayOutputStream() {
                    override fun close() {
                        super.close()
                        val data = toByteArray()
                        val b64 = Base64.getEncoder().encodeToString(data)
                        if (!append) {
                            val initRes = com.topjohnwu.superuser.Shell.cmd(": > $q").exec()
                            if (!initRes.isSuccess) {
                                throw IOException(friendlyError("write $vfsPath", initRes.err.joinToString("\n")))
                            }
                        }
                        val chunkSize = 32_768
                        var offset = 0
                        while (offset < b64.length) {
                            val end = minOf(offset + chunkSize, b64.length)
                            val chunk = b64.substring(offset, end)
                            val res = com.topjohnwu.superuser.Shell.cmd(
                                "printf '%s' '$chunk' | base64 -d >> $q"
                            ).exec()
                            if (!res.isSuccess) {
                                throw IOException(friendlyError("write $vfsPath", res.err.joinToString("\n")))
                            }
                            offset = end
                        }
                    }
                }
            }
        }

    override suspend fun createDirectory(uri: String): FileNode = withContext(Dispatchers.IO) {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        val res = rootShell.exec("mkdir -p ${UnixStatParser.shellQuote(effPath)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("mkdir $effPath", res.err.joinToString("\n")))
        }
        stat(uri)
    }

    override suspend fun createFile(uri: String): FileNode = withContext(Dispatchers.IO) {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        val res = rootShell.exec("touch ${UnixStatParser.shellQuote(effPath)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("create file $effPath", res.err.joinToString("\n")))
        }
        stat(uri)
    }

    override suspend fun delete(uri: String, recursive: Boolean) = withContext(Dispatchers.IO) {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        val flag = if (recursive) "-rf" else "-f"
        val res = rootShell.exec("rm $flag ${UnixStatParser.shellQuote(effPath)}")
        if (!res.isSuccess) {
            throw IOException(friendlyError("delete $effPath", res.err.joinToString("\n")))
        }
    }

    override suspend fun rename(uri: String, newName: String): FileNode = withContext(Dispatchers.IO) {
        val oldEff = resolveEffectivePath(VfsUri.parse(uri).path)
        val newUri = VfsUri.replaceName(uri, newName)
        val newEff = resolveEffectivePath(VfsUri.parse(newUri).path)
        val res = rootShell.exec(
            "mv ${UnixStatParser.shellQuote(oldEff)} ${UnixStatParser.shellQuote(newEff)}"
        )
        if (!res.isSuccess) {
            throw IOException(friendlyError("rename $oldEff", res.err.joinToString("\n")))
        }
        stat(newUri)
    }

    override suspend fun chmod(uri: String, octalMode: Int): Boolean {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        return rootShell.chmod(effPath, octalMode)
    }

    override suspend fun chown(uri: String, uid: Int, gid: Int): Boolean {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        return rootShell.chown(effPath, uid, gid)
    }

    override suspend fun calculateDirectorySize(uri: String): Long = withContext(Dispatchers.IO) {
        val effPath = resolveEffectivePath(VfsUri.parse(uri).path)
        val res = rootShell.exec("du -sb ${UnixStatParser.shellQuote(effPath)} 2>/dev/null")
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
