package dev.arcpane.files.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.root.RootPathResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

enum class ExternalMimeCategory(val label: String, val overrideMime: String?) {
    AUTO("Auto Detect", null),
    TEXT("Text", "text/plain"),
    IMAGE("Image", "image/*"),
    AUDIO("Audio", "audio/*"),
    VIDEO("Video", "video/*"),
    OTHER("Other (*/*)", "*/*")
}

data class ResolvedExternalApp(
    val packageName: String,
    val activityName: String,
    val label: String
)

/**
 * Bridges local, Root, Archive, and Remote files to external apps through FileProvider
 * with automatic streaming cache, cleanup, and installed app discovery.
 */
class ExternalOpenBridge(
    private val context: Context,
    private val vfsRegistry: VfsRegistry
) {
    private val cacheDir: File
        get() = File(context.cacheDir, "external_open").apply { mkdirs() }

    private fun directReadableLocalFile(node: FileNode): File? {
        if (node.scheme == FileScheme.LOCAL) {
            return File(node.path)
        }
        if (node.scheme == FileScheme.ROOT && !RootPathResolver.isAndroidRestrictedPath(node.path)) {
            val f = File(node.path)
            if (runCatching { f.exists() && f.canRead() }.getOrDefault(false)) {
                return f
            }
        }
        return null
    }

    fun queryExternalApps(
        node: FileNode,
        category: ExternalMimeCategory = ExternalMimeCategory.AUTO
    ): List<ResolvedExternalApp> {
        val pm = context.packageManager
        val ext = node.extension.ifBlank { "bin" }
        val mime = category.overrideMime ?: MimeTypeResolver.resolve(node.name, false)
        val probeUri = Uri.parse("content://${context.packageName}.fileprovider/cache/probe.$ext")

        fun resolveWith(targetMime: String, flags: Int) = runCatching {
            val probeIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(probeUri, targetMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pm.queryIntentActivities(probeIntent, flags)
        }.getOrDefault(emptyList())

        var infos = resolveWith(mime, PackageManager.MATCH_DEFAULT_ONLY)
        if (infos.isEmpty()) {
            infos = resolveWith(mime, 0)
        }
        if (infos.isEmpty() && mime != "*/*") {
            infos = resolveWith("*/*", PackageManager.MATCH_DEFAULT_ONLY)
        }

        val seen = HashSet<Pair<String, String>>()
        return infos.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            if (act.packageName == context.packageName) return@mapNotNull null
            val key = act.packageName to act.name
            if (!seen.add(key)) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: act.packageName
            ResolvedExternalApp(
                packageName = act.packageName,
                activityName = act.name,
                label = label
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    suspend fun buildViewIntent(
        node: FileNode,
        category: ExternalMimeCategory = ExternalMimeCategory.AUTO,
        targetPackage: String? = null,
        targetActivity: String? = null
    ): Intent = withContext(Dispatchers.IO) {
        cleanupCache()
        val targetFile = directReadableLocalFile(node) ?: stageToCache(node)
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, targetFile)
        val mime = category.overrideMime ?: MimeTypeResolver.resolve(node.name, false)

        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!targetPackage.isNullOrBlank() && !targetActivity.isNullOrBlank()) {
                component = ComponentName(targetPackage, targetActivity)
            } else if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
    }

    /**
     * Resolves a VFS media node to a readable local file, returning zero-copy File for LOCAL
     * (and directly readable ROOT) nodes and reusing the staged cache entry when its byte size matches.
     */
    suspend fun resolveLocalMediaFile(node: FileNode): File = withContext(Dispatchers.IO) {
        directReadableLocalFile(node)?.let { return@withContext it }
        cleanupCache()
        val dest = cacheFileFor(node)
        if (node.size > 0L && dest.exists() && dest.length() == node.size) {
            dest.setLastModified(System.currentTimeMillis())
            return@withContext dest
        }
        stageToCache(node)
    }

    private fun cacheFileFor(node: FileNode): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(node.uri.toByteArray())
            .take(6)
            .joinToString("") { "%02x".format(it) }
        val safeName = node.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(cacheDir, "${hash}_$safeName")
    }

    private suspend fun stageToCache(node: FileNode): File {
        val dest = cacheFileFor(node)
        val tmp = File(cacheDir, "${dest.name}.tmp")
        val provider = vfsRegistry.providerForUri(node.uri)
        provider.openInputStream(node.uri).use { input ->
            tmp.outputStream().use { output ->
                input.copyTo(output)
                output.flush()
            }
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        return dest
    }

    fun cleanupCache(
        maxAgeMillis: Long = 24L * 60L * 60L * 1000L,
        maxTotalBytes: Long = 150L * 1024L * 1024L
    ) {
        val dir = cacheDir
        val now = System.currentTimeMillis()
        val files = dir.listFiles()?.toMutableList() ?: return

        files.removeAll { file ->
            val expired = now - file.lastModified() > maxAgeMillis
            if (expired) file.delete() else false
        }

        var totalBytes = files.sumOf { it.length() }
        if (totalBytes > maxTotalBytes) {
            for (file in files.sortedBy { it.lastModified() }) {
                if (totalBytes <= maxTotalBytes) break
                totalBytes -= file.length()
                file.delete()
            }
        }
    }

    fun clearAllCache(): Long {
        val files = cacheDir.listFiles() ?: return 0L
        var freed = 0L
        for (file in files) {
            freed += file.length()
            file.delete()
        }
        return freed
    }
}
