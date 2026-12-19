package com.example.utils

/**
 * Pure phone-number helpers used by WhatsApp reminders, the party editor and
 * contact import. No Android dependencies so the logic is unit-testable on the JVM.
 */
object PhoneUtils {

    private val arabicIndic = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    /** Converts Arabic/Persian digits to Latin and keeps only digits (and a leading + when present). */
    fun normalizeDigits(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw.trim()) {
            val latin = arabicIndic[ch] ?: ch
            when {
                latin.isDigit() -> sb.append(latin)
                latin == '+' && sb.isEmpty() -> sb.append('+')
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes a phone number to digits-only E.164 (without the leading `+`),
     * defaulting to Iraq (+964). Returns "" when there are no digits at all.
     *
     * Accepted Iraqi forms: 07XXXXXXXXX, 7XXXXXXXXX, 9647XXXXXXXXX, +964 7…, 00964 7…
     */
    fun toE164(raw: String, defaultCountryCode: String = "964"): String {
        var s = normalizeDigits(raw)
        if (s.isEmpty() || s == "+") return ""
        val explicitInternational = s.startsWith("+") || s.startsWith("00")
        if (s.startsWith("+")) s = s.substring(1)
        if (s.startsWith("00")) s = s.substring(2)
        if (s.isEmpty()) return ""
        if (s.startsWith(defaultCountryCode)) return s
        // Explicit +/00 foreign numbers are already international; don't prepend Iraq's code.
        if (explicitInternational) return s
        // Local Iraqi mobile: 07XXXXXXXXX (11 digits) or 7XXXXXXXXX (10 digits)
        if (defaultCountryCode == "964") {
            if (s.startsWith("07") && s.length == 11) return "964" + s.substring(1)
            if (s.startsWith("7") && s.length == 10) return "964$s"
        }
        return if (s.startsWith("0")) defaultCountryCode + s.substring(1) else defaultCountryCode + s
    }

    /** True when the number is a valid Iraqi mobile after normalization (+9647XXXXXXXXX). */
    fun isValidIraqiPhone(raw: String): Boolean {
        val normalized = toE164(raw, "964")
        return normalized.matches(Regex("^9647\\d{9}$"))
    }

    /** Converts E.164 digits back to the local Iraqi display form (07XXXXXXXXX), or null. */
    fun localIraqiPhone(raw: String): String? {
        val normalized = toE164(raw, "964")
        return if (normalized.matches(Regex("^9647\\d{9}$"))) "0" + normalized.substring(3) else null
    }

    /**
     * Storage format: E.164 with a leading `+` (e.g. `+9647701234567`) when the
     * input contains a plausible phone number (>= 7 digits); otherwise the trimmed raw value.
     */
    fun toStoredPhone(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val digits = normalizeDigits(trimmed).trimStart('+')
        if (digits.length < 7 || !digits.all { it.isDigit() }) return trimmed
        val e164 = toE164(trimmed)
        return if (e164.isNotEmpty()) "+$e164" else trimmed
    }

    /** Display format: local Iraqi `07XXXXXXXXX` when possible, else the stored value. */
    fun toDisplayPhone(raw: String): String {
        return localIraqiPhone(raw) ?: raw.trim()
    }

    /**
     * Validates a phone for the party editor:
     * - blank is allowed (phone is optional)
     * - Iraqi numbers must be 07XXXXXXXXX (11 digits) or +964 7XXXXXXXXX
     * - explicitly international numbers (+...) must have 8..15 digits
     * Returns an Arabic error message, or null when valid.
     */
    fun phoneValidationError(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val norm = normalizeDigits(trimmed)
        val e164 = toE164(trimmed)
        if (e164.length !in 8..15) {
            return "رقم الهاتف غير صالح — أدخل رقماً عراقياً مثل 07701234567"
        }
        if (e164.startsWith("964")) {
            return if (isValidIraqiPhone(trimmed)) null
            else "الرقم العراقي يجب أن يبدأ بـ 07 ويتكوّن من 11 رقماً (مثال: 07701234567)"
        }
        // Foreign number must have been entered in international form (+ or 00).
        return if (norm.startsWith("+") || norm.startsWith("00")) null
        else "أدخل الرقم بصيغة دولية تبدأ بـ + أو بصيغة عراقية تبدأ بـ 07"
    }
}
