package com.example.utils

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Pure helpers for reading backup files: text decoding (UTF-8 / UTF-16 BOMs),
 * flexible number parsing (Arabic digits, thousands separators) and date parsing
 * (ISO text, Excel serial dates, unix seconds/millis). Unit-testable on the JVM.
 */
object BackupFormats {

    private val digitMap: Map<Char, Char> = buildMap {
        val arabicIndic = "٠١٢٣٤٥٦٧٨٩"
        val extended = "۰۱۲۳۴۵۶۷۸۹"
        for (i in 0..9) {
            put(arabicIndic[i], ('0' + i))
            put(extended[i], ('0' + i))
        }
        put('٫', '.') // Arabic decimal separator
        put('٬', ',') // Arabic thousands separator
    }

    private fun normalizeDigits(raw: String): String =
        buildString(raw.length) { for (ch in raw) append(digitMap[ch] ?: ch) }

    /** Decodes bytes that may be UTF-8 (with or without BOM) or UTF-16 LE/BE with BOM. */
    fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        val start = if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0
        return String(bytes, start, bytes.size - start, Charsets.UTF_8)
    }

    /** True for ZIP archives (our full backup archive with attachments). */
    fun isZip(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        return b0 == 0x50 && b1 == 0x4B &&
            (b2 == 0x03 || b2 == 0x05 || b2 == 0x07)
    }

    /**
     * Parses a numeric CSV cell: tolerates Arabic digits, thousands separators
     * (`,` or `٬`), spaces, currency letters/symbols and accounting parentheses `(12.5)`.
     * Returns null for blank or unparseable cells.
     */
    fun parseNumber(raw: String?): Double? {
        if (raw == null) return null
        var s = normalizeDigits(raw).trim()
        if (s.isEmpty()) return null
        var negative = false
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true
            s = s.substring(1, s.length - 1)
        }
        val cleaned = buildString {
            for (ch in s) {
                if (ch.isDigit() || ch == '.' || ch == '-' || ch == '+') append(ch)
            }
        }
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == "+" || cleaned == ".") return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return if (negative) -value else value
    }

    /**
     * Parses a date cell to epoch millis:
     * - numeric values: Excel serial days (small numbers), unix seconds or millis
     * - text: common ISO / `dd/MM/yyyy` / `yyyy-MM-dd` / `dd-MM-yyyy` patterns
     * Returns null when the value cannot be parsed.
     */
    fun parseDateMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = normalizeDigits(raw).trim().trim('"')
        if (s.isEmpty()) return null
        val numeric = s.toDoubleOrNull()
        if (numeric != null) {
            return when {
                numeric <= 0 -> null
                numeric < 100_000 -> ((numeric - 25569.0) * 86_400_000.0).toLong() // Excel serial
                numeric < 100_000_000_000.0 -> (numeric * 1000.0).toLong() // unix seconds
                else -> numeric.toLong() // unix millis
            }
        }
        // Drop a trailing Z / timezone offset only for patterns that already include time.
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "yyyy/MM/dd",
            "yyyy.MM.dd",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy",
            "d/M/yyyy",
            "dd-MM-yyyy HH:mm",
            "dd-MM-yyyy",
            "d-M-yyyy",
            "dd.MM.yyyy",
            "d.M.yyyy"
        )
        for (pattern in formats) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = parser.parse(s)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    /** Detects the CSV delimiter from the header line (`,` vs `;`). */
    fun detectCsvDelimiter(headerLine: String): Char {
        val commas = headerLine.count { it == ',' }
        val semicolons = headerLine.count { it == ';' }
        return if (semicolons > commas) ';' else ','
    }
}
