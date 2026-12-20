package dev.arcpane.files.vfs.remote

import dev.arcpane.files.data.KnownHostsRepository
import dev.arcpane.files.vfs.FileSystemProvider
import kotlinx.coroutines.withTimeout

object RemoteConnectionTester {
    fun buildProvider(
        connection: RemoteConnection,
        pool: RemoteConnectionPool = RemoteConnectionPool(),
        knownHostsRepo: KnownHostsRepository? = null,
        hostKeyPromptHandler: HostKeyPromptHandler? = null
    ): FileSystemProvider {
        return when (connection.protocol) {
            RemoteProtocol.FTP, RemoteProtocol.FTPS -> FtpFileSystemProvider(connection, pool)
            RemoteProtocol.SMB -> SmbFileSystemProvider(connection, pool)
            RemoteProtocol.SFTP -> SftpFileSystemProvider(
                connection = connection,
                pool = pool,
                knownHostsRepo = knownHostsRepo,
                hostKeyPromptHandler = hostKeyPromptHandler
            )
        }
    }

    suspend fun test(
        connection: RemoteConnection,
        knownHostsRepo: KnownHostsRepository? = null,
        hostKeyPromptHandler: HostKeyPromptHandler? = null,
        timeoutMs: Long = 30_000L
    ): ConnectionTestResult {
        val tempPool = RemoteConnectionPool(idleTtlMillis = 10_000L)
        val start = System.currentTimeMillis()
        return try {
            val provider = buildProvider(connection, tempPool, knownHostsRepo, hostKeyPromptHandler)
            val entries = withTimeout(timeoutMs) {
                provider.list(connection.rootUri())
            }
            val elapsed = System.currentTimeMillis() - start
            val label = if (connection.protocol == RemoteProtocol.SMB && connection.share.isBlank()) {
                "shares"
            } else {
                "entries"
            }
            ConnectionTestResult(
                success = true,
                latencyMs = elapsed,
                message = "Connected (${entries.size} $label, ${elapsed} ms)"
            )
        } catch (e: Throwable) {
            val elapsed = System.currentTimeMillis() - start
            ConnectionTestResult(
                success = false,
                latencyMs = elapsed,
                message = e.message ?: e.javaClass.simpleName
            )
        } finally {
            tempPool.closeAll()
        }
    }
}
