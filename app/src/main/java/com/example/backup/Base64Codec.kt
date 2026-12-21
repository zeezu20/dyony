package com.example.backup

/**
 * Minimal RFC 4648 Base64 (standard alphabet, with padding) in pure Kotlin.
 *
 * Why not the platform ones:
 *  - `java.util.Base64` needs API 26 while minSdk is 24 (no desugaring here);
 *  - `android.util.Base64` would drag an `android.*` dependency into the
 *    JVM-tested codecs.
 */
object Base64Codec {

    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { index, char -> this[char.code] = index }
    }

    /** Encodes [bytes] into standard Base64 with `=` padding. */
    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i + 3 <= bytes.size) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or
                ((bytes[i + 1].toInt() and 0xFF) shl 8) or
                (bytes[i + 2].toInt() and 0xFF)
            out.append(ALPHABET[(n shr 18) and 63])
            out.append(ALPHABET[(n shr 12) and 63])
            out.append(ALPHABET[(n shr 6) and 63])
            out.append(ALPHABET[n and 63])
            i += 3
        }
        when (bytes.size - i) {
            1 -> {
                val n = (bytes[i].toInt() and 0xFF) shl 16
                out.append(ALPHABET[(n shr 18) and 63])
                out.append(ALPHABET[(n shr 12) and 63])
                out.append("==")
            }
            2 -> {
                val n = ((bytes[i].toInt() and 0xFF) shl 16) or
                    ((bytes[i + 1].toInt() and 0xFF) shl 8)
                out.append(ALPHABET[(n shr 18) and 63])
                out.append(ALPHABET[(n shr 12) and 63])
                out.append(ALPHABET[(n shr 6) and 63])
                out.append('=')
            }
        }
        return out.toString()
    }

    /**
     * Strict decode: standard alphabet only, correct length and padding,
     * `=` only at the very end, and zero trailing bits (canonical form).
     * Returns null for anything malformed — never a partial result.
     */
    fun decode(text: String): ByteArray? {
        if (text.isEmpty()) return ByteArray(0)
        if (text.length % 4 != 0) return null

        val pad = when {
            text.endsWith("==") -> 2
            text.endsWith("=") -> 1
            else -> 0
        }
        // '=' may only appear in the final padded positions.
        val firstEq = text.indexOf('=')
        if (firstEq in 0 until (text.length - pad)) return null

        val out = ByteArray(text.length / 4 * 3 - pad)
        var outIndex = 0
        var i = 0
        while (i < text.length) {
            val lastBlock = i + 4 == text.length
            var n = 0
            var dataChars = 0
            for (j in 0 until 4) {
                val char = text[i + j]
                if (char == '=') continue // only reachable in the last block
                val value = if (char.code < 128) DECODE_TABLE[char.code] else -1
                if (value < 0) return null
                n = (n shl 6) or value
                dataChars++
            }
            if (!lastBlock && dataChars != 4) return null

            val dataBits = dataChars * 6
            val emit = dataBits / 8 // full block: 3, one pad: 2, two pads: 1
            // Unused low bits of the final block must be zero (canonical form).
            val leftover = dataBits - emit * 8
            if (leftover > 0 && (n and ((1 shl leftover) - 1)) != 0) return null
            for (k in 0 until emit) {
                out[outIndex++] = (n shr (dataBits - 8 - 8 * k)).toByte()
            }
            i += 4
        }
        return out
    }
}
