package dev.arcpane.files.vfs.remote

import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session as SmbSession
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.Session as SshSession
import org.apache.commons.net.ftp.FTPClient
import java.util.concurrent.ConcurrentHashMap

data class PooledSmbBundle(
    val client: SMBClient,
    val connection: Connection,
    val session: SmbSession,
    val shares: ConcurrentHashMap<String, DiskShare> = ConcurrentHashMap()
) {
    fun isAlive(): Boolean = connection.isConnected

    fun getOrConnectShare(shareName: String): DiskShare {
        val clean = shareName.trim().trim('/', '\\')
        val existing = shares[clean]
        if (existing != null && existing.isConnected) {
            return existing
        }
        val opened = session.connectShare(clean) as? DiskShare
            ?: throw IllegalStateException("Share '$clean' is not a disk share")
        shares[clean] = opened
        return opened
    }

    fun close() {
        shares.values.forEach { runCatching { it.close() } }
        shares.clear()
        runCatching { session.close() }
        runCatching { connection.close() }
        runCatching { client.close() }
    }
}

/**
 * Shared connection pool across FTP, SMB, and SFTP with idle TTL eviction and keep-alive health checks.
 */
class RemoteConnectionPool(idleTtlMillis: Long = 90_000L) {
    val ftpPool = ExpiringResourcePool<String, FTPClient>(
        idleTtlMillis = idleTtlMillis,
        isAlive = { client ->
            client.isConnected && runCatching { client.sendNoOp() }.getOrDefault(false)
        },
        onClose = { client ->
            runCatching {
                if (client.isConnected) {
                    client.logout()
                    client.disconnect()
                }
            }
        }
    )

    val smbPool = ExpiringResourcePool<String, PooledSmbBundle>(
        idleTtlMillis = idleTtlMillis,
        isAlive = { it.isAlive() },
        onClose = { it.close() }
    )

    val sftpPool = ExpiringResourcePool<String, SshSession>(
        idleTtlMillis = idleTtlMillis,
        isAlive = { it.isConnected },
        onClose = { session -> runCatching { session.disconnect() } }
    )

    fun invalidate(connectionId: String) {
        ftpPool.invalidate(connectionId)
        smbPool.invalidate(connectionId)
        sftpPool.invalidate(connectionId)
    }

    fun closeAll() {
        ftpPool.closeAll()
        smbPool.closeAll()
        sftpPool.closeAll()
    }
}
