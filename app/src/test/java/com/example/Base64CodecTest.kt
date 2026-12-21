package com.example

import com.example.backup.Base64Codec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * RFC 4648 §10 vectors plus strictness checks for the pure-Kotlin Base64
 * used to embed attachments inside JSON backups.
 */
class Base64CodecTest {

    // ---- RFC 4648 §10 vectors ----------------------------------------------------

    @Test
    fun `rfc 4648 vectors round trip`() {
        val vectors = listOf(
            "" to "",
            "f" to "Zg==",
            "fo" to "Zm8=",
            "foo" to "Zm9v",
            "foob" to "Zm9vYg==",
            "fooba" to "Zm9vYmE=",
            "foobar" to "Zm9vYmFy"
        )
        for ((plain, encoded) in vectors) {
            assertEquals(encoded, Base64Codec.encode(plain.toByteArray(Charsets.US_ASCII)))
            val decoded = Base64Codec.decode(encoded)
            assertEquals(plain, decoded?.toString(Charsets.US_ASCII))
        }
    }

    // ---- binary fidelity ----------------------------------------------------------

    @Test
    fun `every byte value round trips`() {
        val bytes = ByteArray(256) { it.toByte() }
        val decoded = Base64Codec.decode(Base64Codec.encode(bytes))
        assertArrayEquals(bytes, decoded)
    }

    @Test
    fun `random lengths round trip`() {
        for (size in 0..64) {
            val bytes = ByteArray(size) { (it * 31 + 7).toByte() }
            assertArrayEquals(bytes, Base64Codec.decode(Base64Codec.encode(bytes)))
        }
    }

    // ---- strict rejection ---------------------------------------------------------

    @Test
    fun `malformed input is rejected`() {
        assertNull(Base64Codec.decode("Zg="))       // wrong padding length
        assertNull(Base64Codec.decode("Zg"))        // not multiple of 4
        assertNull(Base64Codec.decode("Zm9v!"))     // illegal character
        assertNull(Base64Codec.decode("Zm9v "))     // whitespace not allowed
        assertNull(Base64Codec.decode("Zg==Zg=="))  // '=' in the middle
        assertNull(Base64Codec.decode("=g=="))      // '=' at the start
        assertNull(Base64Codec.decode("Zh=="))      // non-zero trailing bits (f=0x66, 'h' has low bits)
    }

    @Test
    fun `decode of empty string is empty bytes`() {
        assertArrayEquals(ByteArray(0), Base64Codec.decode(""))
    }
}
