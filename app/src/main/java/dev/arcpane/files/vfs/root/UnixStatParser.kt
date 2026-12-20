package dev.arcpane.files.vfs.root

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin parser for Unix permission strings, Android toybox `stat`, and `ls -lan [--full-time]` lines.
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

    private val fullTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
    }
    private val isoShortFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }

    /**
     * Converts a 10-char Unix mode string (e.g. "drwxr-xr-x", "-rwsr-xr-x", "lrwxrwxrwx")
     * into an integer octal mode (e.g. 0755, 04755, 0777).
     */
    fun parsePermissionString(modeStr: String): Int? {
        val clean = modeStr.trim()
        if (clean.length < 10) return null
        val perms = clean.substring(1, 10)
        var mode = 0
        if (perms[0] == 'r') mode = mode or 0x100
        if (perms[1] == 'w') mode = mode or 0x80
        when (perms[2]) {
            'x' -> mode = mode or 0x40
            's' -> mode = mode or 0x840
            'S' -> mode = mode or 0x800
        }
        if (perms[3] == 'r') mode = mode or 0x20
        if (perms[4] == 'w') mode = mode or 0x10
        when (perms[5]) {
            'x' -> mode = mode or 0x8
            's' -> mode = mode or 0x408
            'S' -> mode = mode or 0x400
        }
        if (perms[6] == 'r') mode = mode or 0x4
        if (perms[7] == 'w') mode = mode or 0x2
        when (perms[8]) {
            'x' -> mode = mode or 0x1
            't' -> mode = mode or 0x201
            'T' -> mode = mode or 0x200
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
     * Parses a toybox-safe 7-field stat line: `stat -c '%a|%u|%g|%s|%Y|%F|%n'`
     * (also compatible with legacy 8-field lines including `%N`).
     */
    fun parseSimpleStatLine(line: String, symlinkTargetOverride: String? = null): StatMetadata? {
        return parseStatLine(line, symlinkTargetOverride)
    }

    fun parseStatLine(line: String, symlinkTargetOverride: String? = null): StatMetadata? {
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
        val isSymlink = symlinkTargetOverride != null ||
            typeStr.contains("symbolic link") ||
            quoted.contains(" -> ")
        val isDir = typeStr.contains("directory")
        val target = symlinkTargetOverride ?: if (isSymlink && quoted.contains(" -> ")) {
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
     * Parses Android toybox / busybox `ls -la`, `ls -lan`, and `ls -lan --full-time` lines.
     * Preserves spaces in filenames and handles device nodes (`major, minor`) cleanly.
     */
    fun parseLsLine(line: String): StatMetadata? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("total ")) return null

        // Match mode, links, uid, gid, (optional major, minor or size), and remainder starting at date
        val modeMatch = Regex(
            "^([bcdlps-][rwxstST-]{9})[.@+]?\\s+\\d+\\s+(\\S+)\\s+(\\S+)\\s+(?:\\d+,\\s*\\d+|(\\d+))\\s+(.+)$"
        ).matchEntire(trimmed) ?: return null

        val modeStr = modeMatch.groupValues[1]
        val octal = parsePermissionString(modeStr) ?: return null
        val uid = modeMatch.groupValues[2].toIntOrNull()
        val gid = modeMatch.groupValues[3].toIntOrNull()
        val size = modeMatch.groupValues[4].toLongOrNull() ?: 0L
        val afterSize = modeMatch.groupValues[5]

        // Format A (--full-time): 2026-12-20 12:34:56.123456789 +0000 filename
        val fullTimeMatch = Regex(
            "^(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{2}:\\d{2}:\\d{2})(?:\\.\\d+)?\\s+([+-]\\d{4})\\s+(.+)$"
        ).matchEntire(afterSize)

        // Format B (ISO short): 2026-12-20 12:34 filename
        val isoShortMatch = if (fullTimeMatch == null) {
            Regex("^(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{2}:\\d{2})\\s+(.+)$").matchEntire(afterSize)
        } else null

        // Format C (Classic): Dec 20 12:34 filename OR Dec 20  2026 filename
        val classicMatch = if (fullTimeMatch == null && isoShortMatch == null) {
            Regex("^[A-Za-z]{3}\\s+\\d{1,2}\\s+(?:\\d{2}:\\d{2}|\\d{4})\\s+(.+)$").matchEntire(afterSize)
        } else null

        val mtimeMillis: Long
        val rawName: String
        when {
            fullTimeMatch != null -> {
                val datePart = "${fullTimeMatch.groupValues[1]} ${fullTimeMatch.groupValues[2]} ${fullTimeMatch.groupValues[3]}"
                mtimeMillis = runCatching { fullTimeFormat.get()?.parse(datePart)?.time ?: 0L }.getOrDefault(0L)
                rawName = fullTimeMatch.groupValues[4]
            }
            isoShortMatch != null -> {
                val datePart = "${isoShortMatch.groupValues[1]} ${isoShortMatch.groupValues[2]}"
                mtimeMillis = runCatching { isoShortFormat.get()?.parse(datePart)?.time ?: 0L }.getOrDefault(0L)
                rawName = isoShortMatch.groupValues[3]
            }
            classicMatch != null -> {
                mtimeMillis = 0L
                rawName = classicMatch.groupValues[1]
            }
            else -> return null
        }

        val isDir = modeStr[0] == 'd'
        val isSymlink = modeStr[0] == 'l'
        val (name, target) = if (isSymlink && rawName.contains(" -> ")) {
            rawName.substringBefore(" -> ") to rawName.substringAfter(" -> ")
        } else {
            rawName to null
        }
        if (name == "." || name == "..") return null

        return StatMetadata(
            name = name,
            octalMode = octal,
            permissionsDisplay = modeStr,
            uid = uid,
            gid = gid,
            size = if (isDir) 0L else size,
            lastModifiedMillis = mtimeMillis,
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
