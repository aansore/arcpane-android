package dev.arcpane.files.vfs.archive

import dev.arcpane.files.vfs.VfsUri

data class RawArchiveEntry(
    val entryPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val isEncrypted: Boolean = false
)

data class VirtualArchiveEntry(
    val normalizedPath: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val isEncrypted: Boolean = false
)

/**
 * Normalizes raw archive member paths and computes direct virtual children for any folder path,
 * synthesizing missing intermediate directories automatically.
 */
object ArchivePathParser {
    fun normalizeEntryPath(rawPath: String): String {
        val cleaned = rawPath.replace('\\', '/').trim().removePrefix("./")
        return VfsUri.normalizePath(cleaned)
    }

    /**
     * Lists direct children under [targetDirPath] (e.g. "/" or "/a/b").
     */
    fun listChildren(
        entries: List<RawArchiveEntry>,
        targetDirPath: String
    ): List<VirtualArchiveEntry> {
        val dirNorm = VfsUri.normalizePath(targetDirPath)
        val prefix = if (dirNorm == "/") "/" else "$dirNorm/"
        val result = LinkedHashMap<String, VirtualArchiveEntry>()

        for (raw in entries) {
            val norm = normalizeEntryPath(raw.entryPath)
            if (norm == "/" || norm == dirNorm) continue
            if (!norm.startsWith(prefix)) continue

            val remainder = norm.substring(prefix.length)
            if (remainder.isEmpty()) continue

            val slashIdx = remainder.indexOf('/')
            if (slashIdx < 0) {
                // Direct child file or explicit directory
                val existing = result[remainder]
                if (existing == null || (!existing.isDirectory && raw.isDirectory)) {
                    result[remainder] = VirtualArchiveEntry(
                        normalizedPath = norm,
                        name = remainder,
                        isDirectory = raw.isDirectory,
                        size = if (raw.isDirectory) 0L else raw.size.coerceAtLeast(0L),
                        lastModified = raw.lastModified,
                        isEncrypted = raw.isEncrypted
                    )
                }
            } else {
                // Synthesized intermediate directory
                val folderName = remainder.substring(0, slashIdx)
                val folderPath = VfsUri.joinPath(dirNorm, folderName)
                if (folderName !in result) {
                    result[folderName] = VirtualArchiveEntry(
                        normalizedPath = folderPath,
                        name = folderName,
                        isDirectory = true,
                        size = 0L,
                        lastModified = raw.lastModified,
                        isEncrypted = false
                    )
                }
            }
        }
        return result.values.toList()
    }

    fun findEntry(
        entries: List<RawArchiveEntry>,
        targetPath: String
    ): VirtualArchiveEntry? {
        val norm = VfsUri.normalizePath(targetPath)
        if (norm == "/") {
            return VirtualArchiveEntry(
                normalizedPath = "/",
                name = "/",
                isDirectory = true,
                size = 0L,
                lastModified = 0L
            )
        }
        val parent = if (norm.lastIndexOf('/') <= 0) "/" else norm.substringBeforeLast('/')
        return listChildren(entries, parent).firstOrNull { it.normalizedPath == norm }
    }

    /**
     * Prevents zip-slip path traversal when extracting archive entries.
     */
    fun safeRelativePath(entryPath: String): String {
        val norm = normalizeEntryPath(entryPath)
        return norm.removePrefix("/")
    }
}
