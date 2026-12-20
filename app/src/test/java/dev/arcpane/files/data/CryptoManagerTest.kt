package dev.arcpane.files.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class CryptoManagerTest {
    @Test
    fun aesGcmRoundTripUsesUniqueIvAndRejectsTampering() {
        val engine = SoftwareAesGcmCipherEngine()
        val plaintext = """{"host":"nas.local","password":"ultra-secret-password"}"""
        val enc1 = engine.encrypt(plaintext.toByteArray(Charsets.UTF_8))
        val enc2 = engine.encrypt(plaintext.toByteArray(Charsets.UTF_8))

        assertNotEquals(enc1, enc2)
        assertEquals(plaintext, engine.decrypt(enc1).decodeToString())
        assertEquals(plaintext, engine.decrypt(enc2).decodeToString())

        val raw = Base64.getDecoder().decode(enc1)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = Base64.getEncoder().encodeToString(raw)

        try {
            engine.decrypt(tampered)
            fail("Expected decryption failure on tampered ciphertext")
        } catch (_: Exception) {
            // expected AEADBadTagException
        }
    }
}
