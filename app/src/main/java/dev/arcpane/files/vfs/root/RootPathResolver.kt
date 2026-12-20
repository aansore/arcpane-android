package dev.arcpane.files.vfs.root

import dev.arcpane.files.vfs.VfsUri

/**
 * Resolves Android 11–15 FUSE-restricted paths (Android/data, Android/obb) to their underlying
 * /data/media/<userId>/... paths so Root mode bypasses scoped storage FUSE restrictions cleanly.
 */
object RootPathResolver {
    private val emulatedRegex = Regex("^/storage/emulated/(\\d+)(/.*)?$")
    private val sdcardRegex = Regex("^/sdcard(/.*)?$")
    private val restrictedSuffixRegex = Regex("^/Android/(data|obb)(/.*)?$", RegexOption.IGNORE_CASE)

    fun isAndroidRestrictedPath(path: String): Boolean {
        val norm = VfsUri.normalizePath(path)
        emulatedRegex.matchEntire(norm)?.let { match ->
            val rest = match.groupValues[2]
            return restrictedSuffixRegex.matches(rest)
        }
        sdcardRegex.matchEntire(norm)?.let { match ->
            val rest = match.groupValues[1]
            return restrictedSuffixRegex.matches(rest)
        }
        return false
    }

    fun toDataMediaPath(path: String): String? {
        val norm = VfsUri.normalizePath(path)
        emulatedRegex.matchEntire(norm)?.let { match ->
            val userId = match.groupValues[1]
            val rest = match.groupValues[2]
            return VfsUri.normalizePath("/data/media/$userId$rest")
        }
        sdcardRegex.matchEntire(norm)?.let { match ->
            val rest = match.groupValues[1]
            return VfsUri.normalizePath("/data/media/0$rest")
        }
        return null
    }
}
