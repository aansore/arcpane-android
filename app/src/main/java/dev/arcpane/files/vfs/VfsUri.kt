package dev.arcpane.files.vfs

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Parsed representation of an ArcPane canonical VFS URI.
 *
 * Canonical forms:
 * - local:///storage/emulated/0/Download
 * - root:///system/build.prop
 * - archive://<urlEncodedContainerUri>!<innerPath>
 * - ftp://<connectionId>/pub/files
 * - smb://<connectionId>/docs/readme.txt
 * - sftp://<connectionId>/etc/hosts
 */
data class ParsedVfsUri(
    val scheme: FileScheme,
    val path: String,
    val connectionId: String? = null,
    val archiveContainerUri: String? = null
)

object VfsUri {
    fun local(path: String): String {
        val norm = normalizePath(path)
        return "local://$norm"
    }

    fun root(path: String): String {
        val norm = normalizePath(path)
        return "root://$norm"
    }

    fun archive(containerUri: String, innerPath: String = "/"): String {
        val encoded = URLEncoder.encode(containerUri, StandardCharsets.UTF_8.name())
        val normInner = normalizePath(innerPath)
        return "archive://$encoded!$normInner"
    }

    fun remote(scheme: FileScheme, connectionId: String, path: String = "/"): String {
        require(scheme == FileScheme.FTP || scheme == FileScheme.SMB || scheme == FileScheme.SFTP) {
            "Expected remote scheme, got $scheme"
        }
        val norm = normalizePath(path)
        val encodedId = URLEncoder.encode(connectionId, StandardCharsets.UTF_8.name())
        return "${scheme.schemeName}://$encodedId$norm"
    }

    fun parse(rawUri: String): ParsedVfsUri {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return ParsedVfsUri(FileScheme.LOCAL, "/")
        }
        if (trimmed.startsWith("/")) {
            return ParsedVfsUri(FileScheme.LOCAL, normalizePath(trimmed))
        }
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) {
            return ParsedVfsUri(FileScheme.LOCAL, normalizePath(trimmed))
        }
        val scheme = FileScheme.fromSchemeName(trimmed.substring(0, schemeSep))
        val rest = trimmed.substring(schemeSep + 3)

        return when (scheme) {
            FileScheme.LOCAL, FileScheme.ROOT -> {
                ParsedVfsUri(scheme = scheme, path = normalizePath(rest))
            }

            FileScheme.ARCHIVE -> {
                val bang = rest.indexOf('!')
                if (bang < 0) {
                    val container = URLDecoder.decode(rest, StandardCharsets.UTF_8.name())
                    ParsedVfsUri(
                        scheme = FileScheme.ARCHIVE,
                        path = "/",
                        archiveContainerUri = container
                    )
                } else {
                    val container = URLDecoder.decode(rest.substring(0, bang), StandardCharsets.UTF_8.name())
                    val inner = normalizePath(rest.substring(bang + 1))
                    ParsedVfsUri(
                        scheme = FileScheme.ARCHIVE,
                        path = inner,
                        archiveContainerUri = container
                    )
                }
            }

            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP -> {
                val slash = rest.indexOf('/')
                if (slash < 0) {
                    val connId = URLDecoder.decode(rest, StandardCharsets.UTF_8.name())
                    ParsedVfsUri(scheme = scheme, path = "/", connectionId = connId)
                } else {
                    val connId = URLDecoder.decode(rest.substring(0, slash), StandardCharsets.UTF_8.name())
                    val path = normalizePath(rest.substring(slash))
                    ParsedVfsUri(scheme = scheme, path = path, connectionId = connId)
                }
            }
        }
    }

    fun normalizePath(rawPath: String): String {
        val replaced = rawPath.replace('\\', '/')
        val parts = ArrayDeque<String>()
        for (segment in replaced.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return if (parts.isEmpty()) "/" else "/" + parts.joinToString("/")
    }

    fun joinPath(parent: String, childName: String): String {
        val cleanParent = normalizePath(parent)
        val cleanChild = childName.trim().trim('/')
        if (cleanChild.isEmpty()) return cleanParent
        return normalizePath(if (cleanParent == "/") "/$cleanChild" else "$cleanParent/$cleanChild")
    }

    fun child(parentUri: String, childName: String): String {
        val parsed = parse(parentUri)
        val nextPath = joinPath(parsed.path, childName)
        return when (parsed.scheme) {
            FileScheme.LOCAL -> local(nextPath)
            FileScheme.ROOT -> root(nextPath)
            FileScheme.ARCHIVE -> archive(parsed.archiveContainerUri ?: "", nextPath)
            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP ->
                remote(parsed.scheme, parsed.connectionId ?: "", nextPath)
        }
    }

    fun parent(uri: String): String? {
        val parsed = parse(uri)
        if (parsed.path == "/") {
            return if (parsed.scheme == FileScheme.ARCHIVE && parsed.archiveContainerUri != null) {
                parent(parsed.archiveContainerUri)
            } else {
                null
            }
        }
        val lastSlash = parsed.path.lastIndexOf('/')
        val parentPath = if (lastSlash <= 0) "/" else parsed.path.substring(0, lastSlash)
        return when (parsed.scheme) {
            FileScheme.LOCAL -> local(parentPath)
            FileScheme.ROOT -> root(parentPath)
            FileScheme.ARCHIVE -> archive(parsed.archiveContainerUri ?: "", parentPath)
            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP ->
                remote(parsed.scheme, parsed.connectionId ?: "", parentPath)
        }
    }

    fun name(uri: String): String {
        val parsed = parse(uri)
        if (parsed.path == "/") {
            return when (parsed.scheme) {
                FileScheme.ARCHIVE -> parsed.archiveContainerUri?.let { name(it) } ?: "archive"
                else -> "/"
            }
        }
        return parsed.path.substringAfterLast('/')
    }

    fun replaceName(uri: String, newName: String): String {
        val parsed = parse(uri)
        val parentPath = if (parsed.path.lastIndexOf('/') <= 0) "/" else parsed.path.substringBeforeLast('/')
        val nextPath = joinPath(parentPath, newName)
        return when (parsed.scheme) {
            FileScheme.LOCAL -> local(nextPath)
            FileScheme.ROOT -> root(nextPath)
            FileScheme.ARCHIVE -> archive(parsed.archiveContainerUri ?: "", nextPath)
            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP ->
                remote(parsed.scheme, parsed.connectionId ?: "", nextPath)
        }
    }
}
