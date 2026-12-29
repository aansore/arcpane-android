package dev.arcpane.files.ui.explorer

import dev.arcpane.files.data.SortField
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsUri
import org.junit.Assert.assertEquals
import org.junit.Test

class ExplorerLogicTest {
    private fun node(name: String, isDir: Boolean, size: Long = 0L, mtime: Long = 0L): FileNode {
        return FileNode(
            uri = VfsUri.local("/root/$name"),
            path = "/root/$name",
            name = name,
            isDirectory = isDir,
            size = size,
            lastModified = mtime,
            mimeType = if (isDir) "inode/directory" else "application/octet-stream",
            scheme = FileScheme.LOCAL
        )
    }

    @Test
    fun sortsDirectoriesFirstAcrossFieldsAndFiltersHidden() {
        val entries = listOf(
            node(".hidden", false, 5L, 10L),
            node("zeta.txt", false, 100L, 200L),
            node("alpha.kt", false, 50L, 300L),
            node("Docs", true, 0L, 100L),
            node("Apps", true, 0L, 500L)
        )

        val byName = ExplorerLogic.filterAndSort(entries, showHidden = false, query = "", sortField = SortField.NAME, ascending = true)
        assertEquals(listOf("Apps", "Docs", "alpha.kt", "zeta.txt"), byName.map { it.name })

        val bySizeDesc = ExplorerLogic.filterAndSort(entries, showHidden = false, query = "", sortField = SortField.SIZE, ascending = false)
        assertEquals(listOf("Apps", "Docs", "zeta.txt", "alpha.kt"), bySizeDesc.map { it.name })

        val byDateDesc = ExplorerLogic.filterAndSort(entries, showHidden = false, query = "", sortField = SortField.DATE, ascending = false)
        assertEquals(listOf("Apps", "Docs", "alpha.kt", "zeta.txt"), byDateDesc.map { it.name })

        val byExtAsc = ExplorerLogic.filterAndSort(entries, showHidden = false, query = "", sortField = SortField.EXTENSION, ascending = true)
        assertEquals(listOf("Apps", "Docs", "alpha.kt", "zeta.txt"), byExtAsc.map { it.name })

        val filtered = ExplorerLogic.filterAndSort(entries, showHidden = true, query = "hid", sortField = SortField.NAME, ascending = true)
        assertEquals(listOf(".hidden"), filtered.map { it.name })
    }

    @Test
    fun selectionInvertRangeAndBreadcrumbs() {
        val list = listOf(node("a", false), node("b", false), node("c", false), node("d", false))
        val all = ExplorerLogic.selectAll(list)
        assertEquals(4, all.size)

        val partial = setOf(list[0].uri, list[2].uri)
        val inverted = ExplorerLogic.invertSelection(list, partial)
        assertEquals(setOf(list[1].uri, list[3].uri), inverted)

        val ranged = ExplorerLogic.rangeSelect(list, list[1].uri, list[3].uri, emptySet())
        assertEquals(setOf(list[1].uri, list[2].uri, list[3].uri), ranged)

        val archiveUri = VfsUri.archive(VfsUri.local("/sdcard/mod.zip"), "/res/drawable")
        val crumbs = ExplorerLogic.buildBreadcrumbs(archiveUri)
        assertEquals(listOf("mod.zip", "res", "drawable"), crumbs.map { it.label })

        val rootCrumbs = ExplorerLogic.buildBreadcrumbs(VfsUri.root("/system/etc"))
        assertEquals(listOf("/", "system", "etc"), rootCrumbs.map { it.label })

        val defaultScroll = ScrollPosition()
        assertEquals(0, defaultScroll.index)
        assertEquals(0, defaultScroll.offset)
    }
}
