package dev.arcpane.files.vfs.remote

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ImpersonationLevel
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.PipeShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * Discovers published SMB shares on Windows/Samba/NAS servers using MS-SRVS NetrShareEnum over IPC$\srvsvc.
 */
object SmbShareEnumerator {
    suspend fun discoverShares(
        connection: RemoteConnection,
        includeSpecial: Boolean = false
    ): List<SmbShareInfo> = withContext(Dispatchers.IO) {
        val config = SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withTimeout(12, TimeUnit.SECONDS)
            .withSoTimeout(20, TimeUnit.SECONDS)
            .build()
        val auth = if (connection.anonymous || connection.username.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(
                connection.username,
                connection.password.toCharArray(),
                connection.domain.ifBlank { null }
            )
        }
        val client = SMBClient(config)
        try {
            val conn = client.connect(connection.host, connection.port)
            try {
                val session = conn.authenticate(auth)
                try {
                    val ipc = session.connectShare("IPC$") as? PipeShare
                        ?: throw IOException("Could not connect to IPC$ share")
                    ipc.use { pipeShare ->
                        val pipe = pipeShare.open(
                            "srvsvc",
                            SMB2ImpersonationLevel.Impersonation,
                            EnumSet.of(
                                AccessMask.GENERIC_READ,
                                AccessMask.GENERIC_WRITE
                            ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        )
                        pipe.use { namedPipe ->
                            val bindAck = namedPipe.transact(SrvSvcNdrCodec.buildBindPdu(1))
                            if (!SrvSvcNdrCodec.isValidBindAck(bindAck)) {
                                throw IOException("SMB srvsvc DCE/RPC bind rejected")
                            }
                            val req = SrvSvcNdrCodec.buildNetShareEnumRequestPdu(2, connection.host)
                            val stubOut = ByteArrayOutputStream()
                            var pdu = namedPipe.transact(req)
                            stubOut.write(SrvSvcNdrCodec.extractResponseStub(pdu))
                            val readBuf = ByteArray(4096)
                            var guard = 0
                            while (!SrvSvcNdrCodec.isLastFragment(pdu) && guard < 32) {
                                val read = namedPipe.read(readBuf)
                                if (read <= 0) break
                                pdu = readBuf.copyOf(read)
                                stubOut.write(SrvSvcNdrCodec.extractResponseStub(pdu))
                                guard++
                            }
                            val shares = SrvSvcNdrCodec.parseNetShareEnumLevel1Stub(stubOut.toByteArray())
                            shares.filter { share ->
                                share.isDiskShare && (includeSpecial || !share.isHiddenOrSpecial)
                            }.sortedBy { it.name.lowercase() }
                        }
                    }
                } finally {
                    runCatching { session.close() }
                }
            } finally {
                runCatching { conn.close() }
            }
        } finally {
            runCatching { client.close() }
        }
    }
}
