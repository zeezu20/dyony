package com.example

import com.example.backup.AzmCodec
import com.example.backup.BackupError
import com.example.backup.BackupException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The frozen `golden_v1.azm` resource (format version 1) must stay readable
 * in every future release — this is the compatibility anchor for the
 * `.azm` container. Regenerate only via GoldenAzmFileGeneratorTest when the
 * file is intentionally missing.
 */
class GoldenAzmFileTest {

    private fun goldenBytes(): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("golden_v1.azm")!!.readBytes()

    @Test
    fun `golden v1 file decrypts with its password`() {
        val bytes = goldenBytes()
        assertTrue(AzmCodec.hasMagic(bytes))
        assertEquals(1, (bytes[4].toInt() and 0xFF) shl 8 or (bytes[5].toInt() and 0xFF)) // formatVersion

        val payload = String(AzmCodec.decrypt(bytes, "golden-password-123".toCharArray()), Charsets.UTF_8)
        assertTrue(payload.contains("\"magic\":\"diwani-backup\""))
        assertTrue(payload.contains("frozen v1 sample"))
        assertTrue(payload.contains("مرحبا 😀"))
    }

    @Test
    fun `golden v1 file refuses the wrong password`() {
        try {
            AzmCodec.decrypt(goldenBytes(), "wrong-password-999".toCharArray())
            fail("expected WRONG_PASSWORD_OR_CORRUPTED")
        } catch (e: BackupException) {
            assertEquals(BackupError.WRONG_PASSWORD_OR_CORRUPTED, e.error)
        }
    }

    @Test
    fun `golden v1 file refuses a flipped body byte`() {
        val bytes = goldenBytes()
        val tampered = bytes.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        try {
            AzmCodec.decrypt(tampered, "golden-password-123".toCharArray())
            fail("expected WRONG_PASSWORD_OR_CORRUPTED")
        } catch (e: BackupException) {
            assertEquals(BackupError.WRONG_PASSWORD_OR_CORRUPTED, e.error)
        }
    }
}
