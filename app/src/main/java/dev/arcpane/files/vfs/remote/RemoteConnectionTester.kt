package dev.arcpane.files.vfs.remote

import dev.arcpane.files.vfs.FileSystemProvider
import kotlinx.coroutines.withTimeout

object RemoteConnectionTester {
    fun buildProvider(connection: RemoteConnection): FileSystemProvider {
        return when (connection.protocol) {
            RemoteProtocol.FTP, RemoteProtocol.FTPS -> FtpFileSystemProvider(connection)
            RemoteProtocol.SMB -> SmbFileSystemProvider(connection)
            RemoteProtocol.SFTP -> SftpFileSystemProvider(connection)
        }
    }

    suspend fun test(connection: RemoteConnection, timeoutMs: Long = 15_000L): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            val provider = buildProvider(connection)
            val entries = withTimeout(timeoutMs) {
                provider.list(connection.rootUri())
            }
            val elapsed = System.currentTimeMillis() - start
            ConnectionTestResult(
                success = true,
                latencyMs = elapsed,
                message = "Connected (${entries.size} entries, ${elapsed} ms)"
            )
        } catch (e: Throwable) {
            val elapsed = System.currentTimeMillis() - start
            ConnectionTestResult(
                success = false,
                latencyMs = elapsed,
                message = e.message ?: e.javaClass.simpleName
            )
        }
    }
}
