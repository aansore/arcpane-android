package dev.arcpane.files.ui.explorer

import dev.arcpane.files.data.SortField
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsUri

enum class PaneId { LEFT, RIGHT }

data class BreadcrumbSegment(
    val label: String,
    val uri: String
)

data class ScrollPosition(
    val index: Int = 0,
    val offset: Int = 0
)

data class PaneState(
    val id: PaneId,
    val currentUri: String,
    val entries: List<FileNode> = emptyList(),
    val entriesLoadedForUri: String = "",
    val scrollPositions: Map<String, ScrollPosition> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val searchQuery: String = "",
    val searchResults: List<FileNode> = emptyList(),
    val isSearching: Boolean = false,
    val searchScannedDirs: Int = 0,
    val searchTruncated: Boolean = false,
    val selectedUris: Set<String> = emptySet(),
    val lastSelectedUri: String? = null,
    val backStack: List<String> = emptyList()
) {
    val isSelectionMode: Boolean
        get() = selectedUris.isNotEmpty()
}

/**
 * Pure Kotlin explorer sorting, filtering, selection, and breadcrumb helpers (unit-tested on JVM).
 */
object ExplorerLogic {

    fun filterAndSort(
        entries: List<FileNode>,
        showHidden: Boolean,
        query: String,
        sortField: SortField,
        ascending: Boolean
    ): List<FileNode> {
        val q = query.trim().lowercase()
        val filtered = entries.filter { node ->
            (showHidden || !node.isHidden) &&
                (q.isEmpty() || node.name.lowercase().contains(q))
        }
        val comparator = Comparator<FileNode> { a, b ->
            // Folders always stay on top
            if (a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val base = when (sortField) {
                SortField.NAME -> a.name.compareTo(b.name, ignoreCase = true)
                SortField.SIZE -> a.size.compareTo(b.size)
                SortField.DATE -> a.lastModified.compareTo(b.lastModified)
                SortField.EXTENSION -> {
                    val extCmp = a.extension.compareTo(b.extension, ignoreCase = true)
                    if (extCmp != 0) extCmp else a.name.compareTo(b.name, ignoreCase = true)
                }
            }
            val ordered = if (ascending) base else -base
            if (ordered != 0) ordered else a.name.compareTo(b.name, ignoreCase = true)
        }
        return filtered.sortedWith(comparator)
    }

    fun selectAll(visible: List<FileNode>): Set<String> = visible.map { it.uri }.toSet()

    fun invertSelection(visible: List<FileNode>, current: Set<String>): Set<String> {
        val visibleUris = visible.map { it.uri }.toSet()
        return visibleUris - current
    }

    fun rangeSelect(
        visible: List<FileNode>,
        anchorUri: String?,
        targetUri: String,
        current: Set<String>
    ): Set<String> {
        if (anchorUri == null) return current + targetUri
        val start = visible.indexOfFirst { it.uri == anchorUri }
        val end = visible.indexOfFirst { it.uri == targetUri }
        if (start < 0 || end < 0) return current + targetUri
        val lo = minOf(start, end)
        val hi = maxOf(start, end)
        val range = visible.subList(lo, hi + 1).map { it.uri }
        return current + range
    }

    fun buildBreadcrumbs(uri: String): List<BreadcrumbSegment> {
        val parsed = VfsUri.parse(uri)
        val segments = mutableListOf<BreadcrumbSegment>()
        when (parsed.scheme) {
            FileScheme.LOCAL -> {
                segments += BreadcrumbSegment("/", VfsUri.local("/"))
                var running = ""
                for (part in parsed.path.split('/').filter { it.isNotEmpty() }) {
                    running += "/$part"
                    segments += BreadcrumbSegment(part, VfsUri.local(running))
                }
            }
            FileScheme.ROOT -> {
                segments += BreadcrumbSegment("/", VfsUri.root("/"))
                var running = ""
                for (part in parsed.path.split('/').filter { it.isNotEmpty() }) {
                    running += "/$part"
                    segments += BreadcrumbSegment(part, VfsUri.root(running))
                }
            }
            FileScheme.ARCHIVE -> {
                val container = parsed.archiveContainerUri.orEmpty()
                val archiveName = VfsUri.name(container)
                segments += BreadcrumbSegment(archiveName, VfsUri.archive(container, "/"))
                var running = ""
                for (part in parsed.path.split('/').filter { it.isNotEmpty() }) {
                    running += "/$part"
                    segments += BreadcrumbSegment(part, VfsUri.archive(container, running))
                }
            }
            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP -> {
                val connId = parsed.connectionId.orEmpty()
                segments += BreadcrumbSegment(
                    "${parsed.scheme.displayLabel}:/",
                    VfsUri.remote(parsed.scheme, connId, "/")
                )
                var running = ""
                for (part in parsed.path.split('/').filter { it.isNotEmpty() }) {
                    running += "/$part"
                    segments += BreadcrumbSegment(part, VfsUri.remote(parsed.scheme, connId, running))
                }
            }
        }
        return segments
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0L) return "--"
        return when {
            bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
            bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
