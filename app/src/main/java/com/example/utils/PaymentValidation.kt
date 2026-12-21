package com.example.utils

/** Why a payment amount was rejected. */
enum class PaymentError { EMPTY, INVALID, NOT_POSITIVE, EXCEEDS_REMAINING }

data class PaymentValidation(val amount: Double?, val error: PaymentError?)

/** Normalizes Arabic-Indic digits and separators into a plain decimal string. */
private fun normalizeAmount(raw: String): String {
    val mapped = raw.map { ch ->
        when (ch) {
            in '٠'..'٩' -> ('0'.code + (ch - '٠')).toChar()
            '٫' -> '.'
            '٬', ',' -> '\u0000' // grouping separator, removed below
            else -> ch
        }
    }.filterNot { it.isWhitespace() || it == '\u0000' }
    return mapped.joinToString("")
}

/**
 * Parses a user-typed decimal amount. Accepts Arabic-Indic digits, the Arabic
 * decimal mark '٫' and grouping separators (',' / '٬' / spaces). Returns null
 * for blank, malformed or non-finite input.
 */
fun parseDecimalInput(raw: String): Double? {
    if (raw.isBlank()) return null
    val normalized = normalizeAmount(raw)
    if (normalized.isEmpty() || !normalized.matches(Regex("""\d+(\.\d+)?"""))) return null
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/**
 * Validates the payment field without ever throwing on malformed or very large input.
 * Kept free of Android/Compose dependencies so it is unit-testable on the JVM.
 */
fun validatePaymentInput(raw: String, remaining: Double): PaymentValidation {
    if (raw.isBlank()) return PaymentValidation(null, PaymentError.EMPTY)

    val normalized = normalizeAmount(raw)
    if (normalized.isEmpty() || !normalized.matches(Regex("""\d+(\.\d+)?"""))) {
        return PaymentValidation(null, PaymentError.INVALID)
    }

    val amount = normalized.toDoubleOrNull()
        ?: return PaymentValidation(null, PaymentError.INVALID)
    if (amount <= 0.0) return PaymentValidation(null, PaymentError.NOT_POSITIVE)
    if (!remaining.isFinite() || amount > remaining + 1e-9) {
        return PaymentValidation(null, PaymentError.EXCEEDS_REMAINING)
    }
    return PaymentValidation(amount, null)
}
