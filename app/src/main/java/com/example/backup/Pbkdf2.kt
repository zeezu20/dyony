package com.example.backup

import java.text.Normalizer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * PBKDF2-HMAC-SHA256 implemented on top of [Mac] ("HmacSHA256").
 *
 * The platform `SecretKeyFactory("PBKDF2WithHmacSHA256")` only exists from
 * API 26 while the app's minSdk is 24, so the PRF is driven manually here.
 * The result is byte-for-byte identical to the standard implementation
 * (verified in tests against RFC 7914 §11 vectors and against the JVM's
 * SecretKeyFactory), and the password is NFC-normalized before conversion
 * to UTF-8 so equivalent Unicode forms derive the same key on every device.
 *
 * This object never stores the password; callers own wiping their CharArray.
 */
object Pbkdf2 {

    const val ALGORITHM = "HmacSHA256"
    const val HASH_LENGTH_BYTES = 32

    /**
     * Derives [keyLengthBytes] bytes from [password] and [salt].
     *
     * @param iterations PBKDF2 iteration count (must be >= 1).
     * @throws IllegalArgumentException for invalid parameters.
     */
    fun derive(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        require(iterations >= 1) { "iterations must be >= 1" }
        require(keyLengthBytes >= 1) { "keyLengthBytes must be >= 1" }

        val normalized = Normalizer.normalize(String(password), Normalizer.Form.NFC)
        val passwordBytes = normalized.toByteArray(Charsets.UTF_8)
        try {
            val mac = Mac.getInstance(ALGORITHM)
            // HMAC treats an empty key as the block-size zero pad; SecretKeySpec
            // rejects empty arrays outright, so an empty password gets the pad.
            val macKey = if (passwordBytes.isEmpty()) ByteArray(64) else passwordBytes
            mac.init(SecretKeySpec(macKey, ALGORITHM))
            val hashLength = HASH_LENGTH_BYTES
            val blockCount = (keyLengthBytes + hashLength - 1) / hashLength
            val derived = ByteArray(blockCount * hashLength)

            val saltBlock = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, saltBlock, 0, salt.size)

            for (block in 1..blockCount) {
                saltBlock[salt.size] = (block ushr 24).toByte()
                saltBlock[salt.size + 1] = (block ushr 16).toByte()
                saltBlock[salt.size + 2] = (block ushr 8).toByte()
                saltBlock[salt.size + 3] = block.toByte()

                var u = mac.doFinal(saltBlock)
                val t = u.copyOf()
                for (iteration in 2..iterations) {
                    val next = mac.doFinal(u)
                    u.fill(0)
                    for (i in t.indices) {
                        t[i] = (t[i].toInt() xor next[i].toInt()).toByte()
                    }
                    u = next
                }
                u.fill(0)
                System.arraycopy(t, 0, derived, (block - 1) * hashLength, hashLength)
                t.fill(0)
            }

            return if (derived.size == keyLengthBytes) {
                derived
            } else {
                derived.copyOf(keyLengthBytes)
            }
        } finally {
            passwordBytes.fill(0)
        }
    }
}
