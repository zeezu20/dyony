package com.example.utils

import java.net.URLEncoder

data class WhatsAppTemplateVars(
    val name: String,
    val balance: String,
    val currency: String,
    val store: String,
    val type: String,
    val amount: String,
    val date: String,
    val phone: String
)

/**
 * Builds free, local-only WhatsApp reminder links (`https://wa.me/<phone>?text=<text>`).
 * Nothing is sent from the app itself and no extra permission is required.
 */
object WhatsAppHelper {

    const val DEFAULT_TEMPLATE =
        "مرحباً {name}،\n" +
            "رصيدك المستحق لدى {store}: {balance}\n" +
            "آخر حركة: {type} بمبلغ {amount} بتاريخ {date}\n" +
            "يرجى السداد، شكراً."

    const val DEFAULT_STORE_NAME = "ديوني"

    /** Replaces every `{placeholder}` that has a known value; unknown placeholders stay as-is. */
    fun fillTemplate(template: String, vars: WhatsAppTemplateVars): String {
        val effective = if (template.isBlank()) DEFAULT_TEMPLATE else template
        return effective
            .replace("{name}", vars.name)
            .replace("{balance}", vars.balance)
            .replace("{currency}", vars.currency)
            .replace("{store}", vars.store)
            .replace("{type}", vars.type)
            .replace("{amount}", vars.amount)
            .replace("{date}", vars.date)
            .replace("{phone}", vars.phone)
    }

    /** Builds the wa.me URL with a URL-encoded message body. */
    fun buildWaMeLink(e164Phone: String, message: String): String {
        val digits = PhoneUtils.toE164(e164Phone).ifEmpty { e164Phone.filter { it.isDigit() } }
        val encoded = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
        return "https://wa.me/$digits?text=$encoded"
    }

    /** Returns null when the phone cannot be normalized into a dialable number. */
    fun buildWhatsAppLink(rawPhone: String, message: String): String? {
        val digits = PhoneUtils.toE164(rawPhone)
        if (digits.isEmpty()) return null
        return buildWaMeLink(digits, message)
    }
}
