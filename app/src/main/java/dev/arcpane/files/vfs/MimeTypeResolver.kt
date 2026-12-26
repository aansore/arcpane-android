package dev.arcpane.files.vfs

enum class MediaKind {
    IMAGE,
    VIDEO,
    AUDIO
}

/**
 * Pure Kotlin MIME resolver so VFS providers and unit tests do not depend on android.webkit.MimeTypeMap.
 */
object MimeTypeResolver {
    const val DIRECTORY = "inode/directory"
    const val OCTET_STREAM = "application/octet-stream"

    private val extensionMap = mapOf(
        // Text / Code / Config
        "txt" to "text/plain",
        "log" to "text/plain",
        "md" to "text/markdown",
        "markdown" to "text/markdown",
        "json" to "application/json",
        "xml" to "application/xml",
        "yaml" to "application/x-yaml",
        "yml" to "application/x-yaml",
        "toml" to "text/plain",
        "ini" to "text/plain",
        "conf" to "text/plain",
        "cfg" to "text/plain",
        "prop" to "text/plain",
        "properties" to "text/x-java-properties",
        "csv" to "text/csv",
        "kt" to "text/x-kotlin",
        "kts" to "text/x-kotlin",
        "java" to "text/x-java-source",
        "sh" to "application/x-sh",
        "bash" to "application/x-sh",
        "zsh" to "application/x-sh",
        "py" to "text/x-python",
        "js" to "application/javascript",
        "mjs" to "application/javascript",
        "ts" to "text/typescript",
        "c" to "text/x-csrc",
        "h" to "text/x-chdr",
        "cpp" to "text/x-c++src",
        "cc" to "text/x-c++src",
        "rs" to "text/x-rustsrc",
        "go" to "text/x-go",
        "sql" to "application/sql",
        "html" to "text/html",
        "htm" to "text/html",
        "css" to "text/css",
        "gradle" to "text/plain",
        "smali" to "text/plain",
        // Images
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "jpe" to "image/jpeg",
        "jfif" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "bmp" to "image/bmp",
        "svg" to "image/svg+xml",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "avif" to "image/avif",
        "ico" to "image/x-icon",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "dng" to "image/x-adobe-dng",
        // Audio
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "flac" to "audio/flac",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/opus",
        "m4a" to "audio/mp4",
        "m4b" to "audio/mp4",
        "aac" to "audio/aac",
        "amr" to "audio/amr",
        "wma" to "audio/x-ms-wma",
        "aiff" to "audio/aiff",
        "aif" to "audio/aiff",
        "ape" to "audio/x-ape",
        "mid" to "audio/midi",
        "midi" to "audio/midi",
        "wv" to "audio/x-wavpack",
        "ac3" to "audio/ac3",
        "mka" to "audio/x-matroska",
        // Video
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "avi" to "video/x-msvideo",
        "mov" to "video/quicktime",
        "3gp" to "video/3gpp",
        "3gpp" to "video/3gpp",
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "flv" to "video/x-flv",
        "f4v" to "video/x-f4v",
        "wmv" to "video/x-ms-wmv",
        "mpg" to "video/mpeg",
        "mpeg" to "video/mpeg",
        "ogv" to "video/ogg",
        "rmvb" to "video/vnd.rn-realvideo",
        "vob" to "video/dvd",
        // Archives & Packages
        "zip" to "application/zip",
        "apk" to "application/vnd.android.package-archive",
        "jar" to "application/java-archive",
        "7z" to "application/x-7z-compressed",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "tgz" to "application/gzip",
        "bz2" to "application/x-bzip2",
        "xz" to "application/x-xz",
        "rar" to "application/vnd.rar",
        // Documents
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        // Binary
        "so" to "application/x-sharedlib",
        "dex" to OCTET_STREAM,
        "img" to "application/octet-stream",
        "bin" to "application/octet-stream",
        "iso" to "application/x-iso9660-image"
    )

    private val textExtensions = setOf(
        "txt", "log", "md", "markdown", "json", "xml", "yaml", "yml", "toml",
        "ini", "conf", "cfg", "prop", "properties", "csv", "kt", "kts", "java",
        "sh", "bash", "zsh", "py", "js", "mjs", "ts", "c", "h", "cpp", "cc",
        "rs", "go", "sql", "html", "htm", "css", "gradle", "smali", "gitignore",
        "env", "rc", "pro", "svg", "bat", "cmd", "ps1", "dockerfile", "makefile"
    )

    private val archiveExtensions = setOf("zip", "7z", "tar", "gz", "tgz", "bz2", "xz", "rar")

    fun resolve(name: String, isDirectory: Boolean = false): String {
        if (isDirectory) return DIRECTORY
        val lower = name.lowercase()
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tar.xz")) {
            return "application/x-tar"
        }
        val dot = lower.lastIndexOf('.')
        if (dot < 0 || dot == lower.length - 1) return OCTET_STREAM
        val ext = lower.substring(dot + 1)
        return extensionMap[ext] ?: OCTET_STREAM
    }

    fun isLikelyText(node: FileNode): Boolean {
        if (node.isDirectory) return false
        if (node.mimeType.startsWith("text/")) return true
        if (node.mimeType == "application/json" ||
            node.mimeType == "application/xml" ||
            node.mimeType == "application/x-yaml" ||
            node.mimeType == "application/x-sh" ||
            node.mimeType == "application/javascript" ||
            node.mimeType == "application/sql"
        ) return true
        val lowerName = node.name.lowercase()
        if (lowerName in textExtensions) return true
        return node.extension in textExtensions
    }

    fun isImage(node: FileNode): Boolean =
        !node.isDirectory && node.mimeType.startsWith("image/")

    fun isVideo(node: FileNode): Boolean =
        !node.isDirectory && node.mimeType.startsWith("video/")

    fun isAudio(node: FileNode): Boolean =
        !node.isDirectory && node.mimeType.startsWith("audio/")

    fun mediaKind(node: FileNode): MediaKind? = when {
        node.isDirectory -> null
        node.mimeType.startsWith("image/") -> MediaKind.IMAGE
        node.mimeType.startsWith("video/") -> MediaKind.VIDEO
        node.mimeType.startsWith("audio/") -> MediaKind.AUDIO
        else -> null
    }

    fun isBrowseableArchive(name: String): Boolean {
        val lower = name.lowercase()
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz") ||
            lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") ||
            lower.endsWith(".tar.xz") || lower.endsWith(".txz")
        ) return true
        val dot = lower.lastIndexOf('.')
        if (dot < 0 || dot == lower.length - 1) return false
        val ext = lower.substring(dot + 1)
        return ext == "zip" || ext == "7z" || ext == "tar" || ext == "rar" || ext == "apk" || ext == "jar"
    }

    fun isKnownArchiveExtension(name: String): Boolean {
        val lower = name.lowercase()
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tar.xz")) {
            return true
        }
        val dot = lower.lastIndexOf('.')
        return dot >= 0 && lower.substring(dot + 1) in archiveExtensions
    }
}
