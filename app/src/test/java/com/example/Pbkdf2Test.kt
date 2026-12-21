package com.example

import com.example.backup.Pbkdf2
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure-JVM tests (no Robolectric) for the hand-rolled PBKDF2-HMAC-SHA256.
 *
 * Vectors are from RFC 7914 §11 ("Test Vectors for PBKDF2 with HMAC-SHA-256").
 */
class Pbkdf2Test {

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun unhex(hex: String): ByteArray =
        hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun derive(
        password: String,
        salt: String,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray = Pbkdf2.derive(
        password = password.toCharArray(),
        salt = salt.toByteArray(Charsets.US_ASCII),
        iterations = iterations,
        keyLengthBytes = keyLengthBytes
    )

    @Test
    fun `rfc7914 vector 1 - passwd salt 1 iteration 64 bytes`() {
        val expected = unhex(
            "55ac046e56e3089fec1691c22544b605" +
                "f94185216dde0465e68b9d57c20dacbc" +
                "49ca9cccf179b645991664b39d77ef31" +
                "7c71b845b1e30bd509112041d3a19783"
        )
        val actual = derive(password = "passwd", salt = "salt", iterations = 1, keyLengthBytes = 64)
        assertArrayEquals(expected, actual)
    }

    @Test
    fun `rfc7914 vector 2 - Password NaCl 80000 iterations 64 bytes`() {
        val expected = unhex(
            "4ddcd8f60b98be21830cee5ef22701f9" +
                "641a4418d04c0414aeff08876b34ab56" +
                "a1d425a1225833549adb841b51c9b317" +
                "6a272bdebba1d078478f62b397f33c8d"
        )
        val actual = derive(password = "Password", salt = "NaCl", iterations = 80_000, keyLengthBytes = 64)
        assertArrayEquals(expected, actual)
    }

    /** Matches the JVM's standard PBKDF2WithHmacSHA256 for ASCII and Arabic passwords. */
    @Test
    fun `matches SecretKeyFactory for ascii and arabic passwords`() {
        val cases = listOf(
            "correct horse battery staple",
            "كلمة-سر-عربية-123",
            "أحمد يحب ذهبًا 💎",
            ""
        )
        val salt = "0123456789abcdef".toByteArray(Charsets.US_ASCII)
        for (password in cases) {
            for (iterations in listOf(1, 10, 1000)) {
                val mine = Pbkdf2.derive(password.toCharArray(), salt, iterations, 32)
                val spec: KeySpec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
                val standard = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).encoded
                assertArrayEquals(
                    "password='$password' iterations=$iterations",
                    standard,
                    mine
                )
            }
        }
    }

    /** NFC: decomposed and precomposed forms of the same text derive the same key. */
    @Test
    fun `nfc normalization makes composed and decomposed passwords equal`() {
        val precomposed = "café"                 // é as U+00E9
        val decomposed = "cafe\u0301"            // e + combining acute
        assertTrue(precomposed != decomposed)
        val salt = "saltsaltsaltsalt".toByteArray(Charsets.US_ASCII)
        val a = Pbkdf2.derive(precomposed.toCharArray(), salt, 100, 32)
        val b = Pbkdf2.derive(decomposed.toCharArray(), salt, 100, 32)
        assertArrayEquals(a, b)
    }

    /** Output length is honoured exactly, including non-multiple-of-32 lengths. */
    @Test
    fun `derives requested key length`() {
        for (length in listOf(16, 32, 48, 64)) {
            val key = derive("pw", "salt", 5, length)
            assertEquals(length, key.size)
        }
    }

    /** Different salt or iteration count must yield a different key. */
    @Test
    fun `different salt and iterations give different keys`() {
        val base = derive("pw", "salt-A", 100, 32)
        val otherSalt = derive("pw", "salt-B", 100, 32)
        val otherIters = derive("pw", "salt-A", 101, 32)
        assertTrue(!base.contentEquals(otherSalt))
        assertTrue(!base.contentEquals(otherIters))
    }
}
