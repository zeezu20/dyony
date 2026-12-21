package com.example

import com.example.backup.AzmCodec
import com.example.backup.BackupError
import com.example.backup.BackupException
import com.example.backup.Pbkdf2
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM tests (no Robolectric) for the chunked AES-256-GCM `.azm` container.
 * Iterations are kept at the minimum allowed value to stay fast; one test uses
 * the production default to prove that path too.
 */
class AzmCodecTest {

    private val fastIterations = AzmCodec.MIN_ITERATIONS

    private fun enc(
        plaintext: ByteArray,
        password: String = "secret-password-1",
        iterations: Int = fastIterations,
        chunkSize: Int = AzmCodec.DEFAULT_CHUNK_SIZE
    ): ByteArray = AzmCodec.encrypt(
        plaintext = plaintext,
        password = password.toCharArray(),
        iterations = iterations,
        chunkSize = chunkSize
    )

    private fun dec(
        file: ByteArray,
        password: String = "secret-password-1"
    ): ByteArray = AzmCodec.decrypt(file, password.toCharArray())

    private fun assertRejected(expected: BackupError, file: ByteArray, password: String = "secret-password-1") {
        try {
            dec(file, password)
            fail("expected BackupException($expected) but nothing was thrown")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    private fun assertRejectedAny(file: ByteArray, password: String = "secret-password-1") {
        try {
            dec(file, password)
            fail("expected BackupException but nothing was thrown")
        } catch (_: BackupException) {
            // expected
        }
    }

    // ---- round trips ------------------------------------------------------------

    @Test
    fun `roundtrip empty payload`() {
        assertArrayEquals(ByteArray(0), dec(enc(ByteArray(0))))
    }

    @Test
    fun `roundtrip tiny payload`() {
        val data = "مرحبا".toByteArray()
        assertArrayEquals(data, dec(enc(data)))
    }

    @Test
    fun `roundtrip payload of exactly one chunk`() {
        val data = ByteArray(AzmCodec.DEFAULT_CHUNK_SIZE) { (it % 251).toByte() }
        assertArrayEquals(data, dec(enc(data)))
    }

    @Test
    fun `roundtrip payload of one chunk plus one byte`() {
        val data = ByteArray(AzmCodec.DEFAULT_CHUNK_SIZE + 1) { (it % 251).toByte() }
        assertArrayEquals(data, dec(enc(data)))
    }

    @Test
    fun `roundtrip payload spanning many chunks`() {
        val data = ByteArray(AzmCodec.DEFAULT_CHUNK_SIZE * 3 + 7) { (it % 199).toByte() }
        assertArrayEquals(data, dec(enc(data)))
    }

    @Test
    fun `roundtrip with production default iterations`() {
        val data = "النسخة الاحتياطية".toByteArray()
        val file = AzmCodec.encrypt(data, "password-1234".toCharArray())
        assertArrayEquals(data, AzmCodec.decrypt(file, "password-1234".toByteArray().let { "password-1234".toCharArray() }))
    }

    // ---- password --------------------------------------------------------------

    @Test
    fun `wrong password is rejected with a single generic error`() {
        val file = enc("data".toByteArray())
        assertRejected(BackupError.WRONG_PASSWORD_OR_CORRUPTED, file, password = "wrong-password")
    }

    @Test
    fun `password is wiped from the char array after encrypt and decrypt`() {
        val password = "wipe-me-please".toCharArray()
        val file = AzmCodec.encrypt("x".toByteArray(), password)
        assertTrue(password.all { it == '\u0000' })

        val password2 = "wipe-me-please".toCharArray()
        AzmCodec.decrypt(file, password2)
        assertTrue(password2.all { it == '\u0000' })
    }

    @Test
    fun `password never appears inside the file bytes`() {
        val password = "TopSecret123!"
        val file = enc("some payload".toByteArray(), password = password)
        val haystack = String(file, Charsets.ISO_8859_1)
        assertFalse(haystack.contains(password))
        assertFalse(haystack.contains(password.toByteArray().toString(Charsets.ISO_8859_1)))
    }

    // ---- tampering -------------------------------------------------------------

    @Test
    fun `flipping any header byte is rejected`() {
        val file = enc("header protected payload".toByteArray())
        // Sample every region of the 38-byte header.
        for (position in listOf(0, 3, 4, 5, 6, 7, 8, 9, 12, 13, 16, 17, 18, 33, 34, 37)) {
            val tampered = file.copyOf()
            tampered[position] = (tampered[position].toInt() xor 0x01).toByte()
            assertRejectedAny(tampered)
        }
    }

    @Test
    fun `flipping a byte inside each chunk ciphertext is rejected`() {
        val chunkSize = 512
        val data = randomBytes(chunkSize * 3)
        val file = enc(data, chunkSize = chunkSize)
        val header = AzmCodec.HEADER_SIZE
        val chunkOnDisk = chunkSize + AzmCodec.TAG_LENGTH + 4
        for (chunk in 0 until 3) {
            val position = header + chunk * chunkOnDisk + 4 + (chunkSize / 2)
            val tampered = file.copyOf()
            tampered[position] = (tampered[position].toInt() xor 0x80).toByte()
            assertRejected(BackupError.WRONG_PASSWORD_OR_CORRUPTED, tampered)
        }
    }

    @Test
    fun `changing iterations within a valid range still fails the tag`() {
        val file = enc("aad covers header".toByteArray())
        val tampered = file.copyOf()
        // iterations live at 9..12 (big endian); 1000 -> 1001 keeps it in range.
        tampered[12] = (tampered[12].toInt() + 1).toByte()
        assertRejected(BackupError.WRONG_PASSWORD_OR_CORRUPTED, tampered)
    }

    @Test
    fun `reordering two chunks is rejected`() {
        val chunkSize = 512
        val data = randomBytes(chunkSize * 2)
        val file = enc(data, chunkSize = chunkSize)
        val header = AzmCodec.HEADER_SIZE
        val chunkOnDisk = chunkSize + AzmCodec.TAG_LENGTH + 4
        val first = file.copyOfRange(header, header + chunkOnDisk)
        val second = file.copyOfRange(header + chunkOnDisk, header + 2 * chunkOnDisk)
        val reordered = file.copyOf()
        System.arraycopy(second, 0, reordered, header, chunkOnDisk)
        System.arraycopy(first, 0, reordered, header + chunkOnDisk, chunkOnDisk)
        assertRejectedAny(reordered)
    }

    // ---- truncation / trailing bytes -------------------------------------------

    @Test
    fun `truncation at every length of a small file is rejected`() {
        val file = enc("abcdefghij".toByteArray(), chunkSize = 256)
        for (length in 0 until file.size) {
            assertRejectedAny(file.copyOf(length))
        }
    }

    @Test
    fun `truncation exactly at a chunk boundary is rejected`() {
        val chunkSize = 512
        val data = randomBytes(chunkSize * 2 + 10)
        val file = enc(data, chunkSize = chunkSize)
        val chunkOnDisk = chunkSize + AzmCodec.TAG_LENGTH + 4
        // Cut right after chunk 0 (its isFinal flag was 0) and after chunk 1.
        assertRejectedAny(file.copyOf(AzmCodec.HEADER_SIZE + chunkOnDisk))
        assertRejectedAny(file.copyOf(AzmCodec.HEADER_SIZE + 2 * chunkOnDisk))
    }

    @Test
    fun `trailing bytes after the last chunk are rejected`() {
        val file = enc("payload".toByteArray())
        val withTrailer = file + byteArrayOf(0x00, 0x01, 0x02)
        assertRejectedAny(withTrailer)
    }

    // ---- header validation ------------------------------------------------------

    @Test
    fun `non azm bytes are rejected as unsupported file`() {
        assertRejected(BackupError.UNSUPPORTED_FILE, "not a backup at all".toByteArray())
        assertRejected(BackupError.UNSUPPORTED_FILE, ByteArray(0))
    }

    @Test
    fun `newer format version is rejected as unsupported azm version`() {
        val file = enc("future".toByteArray())
        val tampered = file.copyOf()
        // formatVersion is u16 big-endian at 4..5; write 2.
        tampered[4] = 0
        tampered[5] = 2
        assertRejected(BackupError.UNSUPPORTED_AZM_VERSION, tampered)
    }

    @Test
    fun `absurd header values are rejected before any key derivation`() {
        val salt = ByteArray(AzmCodec.SALT_LENGTH)
        val noncePrefix = ByteArray(AzmCodec.NONCE_PREFIX_LENGTH)

        // iterations above the allowed range
        assertRejected(
            BackupError.UNSAFE_KDF_PARAMS,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 5_000_001, chunkSize = 65_536)
        )
        // iterations below the allowed range
        assertRejected(
            BackupError.UNSAFE_KDF_PARAMS,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 999, chunkSize = 65_536)
        )
        // chunkSize above 1 MiB
        assertRejected(
            BackupError.INVALID_HEADER,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 1000, chunkSize = 1_048_577)
        )
        // chunkSize below 256
        assertRejected(
            BackupError.INVALID_HEADER,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 1000, chunkSize = 255)
        )
        // wrong salt length
        assertRejected(
            BackupError.INVALID_HEADER,
            craftFile(salt = ByteArray(15), noncePrefix = noncePrefix, iterations = 1000, chunkSize = 65_536)
        )
        // unknown kdf id
        assertRejected(
            BackupError.UNSUPPORTED_KDF,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 1000, chunkSize = 65_536, kdfId = 7)
        )
        // unknown cipher id
        assertRejected(
            BackupError.UNSUPPORTED_AEAD,
            craftFile(salt = salt, noncePrefix = noncePrefix, iterations = 1000, chunkSize = 65_536, cipherId = 9)
        )
    }

    @Test
    fun `a decompression bomb is rejected after decryption`() {
        // 40 MiB of zeros compress to a few KiB; the codec must refuse to
        // materialise more than MAX_PAYLOAD_BYTES of decompressed output.
        val zeros = ByteArray(40 * 1024 * 1024)
        val bomb = gzip(zeros)
        val file = craftFile(
            salt = ByteArray(AzmCodec.SALT_LENGTH),
            noncePrefix = ByteArray(AzmCodec.NONCE_PREFIX_LENGTH),
            iterations = 1000,
            chunkSize = 65_536,
            payload = bomb
        )
        assertRejected(BackupError.FILE_TOO_LARGE, file)
    }

    // ---- format properties -------------------------------------------------------

    @Test
    fun `payload is gzipped before encryption`() {
        val compressible = ByteArray(200_000) { 'a'.code.toByte() }
        val file = enc(compressible)
        assertTrue(
            "file (${file.size} B) should be far smaller than plaintext (${compressible.size} B)",
            file.size < compressible.size / 10
        )
    }

    @Test
    fun `two encryptions of the same data differ in salt and nonce prefix`() {
        val data = "same data".toByteArray()
        val a = enc(data)
        val b = enc(data)
        assertFalse(a.contentEquals(b))
        val saltA = a.copyOfRange(18, 34)
        val saltB = b.copyOfRange(18, 34)
        assertFalse(saltA.contentEquals(saltB))
        val prefixA = a.copyOfRange(34, 38)
        val prefixB = b.copyOfRange(34, 38)
        assertFalse(prefixA.contentEquals(prefixB))
    }

    @Test
    fun `header layout matches the documented 38 byte spec`() {
        val file = enc("x".toByteArray(), iterations = 600_000)
        assertEquals(38, AzmCodec.HEADER_SIZE)
        assertEquals("AZMB", String(file.copyOfRange(0, 4), Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(file).order(ByteOrder.BIG_ENDIAN)
        buf.position(4)                                        // skip magic
        assertEquals(1, buf.short.toInt() and 0xFFFF)          // formatVersion
        assertEquals(1, buf.get().toInt() and 0xFF)            // kdfId
        assertEquals(1, buf.get().toInt() and 0xFF)            // cipherId
        assertEquals(AzmCodec.FLAG_GZIP, buf.get().toInt() and 0xFF) // flags
        assertEquals(600_000, buf.int)                         // iterations
        assertEquals(AzmCodec.DEFAULT_CHUNK_SIZE, buf.int)     // chunkSize
        assertEquals(16, buf.get().toInt() and 0xFF)           // saltLength
        val salt = ByteArray(16); buf.get(salt)
        val noncePrefix = ByteArray(4); buf.get(noncePrefix)
        assertEquals(38, buf.position())
    }

    @Test
    fun `hasMagic recognises only the azm prefix`() {
        assertTrue(AzmCodec.hasMagic("AZMB-rest".toByteArray()))
        assertTrue(AzmCodec.hasMagic("AZMB".toByteArray()))
        assertFalse(AzmCodec.hasMagic("AZM".toByteArray()))
        assertFalse(AzmCodec.hasMagic("DWNAZMBK".toByteArray()))
        assertFalse(AzmCodec.hasMagic(ByteArray(0)))
    }

    // ---- helpers -----------------------------------------------------------------

    private fun gzip(data: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    /**
     * Deterministic incompressible bytes. Patterned input (e.g. `it % 251`)
     * can shrink under gzip below the chunk boundaries these tests rely on.
     */
    private fun randomBytes(size: Int): ByteArray =
        ByteArray(size).also { java.util.Random(42L).nextBytes(it) }

    /** Builds a structurally valid file with attacker-controlled header fields. */
    private fun craftFile(
        salt: ByteArray,
        noncePrefix: ByteArray,
        iterations: Int,
        chunkSize: Int,
        kdfId: Int = AzmCodec.KDF_PBKDF2_HMAC_SHA256,
        cipherId: Int = AzmCodec.CIPHER_AES_256_GCM_CHUNKED,
        payload: ByteArray = gzip("x".toByteArray())
    ): ByteArray {
        // Variable size so an invalid salt length keeps the field/salt framing.
        val header = ByteArray(18 + salt.size + noncePrefix.size)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        buf.put("AZMB".toByteArray(Charsets.US_ASCII))
        buf.putShort(1)
        buf.put(kdfId.toByte())
        buf.put(cipherId.toByte())
        buf.put(AzmCodec.FLAG_GZIP.toByte())
        buf.putInt(iterations)
        buf.putInt(chunkSize)
        buf.put(salt.size.toByte())
        buf.put(salt)
        buf.put(noncePrefix)
        check(buf.position() == header.size)

        val key = Pbkdf2.derive("secret-password-1".toCharArray(), salt, iterations, 32)
        val body = java.io.ByteArrayOutputStream()
        val chunkCount = (payload.size + chunkSize - 1) / chunkSize
        for (index in 0 until chunkCount) {
            val from = index * chunkSize
            val chunk = payload.copyOfRange(from, minOf(from + chunkSize, payload.size))
            val nonce = noncePrefix + index.toLong().toBigEndian()
            val isFinal = if (index == chunkCount - 1) 1.toByte() else 0.toByte()
            val aad = header + index.toLong().toBigEndian() + isFinal
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(aad)
            val ct = cipher.doFinal(chunk)
            body.write(byteArrayOf((ct.size ushr 24).toByte(), (ct.size ushr 16).toByte(), (ct.size ushr 8).toByte(), ct.size.toByte()))
            body.write(ct)
        }
        key.fill(0)
        return header + body.toByteArray()
    }

    private fun Long.toBigEndian(): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(this).array()
}
