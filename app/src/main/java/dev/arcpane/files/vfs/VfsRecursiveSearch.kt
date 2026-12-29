package dev.arcpane.files.vfs

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class SearchProgress(
    val matches: List<FileNode>,
    val scannedDirs: Int,
    val isComplete: Boolean,
    val truncated: Boolean
)

/**
 * Breadth-first recursive VFS file search that skips symlinks and pseudo-filesystems on root "/".
 */
object VfsRecursiveSearch {
    private val rootSkippedDirs = setOf("/proc", "/sys", "/dev")

    fun search(
        rootUri: String,
        query: String,
        showHidden: Boolean,
        vfsRegistry: VfsRegistry,
        maxResults: Int = 1500,
        maxDirs: Int = 4000
    ): Flow<SearchProgress> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emit(SearchProgress(emptyList(), scannedDirs = 0, isComplete = true, truncated = false))
            return@flow
        }
        val qLower = trimmed.lowercase()
        val includeHidden = showHidden || qLower.startsWith(".")
        val parsedRoot = VfsUri.parse(rootUri)
        val isRemote = parsedRoot.scheme == FileScheme.FTP ||
            parsedRoot.scheme == FileScheme.SMB ||
            parsedRoot.scheme == FileScheme.SFTP
        val effectiveMaxDirs = if (isRemote) minOf(maxDirs, 600) else maxDirs
        val isRootFs = parsedRoot.path == "/" &&
            (parsedRoot.scheme == FileScheme.LOCAL || parsedRoot.scheme == FileScheme.ROOT)

        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        val matches = mutableListOf<FileNode>()
        var scannedDirs = 0
        var truncated = false
        var lastEmitMs = System.currentTimeMillis()
        var matchesSinceEmit = 0

        queue.addLast(rootUri)
        visited.add(rootUri)

        while (queue.isNotEmpty()) {
            if (matches.size >= maxResults || scannedDirs >= effectiveMaxDirs) {
                truncated = true
                break
            }
            val currentDirUri = queue.removeFirst()
            scannedDirs += 1

            val children = try {
                vfsRegistry.providerForUri(currentDirUri).list(currentDirUri)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                continue
            }

            for (node in children) {
                if (!includeHidden && node.isHidden) continue

                if (node.name.lowercase().contains(qLower)) {
                    matches.add(node)
                    matchesSinceEmit += 1
                    if (matches.size >= maxResults) {
                        truncated = true
                        break
                    }
                }

                if (node.isDirectory && !node.isSymlink) {
                    val childParsed = VfsUri.parse(node.uri)
                    val skipVirtual = isRootFs && childParsed.path in rootSkippedDirs
                    if (!skipVirtual && visited.add(node.uri)) {
                        queue.addLast(node.uri)
                    }
                }
            }

            val now = System.currentTimeMillis()
            if (matchesSinceEmit >= 25 || (matchesSinceEmit > 0 && now - lastEmitMs >= 180L) || (now - lastEmitMs >= 300L)) {
                emit(
                    SearchProgress(
                        matches = matches.toList(),
                        scannedDirs = scannedDirs,
                        isComplete = false,
                        truncated = truncated
                    )
                )
                matchesSinceEmit = 0
                lastEmitMs = now
            }
        }

        emit(
            SearchProgress(
                matches = matches.toList(),
                scannedDirs = scannedDirs,
                isComplete = true,
                truncated = truncated
            )
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Returns the parent directory path relative to [rootUri] (e.g. "DCIM/Camera"),
     * or null when [nodeUri] is a direct child of [rootUri].
     */
    fun relativeParentPath(rootUri: String, nodeUri: String): String? {
        val rootPath = VfsUri.normalizePath(VfsUri.parse(rootUri).path).trimEnd('/')
        val nodePath = VfsUri.normalizePath(VfsUri.parse(nodeUri).path)
        val prefix = if (rootPath.isEmpty()) "/" else "$rootPath/"
        if (!nodePath.startsWith(prefix)) return null
        val rel = nodePath.removePrefix(prefix)
        val lastSlash = rel.lastIndexOf('/')
        return if (lastSlash <= 0) null else rel.substring(0, lastSlash)
    }
}
