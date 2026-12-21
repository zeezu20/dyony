package com.example.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The `.azm` encrypted backup container.
 *
 * Layout (big-endian), 38-byte header authenticated as AAD on every chunk:
 * ```
 *  0..3   magic "AZMB"
 *  4..5   formatVersion (u16, = 1)
 *  6      kdfId         (= 1: PBKDF2-HMAC-SHA256)
 *  7      cipherId      (= 1: AES-256-GCM, chunked)
 *  8      flags         (bit 0: payload is gzip-compressed)
 *  9..12  iterations    (u32, 1_000..5_000_000)
 * 13..16  chunkSize     (u32, 256..1 MiB, plaintext bytes per chunk)
 * 17      saltLength    (= 16)
 * 18..33  salt          (16 random bytes)
 * 34..37  noncePrefix   (4 random bytes)
 * ```
 * Body = repeated `[u32 ciphertextLength][ciphertext]` chunks. Chunk `i` uses
 * `nonce = noncePrefix || i` (4+8 = 12 bytes) and
 * `aad = header || i || isFinal` (38+8+1 = 47 bytes), where `isFinal` is 1
 * only on the last chunk. The 16-byte GCM tag is appended to each ciphertext.
 *
 * GZIP compression happens before encryption and decompression after
 * decryption, with a hard cap on the decompressed size (zip-bomb guard).
 */
object AzmCodec {

    const val MAGIC = "AZMB"
    private val MAGIC_BYTES = MAGIC.toByteArray(Charsets.US_ASCII)

    const val FORMAT_VERSION = 1
    const val KDF_PBKDF2_HMAC_SHA256 = 1
    const val CIPHER_AES_256_GCM_CHUNKED = 1
    const val FLAG_GZIP = 0x01

    const val HEADER_SIZE = 38
    const val SALT_LENGTH = 16
    const val NONCE_PREFIX_LENGTH = 4
    const val TAG_LENGTH = 16
    const val NONCE_LENGTH = NONCE_PREFIX_LENGTH + 8 // prefix || u64 chunk index

    const val DEFAULT_CHUNK_SIZE = 65_536
    const val MIN_CHUNK_SIZE = 256
    const val MAX_CHUNK_SIZE = 1_048_576 // 1 MiB

    const val MIN_ITERATIONS = 1_000
    const val MAX_ITERATIONS = 5_000_000
    const val DEFAULT_ITERATIONS = 600_000

    /** Hard cap on decompressed payload size (also guards zip bombs). */
    const val MAX_PAYLOAD_BYTES = 32L * 1024 * 1024

    /** Hard cap on the whole encrypted file (32 MB, per the format spec). */
    const val MAX_FILE_BYTES = 32L * 1024 * 1024

    /** True when [bytes] start with the `.azm` magic prefix. */
    fun hasMagic(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC_BYTES.size &&
            (0 until MAGIC_BYTES.size).all { bytes[it] == MAGIC_BYTES[it] }

    /** Encrypts [plaintext] into a complete `.azm` file. */
    fun encrypt(
        plaintext: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        chunkSize: Int = DEFAULT_CHUNK_SIZE
    ): ByteArray = try {
        encryptInternal(plaintext, password, iterations, chunkSize)
    } finally {
        password.fill('\u0000')
    }

    private fun encryptInternal(
        plaintext: ByteArray,
        password: CharArray,
        iterations: Int,
        chunkSize: Int
    ): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "iterations must be in $MIN_ITERATIONS..$MAX_ITERATIONS"
        }
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            "chunkSize must be in $MIN_CHUNK_SIZE..$MAX_CHUNK_SIZE"
        }
        if (plaintext.size > MAX_PAYLOAD_BYTES) throw BackupException(BackupError.FILE_TOO_LARGE)

        val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
        val noncePrefix = ByteArray(NONCE_PREFIX_LENGTH).also { SecureRandom().nextBytes(it) }

        val header = buildHeader(iterations, chunkSize, salt, noncePrefix)
        val payload = gzip(plaintext)
        val key = Pbkdf2.derive(password, salt, iterations, 32)
        try {
            val body = ByteArrayOutputStream(payload.size + 64)
            val chunkCount = ((payload.size + chunkSize - 1) / chunkSize).coerceAtLeast(1)
            for (index in 0 until chunkCount) {
                val from = index * chunkSize
                val chunk = payload.copyOfRange(from, minOf(from + chunkSize, payload.size))
                val isFinal = if (index == chunkCount - 1) 1 else 0
                body.write(u32(chunk.size + TAG_LENGTH))
                body.write(encryptChunk(key, header, noncePrefix, index.toLong(), isFinal, chunk))
            }
            val file = header + body.toByteArray()
            if (file.size > MAX_FILE_BYTES) throw BackupException(BackupError.FILE_TOO_LARGE)
            return file
        } finally {
            key.fill(0)
            password.fill('\u0000')
        }
    }

    /** Decrypts a complete `.azm` file back to its original plaintext. */
    fun decrypt(file: ByteArray, password: CharArray): ByteArray = try {
        decryptInternal(file, password)
    } finally {
        password.fill('\u0000')
    }

    private fun decryptInternal(file: ByteArray, password: CharArray): ByteArray {
        val header = parseHeader(file)
        val key = Pbkdf2.derive(
            password,
            file.copyOfRange(18, 18 + SALT_LENGTH),
            header.iterations,
            32
        )
        try {
            val payload = ByteArrayOutputStream()
            var position = HEADER_SIZE
            var index = 0L
            while (true) {
                if (position + 4 > file.size) throw BackupException(BackupError.INVALID_HEADER)
                val ctLength = readU32(file, position)
                position += 4
                if (ctLength < TAG_LENGTH || position + ctLength > file.size) {
                    throw BackupException(BackupError.INVALID_HEADER)
                }
                if (ctLength - TAG_LENGTH > header.chunkSize) {
                    throw BackupException(BackupError.INVALID_HEADER)
                }
                val isFinal = if (position + ctLength == file.size) 1 else 0
                val plain = decryptChunk(
                    key, file.copyOfRange(0, HEADER_SIZE), header.noncePrefix,
                    index, isFinal, file.copyOfRange(position, position + ctLength)
                )
                position += ctLength
                // Every chunk but the last must be exactly chunkSize long, so a
                // payload cut mid-stream cannot be silently accepted.
                if (isFinal == 0 && plain.size != header.chunkSize) {
                    throw BackupException(BackupError.INVALID_HEADER)
                }
                payload.write(plain)
                if (payload.size() > MAX_PAYLOAD_BYTES) {
                    throw BackupException(BackupError.FILE_TOO_LARGE)
                }
                if (isFinal == 1) break
                index++
            }
            if (position != file.size) throw BackupException(BackupError.INVALID_HEADER)
            val bytes = payload.toByteArray()
            return if (header.flags and FLAG_GZIP != 0) gunzip(bytes) else bytes
        } finally {
            key.fill(0)
            password.fill('\u0000')
        }
    }

    // ---- header -----------------------------------------------------------------

    private data class Header(
        val flags: Int,
        val iterations: Int,
        val chunkSize: Int,
        val noncePrefix: ByteArray
    )

    private fun buildHeader(iterations: Int, chunkSize: Int, salt: ByteArray, noncePrefix: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        buffer.put(MAGIC_BYTES)
        buffer.putShort(FORMAT_VERSION.toShort())
        buffer.put(KDF_PBKDF2_HMAC_SHA256.toByte())
        buffer.put(CIPHER_AES_256_GCM_CHUNKED.toByte())
        buffer.put(FLAG_GZIP.toByte())
        buffer.putInt(iterations)
        buffer.putInt(chunkSize)
        buffer.put(SALT_LENGTH.toByte())
        buffer.put(salt)
        buffer.put(noncePrefix)
        check(buffer.position() == HEADER_SIZE)
        return buffer.array()
    }

    private fun parseHeader(file: ByteArray): Header {
        if (!hasMagic(file)) throw BackupException(BackupError.UNSUPPORTED_FILE)
        if (file.size < HEADER_SIZE) throw BackupException(BackupError.INVALID_HEADER)
        val buffer = ByteBuffer.wrap(file, 0, HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        buffer.position(4)
        val formatVersion = buffer.short.toInt() and 0xFFFF
        if (formatVersion != FORMAT_VERSION) {
            throw BackupException(BackupError.UNSUPPORTED_AZM_VERSION)
        }
        val kdfId = buffer.get().toInt() and 0xFF
        val cipherId = buffer.get().toInt() and 0xFF
        val flags = buffer.get().toInt() and 0xFF
        val iterations = buffer.int
        val chunkSize = buffer.int
        val saltLength = buffer.get().toInt() and 0xFF

        if (saltLength != SALT_LENGTH) throw BackupException(BackupError.INVALID_HEADER)
        if (kdfId != KDF_PBKDF2_HMAC_SHA256) throw BackupException(BackupError.UNSUPPORTED_KDF)
        if (cipherId != CIPHER_AES_256_GCM_CHUNKED) throw BackupException(BackupError.UNSUPPORTED_AEAD)
        if (flags and FLAG_GZIP.inv() != 0) throw BackupException(BackupError.INVALID_HEADER)
        if (chunkSize !in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            throw BackupException(BackupError.INVALID_HEADER)
        }
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw BackupException(BackupError.UNSAFE_KDF_PARAMS)
        }
        if (file.size > MAX_FILE_BYTES) throw BackupException(BackupError.FILE_TOO_LARGE)

        val noncePrefix = file.copyOfRange(34, 34 + NONCE_PREFIX_LENGTH)
        return Header(flags, iterations, chunkSize, noncePrefix)
    }

    // ---- chunk crypto -------------------------------------------------------------

    private fun chunkNonce(noncePrefix: ByteArray, index: Long): ByteArray =
        noncePrefix + ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(index).array()

    private fun chunkAad(header: ByteArray, index: Long, isFinal: Int): ByteArray =
        header +
            ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(index).array() +
            isFinal.toByte()

    private fun encryptChunk(
        key: ByteArray,
        header: ByteArray,
        noncePrefix: ByteArray,
        index: Long,
        isFinal: Int,
        chunk: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, chunkNonce(noncePrefix, index)))
        cipher.updateAAD(chunkAad(header, index, isFinal))
        return cipher.doFinal(chunk)
    }

    private fun decryptChunk(
        key: ByteArray,
        header: ByteArray,
        noncePrefix: ByteArray,
        index: Long,
        isFinal: Int,
        ciphertext: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, chunkNonce(noncePrefix, index)))
        cipher.updateAAD(chunkAad(header, index, isFinal))
        return try {
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            // One generic message: a wrong password and a tampered file must
            // not be distinguishable from outside.
            throw BackupException(BackupError.WRONG_PASSWORD_OR_CORRUPTED)
        } catch (_: GeneralSecurityException) {
            throw BackupException(BackupError.WRONG_PASSWORD_OR_CORRUPTED)
        }
    }

    // ---- helpers ------------------------------------------------------------------

    private fun u32(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun readU32(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size / 2 + 16)
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gunzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        GZIPInputStream(ByteArrayInputStream(data)).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > MAX_PAYLOAD_BYTES) {
                    throw BackupException(BackupError.FILE_TOO_LARGE)
                }
            }
        }
        return out.toByteArray()
    }
}
