package dev.arcpane.files.vfs

/**
 * Supported virtual filesystem protocols in ArcPane.
 */
enum class FileScheme(val schemeName: String, val displayLabel: String) {
    LOCAL("local", "Local"),
    ROOT("root", "Root"),
    ARCHIVE("archive", "Archive"),
    FTP("ftp", "FTP"),
    SMB("smb", "SMB"),
    SFTP("sftp", "SFTP");

    companion object {
        fun fromSchemeName(raw: String): FileScheme {
            return entries.firstOrNull { it.schemeName.equals(raw, ignoreCase = true) }
                ?: LOCAL
        }
    }
}
