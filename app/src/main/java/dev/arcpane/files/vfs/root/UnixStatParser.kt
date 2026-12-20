package dev.arcpane.files.vfs.root

/**
 * Pure Kotlin parser for Unix permission strings, `stat` output, and `ls -la` fallback lines.
 */
object UnixStatParser {

    data class StatMetadata(
        val name: String,
        val octalMode: Int,
        val permissionsDisplay: String,
        val uid: Int?,
        val gid: Int?,
        val size: Long,
        val lastModifiedMillis: Long,
        val isDirectory: Boolean,
        val symlinkTarget: String?
    )

    /**
     * Converts a 10-char Unix mode string (e.g. "drwxr-xr-x", "-rwsr-xr-x", "lrwxrwxrwx")
     * into an integer octal mode (e.g. 0755, 04755, 0777).
     */
    fun parsePermissionString(modeStr: String): Int? {
        val clean = modeStr.trim()
        if (clean.length < 10) return null
        val perms = clean.substring(1, 10)
        var mode = 0
        // Owner
        if (perms[0] == 'r') mode = mode or 0x100
        if (perms[1] == 'w') mode = mode or 0x80
        when (perms[2]) {
            'x' -> mode = mode or 0x40
            's' -> mode = mode or 0x840 // suid + x
            'S' -> mode = mode or 0x800 // suid only
        }
        // Group
        if (perms[3] == 'r') mode = mode or 0x20
        if (perms[4] == 'w') mode = mode or 0x10
        when (perms[5]) {
            'x' -> mode = mode or 0x8
            's' -> mode = mode or 0x408 // sgid + x
            'S' -> mode = mode or 0x400 // sgid only
        }
        // Others
        if (perms[6] == 'r') mode = mode or 0x4
        if (perms[7] == 'w') mode = mode or 0x2
        when (perms[8]) {
            'x' -> mode = mode or 0x1
            't' -> mode = mode or 0x201 // sticky + x
            'T' -> mode = mode or 0x200 // sticky only
        }
        return mode
    }

    /**
     * Formats an octal mode integer (e.g. 0755 or 04755) into a 10-character Unix mode string.
     */
    fun formatUnixMode(octalMode: Int, isDirectory: Boolean, isSymlink: Boolean): String {
        val sb = StringBuilder(10)
        sb.append(
            when {
                isSymlink -> 'l'
                isDirectory -> 'd'
                else -> '-'
            }
        )
        sb.append(if ((octalMode and 0x100) != 0) 'r' else '-')
        sb.append(if ((octalMode and 0x80) != 0) 'w' else '-')
        sb.append(
            when {
                (octalMode and 0x800) != 0 && (octalMode and 0x40) != 0 -> 's'
                (octalMode and 0x800) != 0 -> 'S'
                (octalMode and 0x40) != 0 -> 'x'
                else -> '-'
            }
        )
        sb.append(if ((octalMode and 0x20) != 0) 'r' else '-')
        sb.append(if ((octalMode and 0x10) != 0) 'w' else '-')
        sb.append(
            when {
                (octalMode and 0x400) != 0 && (octalMode and 0x8) != 0 -> 's'
                (octalMode and 0x400) != 0 -> 'S'
                (octalMode and 0x8) != 0 -> 'x'
                else -> '-'
            }
        )
        sb.append(if ((octalMode and 0x4) != 0) 'r' else '-')
        sb.append(if ((octalMode and 0x2) != 0) 'w' else '-')
        sb.append(
            when {
                (octalMode and 0x200) != 0 && (octalMode and 0x1) != 0 -> 't'
                (octalMode and 0x200) != 0 -> 'T'
                (octalMode and 0x1) != 0 -> 'x'
                else -> '-'
            }
        )
        return sb.toString()
    }

    /**
     * Parses a single line produced by:
     * `stat -c '%a|%u|%g|%s|%Y|%F|%n|%N'`
     * Note: %N may contain `'name' -> 'target'` for symlinks.
     */
    fun parseStatLine(line: String): StatMetadata? {
        val parts = line.split('|', limit = 8)
        if (parts.size < 7) return null
        val octalMode = parts[0].trim().toIntOrNull(8) ?: return null
        val uid = parts[1].trim().toIntOrNull()
        val gid = parts[2].trim().toIntOrNull()
        val size = parts[3].trim().toLongOrNull() ?: 0L
        val mtimeSec = parts[4].trim().toLongOrNull() ?: 0L
        val typeStr = parts[5].trim().lowercase()
        val rawPath = parts[6].trim()
        val quoted = if (parts.size >= 8) parts[7].trim() else ""

        val name = rawPath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
        val isSymlink = typeStr.contains("symbolic link") || quoted.contains(" -> ")
        val isDir = typeStr.contains("directory")
        val target = if (isSymlink && quoted.contains(" -> ")) {
            quoted.substringAfter(" -> ").trim().removeSurrounding("'").removeSurrounding("`", "'")
        } else {
            null
        }
        return StatMetadata(
            name = name,
            octalMode = octalMode,
            permissionsDisplay = formatUnixMode(octalMode, isDir, isSymlink),
            uid = uid,
            gid = gid,
            size = if (isDir) 0L else size,
            lastModifiedMillis = mtimeSec * 1000L,
            isDirectory = isDir,
            symlinkTarget = target
        )
    }

    /**
     * Parses a single output line from `ls -la`.
     */
    fun parseLsLine(line: String): StatMetadata? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("total ")) return null
        // Typical Android toybox ls -la:
        // drwxr-xr-x 2 root root 4096 2026-01-01 12:00 bin
        // lrwxrwxrwx 1 root root   11 2026-01-01 12:00 bin -> /system/bin
        val tokens = trimmed.split(Regex("\\s+"))
        if (tokens.size < 7) return null
        val modeStr = tokens[0]
        if (modeStr.length < 10) return null
        val octal = parsePermissionString(modeStr) ?: return null
        val isDir = modeStr[0] == 'd'
        val isSymlink = modeStr[0] == 'l'
        val uid = tokens[2].toIntOrNull()
        val gid = tokens[3].toIntOrNull()
        val size = tokens[4].toLongOrNull() ?: 0L

        // Find where the filename starts (after date+time or month+day+time)
        val nameStartToken = if (tokens.size >= 8 && tokens[5].contains('-')) 7 else 8
        if (tokens.size <= nameStartToken) return null
        val restName = tokens.subList(nameStartToken, tokens.size).joinToString(" ")
        val (name, target) = if (isSymlink && restName.contains(" -> ")) {
            restName.substringBefore(" -> ") to restName.substringAfter(" -> ")
        } else {
            restName to null
        }
        if (name == "." || name == "..") return null

        return StatMetadata(
            name = name,
            octalMode = octal,
            permissionsDisplay = modeStr.substring(0, 10),
            uid = uid,
            gid = gid,
            size = if (isDir) 0L else size,
            lastModifiedMillis = 0L,
            isDirectory = isDir,
            symlinkTarget = target
        )
    }

    fun formatOctal(octalMode: Int): String = "%04o".format(octalMode and 0xFFF)

    fun isReadOnlyFilesystemError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return lower.contains("read-only file system") || lower.contains("erofs")
    }

    fun shellQuote(path: String): String = "'" + path.replace("'", "'\"'\"'") + "'"
}
