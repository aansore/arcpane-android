package dev.arcpane.files.vfs.remote

import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64

@Serializable
data class SshHostKey(
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val fingerprintMd5: String,
    val publicKeyBase64: String,
    val firstSeenAt: Long,
    val lastVerifiedAt: Long
) {
    val hostId: String
        get() = canonicalHostId(host, port)

    companion object {
        fun canonicalHostId(host: String, port: Int): String {
            val cleanHost = host.trim().lowercase()
            return if (port == 22) cleanHost else "[$cleanHost]:$port"
        }

        /**
         * Parses the SSH wire-format algorithm prefix from a raw public key blob.
         * Format: uint32 len + ASCII bytes (e.g. "ssh-ed25519", "ssh-rsa", "ecdsa-sha2-nistp256").
         */
        fun parseSshKeyType(keyBytes: ByteArray): String {
            if (keyBytes.size < 4) return "unknown"
            val len = ByteBuffer.wrap(keyBytes, 0, 4).int
            if (len <= 0 || len > 128 || 4 + len > keyBytes.size) return "unknown"
            return String(keyBytes, 4, len, Charsets.US_ASCII)
        }

        fun computeSha256Fingerprint(keyBytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
            val b64 = Base64.getEncoder().withoutPadding().encodeToString(digest)
            return "SHA256:$b64"
        }

        fun computeMd5Fingerprint(keyBytes: ByteArray): String {
            val digest = MessageDigest.getInstance("MD5").digest(keyBytes)
            return digest.joinToString(":") { "%02x".format(it) }
        }

        fun fromRawKey(
            host: String,
            port: Int,
            keyBytes: ByteArray,
            nowMillis: Long = System.currentTimeMillis()
        ): SshHostKey {
            return SshHostKey(
                host = host.trim().lowercase(),
                port = port,
                keyType = parseSshKeyType(keyBytes),
                fingerprintSha256 = computeSha256Fingerprint(keyBytes),
                fingerprintMd5 = computeMd5Fingerprint(keyBytes),
                publicKeyBase64 = Base64.getEncoder().encodeToString(keyBytes),
                firstSeenAt = nowMillis,
                lastVerifiedAt = nowMillis
            )
        }
    }
}

sealed interface HostKeyCheckResult {
    data class Match(val existing: SshHostKey) : HostKeyCheckResult
    data object Unknown : HostKeyCheckResult
    data class Mismatch(val existing: SshHostKey) : HostKeyCheckResult
}
