package dev.arcpane.files.transfer

import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransferEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createEngine(): Pair<LocalFileSystemProvider, TransferEngine> {
        val local = LocalFileSystemProvider()
        val registry = VfsRegistry().apply { register(local) }
        val engine = TransferEngine(registry, Dispatchers.IO)
        return local to engine
    }

    @Test
    fun copyMoveAndConflictPolicies() = runTest {
        val (local, engine) = createEngine()
        val srcDir = VfsUri.local(tempFolder.newFolder("src").absolutePath)
        val dstDir = VfsUri.local(tempFolder.newFolder("dst").absolutePath)

        val nestedDir = VfsUri.child(srcDir, "nested")
        local.createDirectory(nestedDir)
        val fileA = VfsUri.child(nestedDir, "a.txt")
        local.openOutputStream(fileA).use { it.write("original".toByteArray()) }

        // Copy recursive directory
        val nestedNode = local.stat(nestedDir)
        val copyJobId = engine.enqueueCopy(listOf(nestedNode), dstDir)
        engine.activeJob(copyJobId)?.join()

        val dstNested = VfsUri.child(dstDir, "nested")
        val dstFileA = VfsUri.child(dstNested, "a.txt")
        assertTrue(local.exists(dstFileA))
        assertEquals("original", local.openInputStream(dstFileA).use { it.readBytes().decodeToString() })

        // Update source and copy with AUTO_RENAME conflict policy
        val rootFile = VfsUri.child(srcDir, "a.txt")
        local.openOutputStream(rootFile).use { it.write("updated".toByteArray()) }
        val preExisting = VfsUri.child(dstDir, "a.txt")
        local.openOutputStream(preExisting).use { it.write("keepme".toByteArray()) }

        val renameCopyId = engine.enqueueCopy(
            sources = listOf(local.stat(rootFile)),
            destinationDirUri = dstDir,
            conflictResolver = { ConflictDecision(ConflictAction.AUTO_RENAME) }
        )
        engine.activeJob(renameCopyId)?.join()

        val autoRenamed = VfsUri.child(dstDir, "a (1).txt")
        assertTrue(local.exists(autoRenamed))
        assertEquals("keepme", local.openInputStream(preExisting).use { it.readBytes().decodeToString() })
        assertEquals("updated", local.openInputStream(autoRenamed).use { it.readBytes().decodeToString() })

        // Copy with SKIP preserves existing file
        local.openOutputStream(rootFile).use { it.write("skipme".toByteArray()) }
        val skipCopyId = engine.enqueueCopy(
            sources = listOf(local.stat(rootFile)),
            destinationDirUri = dstDir,
            conflictResolver = { ConflictDecision(ConflictAction.SKIP) }
        )
        engine.activeJob(skipCopyId)?.join()
        assertEquals("keepme", local.openInputStream(preExisting).use { it.readBytes().decodeToString() })

        // Move removes source
        val moveSrc = VfsUri.child(srcDir, "move.bin")
        local.openOutputStream(moveSrc).use { it.write("moving".toByteArray()) }
        val moveId = engine.enqueueMove(listOf(local.stat(moveSrc)), dstDir)
        engine.activeJob(moveId)?.join()
        assertFalse(local.exists(moveSrc))
        assertTrue(local.exists(VfsUri.child(dstDir, "move.bin")))

        val completed = engine.tasks.value.first { it.id == moveId }
        assertEquals(TransferStatus.COMPLETED, completed.status)
    }
}
