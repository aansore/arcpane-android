package dev.arcpane.files.vfs.remote

import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsUri
import kotlinx.serialization.Serializable

@Serializable
enum class RemoteProtocol(val defaultPort: Int, val label: String) {
    FTP(21, "FTP"),
    FTPS(21, "FTPS"),
    SMB(445, "SMB"),
    SFTP(22, "SFTP");

    val fileScheme: FileScheme
        get() = when (this) {
            FTP, FTPS -> FileScheme.FTP
            SMB -> FileScheme.SMB
            SFTP -> FileScheme.SFTP
        }
}

@Serializable
data class RemoteConnection(
    val id: String,
    val name: String,
    val protocol: RemoteProtocol,
    val host: String,
    val port: Int = protocol.defaultPort,
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val share: String = "",
    val passiveMode: Boolean = true,
    val charset: String = "UTF-8",
    val anonymous: Boolean = false,
    val privateKeyPem: String = "",
    val passphrase: String = "",
    val initialPath: String = "/"
) {
    fun rootUri(): String = VfsUri.remote(protocol.fileScheme, id, initialPath.ifBlank { "/" })

    fun displayAddress(): String {
        val base = "$host:$port"
        return when (protocol) {
            RemoteProtocol.SMB -> if (share.isNotBlank()) "smb://$base/$share" else "smb://$base"
            RemoteProtocol.FTP -> "ftp://$base"
            RemoteProtocol.FTPS -> "ftps://$base"
            RemoteProtocol.SFTP -> "sftp://$base"
        }
    }
}

data class ConnectionTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val message: String
)
