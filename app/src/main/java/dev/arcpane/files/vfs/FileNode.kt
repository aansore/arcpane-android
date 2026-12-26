package dev.arcpane.files.vfs

/**
 * Immutable representation of a file or directory across all VFS providers.
 */
data class FileNode(
    val uri: String,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val unixMode: Int? = null,
    val permissionsDisplay: String? = null,
    val uid: Int? = null,
    val gid: Int? = null,
    val symlinkTarget: String? = null,
    val mimeType: String,
    val scheme: FileScheme,
    val connectionId: String? = null,
    val isReadOnly: Boolean = false,
    val childCount: Int? = null
) {
    val extension: String
        get() {
            if (isDirectory) return ""
            val dot = name.lastIndexOf('.')
            return if (dot > 0 && dot < name.length - 1) {
                name.substring(dot + 1).lowercase()
            } else {
                ""
            }
        }

    val isHidden: Boolean
        get() = name.startsWith(".")

    val isSymlink: Boolean
        get() = symlinkTarget != null

    val octalPermissions: String?
        get() = unixMode?.let { "%04o".format(it and 0xFFF) }
}
