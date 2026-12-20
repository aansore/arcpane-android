package dev.arcpane.files.vfs.archive

enum class ArchiveFormat(val label: String) {
    ZIP("ZIP"),
    SEVEN_Z("7Z"),
    TAR("TAR"),
    TAR_GZ("TAR.GZ"),
    TAR_BZ2("TAR.BZ2"),
    TAR_XZ("TAR.XZ"),
    RAR("RAR");

    companion object {
        fun detect(name: String): ArchiveFormat? {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> TAR_GZ
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") -> TAR_BZ2
                lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> TAR_XZ
                lower.endsWith(".tar") -> TAR
                lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar") -> ZIP
                lower.endsWith(".7z") -> SEVEN_Z
                lower.endsWith(".rar") -> RAR
                else -> null
            }
        }
    }
}

class ArchivePasswordRequiredException(
    message: String = "Password required or incorrect for archive"
) : Exception(message)

enum class ZipCompressionPreset(val label: String, val zip4jLevel: Int) {
    STORE("Store (Fastest)", 0),
    FAST("Fast", 3),
    NORMAL("Normal", 5),
    MAXIMUM("Maximum", 9)
}
