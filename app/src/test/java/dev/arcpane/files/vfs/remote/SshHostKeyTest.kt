package dev.arcpane.files.vfs.remote

import com.jcraft.jsch.HostKeyRepository
import dev.arcpane.files.data.KnownHostsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer

class SshHostKeyTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun fakeSshKey(type: String, payloadByte: Byte): ByteArray {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        return ByteBuffer.allocate(4 + typeBytes.size + 32)
            .putInt(typeBytes.size)
            .put(typeBytes)
            .put(ByteArray(32) { payloadByte })
            .array()
    }

    @Test
    fun parsesKeyTypeAndComputesFingerprints() {
        val key = fakeSshKey("ssh-ed25519", 0x42)
        assertEquals("ssh-ed25519", SshHostKey.parseSshKeyType(key))
        val sha = SshHostKey.computeSha256Fingerprint(key)
        val md5 = SshHostKey.computeMd5Fingerprint(key)
        assertTrue(sha.startsWith("SHA256:"))
        assertEquals(16, md5.split(':').size)
        assertEquals("example.com", SshHostKey.canonicalHostId("Example.COM", 22))
        assertEquals("[example.com]:2222", SshHostKey.canonicalHostId("Example.COM", 2222))
    }

    @Test
    fun tofuUnknownMatchMismatchAndPersistence() {
        val file = tempFolder.newFile("known_hosts.json").apply { delete() }
        val repo = KnownHostsRepository(file)
        repo.load()

        val key1 = fakeSshKey("ssh-ed25519", 0x11)
        val key2 = fakeSshKey("ssh-ed25519", 0x22)
        var lastPrompt: HostKeyPromptRequest? = null
        var nextAccept = false

        val verifier = ArcPaneHostKeyRepository(
            targetHost = "nas.local",
            targetPort = 2222,
            knownHostsRepo = repo,
            promptHandler = { req ->
                lastPrompt = req
                nextAccept
            }
        )

        // Unknown + reject
        nextAccept = false
        assertEquals(HostKeyRepository.NOT_INCLUDED, verifier.check("nas.local", key1))
        assertEquals(false, lastPrompt!!.isMismatch)

        // Unknown + accept -> stored
        nextAccept = true
        assertEquals(HostKeyRepository.OK, verifier.check("nas.local", key1))

        // Reload and verify match (no prompt needed)
        val reloaded = KnownHostsRepository(file).apply { load() }
        val verifier2 = ArcPaneHostKeyRepository("nas.local", 2222, reloaded) {
            throw AssertionError("Should not prompt on matching trusted host key")
        }
        assertEquals(HostKeyRepository.OK, verifier2.check("nas.local", key1))

        // Mismatch + reject
        nextAccept = false
        assertEquals(HostKeyRepository.CHANGED, verifier.check("nas.local", key2))
        assertEquals(true, lastPrompt!!.isMismatch)
        assertNotEquals(lastPrompt!!.existingTrusted!!.fingerprintSha256, lastPrompt!!.fingerprintSha256)

        // Mismatch + accept -> replaces key
        nextAccept = true
        assertEquals(HostKeyRepository.OK, verifier.check("nas.local", key2))
        assertEquals(HostKeyCheckResult.Match::class, repo.check("nas.local", 2222, key2)::class)
    }
}
