package dev.arcpane.files.editor.text

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class EditorSession(
    val originalNode: FileNode,
    val stagedFile: File,
    val isReadOnly: Boolean
)

/**
 * Stages any VFS file (Local, Root, Archive, FTP, SMB, SFTP) into private temp storage
 * for safe Text/Hex editing and transparently writes back while preserving Root permissions/owner.
 */
class VfsEditorBridge(
    private val vfsRegistry: VfsRegistry,
    private val stagingRootDir: File
) {
    suspend fun openSession(uri: String, forceReadOnly: Boolean = false): EditorSession =
        withContext(Dispatchers.IO) {
            val provider = vfsRegistry.providerForUri(uri)
            val node = provider.stat(uri)
            val dir = File(stagingRootDir, "sessions").apply { mkdirs() }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(uri.toByteArray())
                .take(8)
                .joinToString("") { "%02x".format(it) }
            val safeName = node.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val staged = File(dir, "${hash}_$safeName")

            provider.openInputStream(uri).use { input ->
                staged.outputStream().use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }

            val readOnly = forceReadOnly || !provider.capabilities.canWrite
            EditorSession(
                originalNode = node,
                stagedFile = staged,
                isReadOnly = readOnly
            )
        }

    suspend fun saveSession(session: EditorSession, dataFile: File = session.stagedFile) =
        withContext(Dispatchers.IO) {
            if (session.isReadOnly) {
                throw UnsupportedOperationException("Cannot save a read-only file")
            }
            val node = session.originalNode
            val provider = vfsRegistry.providerForUri(node.uri)
            dataFile.inputStream().use { input ->
                provider.openOutputStream(node.uri, append = false).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            // Restore Unix permissions / ownership on Root files when previously known
            if (node.scheme == FileScheme.ROOT) {
                node.unixMode?.let { mode ->
                    runCatching { provider.chmod(node.uri, mode) }
                }
                if (node.uid != null && node.gid != null) {
                    runCatching { provider.chown(node.uri, node.uid, node.gid) }
                }
            }
        }

    fun cleanupSession(session: EditorSession) {
        runCatching { session.stagedFile.delete() }
    }
}
