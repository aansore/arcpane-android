package dev.arcpane.files.vfs

import java.io.InputStream
import java.io.OutputStream

/**
 * Capability flags describing what mutations a VFS provider supports.
 */
data class ProviderCapabilities(
    val canWrite: Boolean = true,
    val canDelete: Boolean = true,
    val canRename: Boolean = true,
    val canChmod: Boolean = false,
    val canChown: Boolean = false,
    val requiresStagingForEditor: Boolean = false
)

/**
 * Unified virtual filesystem contract implemented by Local, Root, Archive, FTP, SMB, and SFTP.
 */
interface FileSystemProvider {
    val scheme: FileScheme
    val capabilities: ProviderCapabilities

    suspend fun list(uri: String): List<FileNode>
    suspend fun stat(uri: String): FileNode
    suspend fun exists(uri: String): Boolean
    suspend fun openInputStream(uri: String): InputStream
    suspend fun openOutputStream(uri: String, append: Boolean = false): OutputStream
    suspend fun createDirectory(uri: String): FileNode
    suspend fun createFile(uri: String): FileNode
    suspend fun delete(uri: String, recursive: Boolean = true)
    suspend fun rename(uri: String, newName: String): FileNode
    suspend fun chmod(uri: String, octalMode: Int): Boolean = false
    suspend fun chown(uri: String, uid: Int, gid: Int): Boolean = false
    suspend fun calculateDirectorySize(uri: String): Long
}
