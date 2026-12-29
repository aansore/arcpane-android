package dev.arcpane.files.vfs

import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VfsRecursiveSearchTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun searchesRecursivelyRespectsHiddenAndComputesRelativePaths() = runTest {
        val root = tempFolder.newFolder("search_root")
        File(root, "top_note.txt").writeText("hello")
        val sub = File(root, "docs/nested").apply { mkdirs() }
        File(sub, "DeepNote.MD").writeText("world")
        val hiddenDir = File(root, ".secret").apply { mkdirs() }
        File(hiddenDir, "hidden_note.txt").writeText("shh")

        val registry = VfsRegistry().apply { register(LocalFileSystemProvider()) }
        val rootUri = VfsUri.local(root.absolutePath)

        val visibleProgress = VfsRecursiveSearch.search(
            rootUri = rootUri,
            query = "note",
            showHidden = false,
            vfsRegistry = registry
        ).last()
        assertTrue(visibleProgress.isComplete)
        assertFalse(visibleProgress.truncated)
        assertEquals(
            setOf("top_note.txt", "DeepNote.MD"),
            visibleProgress.matches.map { it.name }.toSet()
        )

        val deepMatch = visibleProgress.matches.first { it.name == "DeepNote.MD" }
        val topMatch = visibleProgress.matches.first { it.name == "top_note.txt" }
        assertEquals("docs/nested", VfsRecursiveSearch.relativeParentPath(rootUri, deepMatch.uri))
        assertNull(VfsRecursiveSearch.relativeParentPath(rootUri, topMatch.uri))

        val withHidden = VfsRecursiveSearch.search(
            rootUri = rootUri,
            query = "note",
            showHidden = true,
            vfsRegistry = registry
        ).last()
        assertEquals(
            setOf("top_note.txt", "DeepNote.MD", "hidden_note.txt"),
            withHidden.matches.map { it.name }.toSet()
        )

        // Truncation cap test
        val truncated = VfsRecursiveSearch.search(
            rootUri = rootUri,
            query = "note",
            showHidden = true,
            vfsRegistry = registry,
            maxResults = 1
        ).last()
        assertTrue(truncated.isComplete)
        assertTrue(truncated.truncated)
        assertEquals(1, truncated.matches.size)
    }

    @Test
    fun blankQueryReturnsEmptyCompleteProgress() = runTest {
        val registry = VfsRegistry().apply { register(LocalFileSystemProvider()) }
        val res = VfsRecursiveSearch.search(
            rootUri = VfsUri.local(tempFolder.root.absolutePath),
            query = "   ",
            showHidden = false,
            vfsRegistry = registry
        ).last()
        assertTrue(res.isComplete)
        assertFalse(res.truncated)
        assertEquals(0, res.scannedDirs)
        assertTrue(res.matches.isEmpty())
    }
}
