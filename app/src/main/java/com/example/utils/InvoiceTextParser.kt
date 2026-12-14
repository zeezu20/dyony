package com.example.utils

import java.util.Locale

/**
 * Pure-Kotlin parser for Arabic / English receipts.
 *
 * It deliberately contains no Android dependencies so the extraction rules can be
 * unit tested on the JVM. The OCR engine only supplies raw text; every field
 * decision happens here.
 */
object InvoiceTextParser {

    data class ParsedInvoice(
        val customerName: String? = null,
        val paidAmount: Double? = null,
        val balanceDue: Double? = null,
        val totalAmountDue: Double? = null,
        val dateStr: String? = null,
        val monthStr: String? = null,
        val receiptNo: String? = null,
        val note: String? = null
    ) {
        fun isEmpty(): Boolean = customerName == null &&
            paidAmount == null &&
            balanceDue == null &&
            totalAmountDue == null &&
            dateStr == null &&
            receiptNo == null
    }

    private val DIACRITICS = Regex("[\u064B-\u065F\u0670\u0640\u06D6-\u06ED]")
    private val ARABIC_INDIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val EXTENDED_ARABIC_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    /** Number token: supports 50,000 / 50.000 / ٥٠٠٠٠ / 1,250.75. */
    private val NUMBER_REGEX = Regex(
        """\d{1,3}(?:[,\u066C\u066B.\u00A0 ]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?|\d+"""
    )

    private val DATE_REGEX = Regex("""(\d{1,4})\s*[/\-.\\]\s*(\d{1,2})\s*[/\-.\\]\s*(\d{1,4})""")

    private val NAME_ALIASES = listOf(
        "اسم العميل", "اسم المستلم", "اسم السادة", "اسم الجهة", "اسم الشخص",
        "السادة", "السيد", "العميل", "المستلم", "الجهة",
        "customer name", "customer", "client", "received from", "name"
    ).map { normalizeArabic(it) }

    private val PAID_ALIASES = listOf(
        "المبلغ المدفوع", "المدفوع", "الواصل", "الواصل منه", "المسدد", "المسدد منه",
        "دفعة", "الدفعة", "دفع", "سدد", "amount paid", "paid", "payment", "cash"
    ).map { normalizeArabic(it) }

    private val BALANCE_ALIASES = listOf(
        "المتبقي المستحق", "المبلغ المتبقي", "المتبقي", "الباقي", "الرصيد المستحق",
        "الرصيد", "الحساب الحالي", "المطلوب منه", "المطلوب", "المستحق", "balance due", "remaining", "balance"
    ).map { normalizeArabic(it) }

    private val TOTAL_ALIASES = listOf(
        "الإجمالي الكلي", "الاجمالي الكلي", "المجموع الكلي", "الإجمالي", "الاجمالي",
        "المجموع", "الحساب السابق", "المبلغ الكلي", "grand total", "total amount due",
        "total amount", "total"
    ).map { normalizeArabic(it) }

    private val DATE_ALIASES = listOf("التاريخ", "تاريخ", "date").map { normalizeArabic(it) }
    private val MONTH_ALIASES = listOf("الشهر", "شهر", "month").map { normalizeArabic(it) }
    private val RECEIPT_ALIASES = listOf(
        "رقم الوصل", "رقم السند", "رقم الفاتورة", "رقم الإيصال", "رقم الايصال",
        "وصل رقم", "سند رقم", "receipt no", "invoice no", "receipt number", "no."
    ).map { normalizeArabic(it) }
    private val NOTE_ALIASES = listOf("ملاحظات", "ملاحظة", "البيان", "بيان", "note", "notes").map { normalizeArabic(it) }

    private val MONTH_NAMES = listOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"
    )

    private val MONTH_NAMES_NORMALIZED = MONTH_NAMES.map { normalizeArabic(it) }

    /** Normalizes Arabic-Indic digits, separators and diacritics to a searchable form. */
    fun normalizeText(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                in ARABIC_INDIC_DIGITS -> '0' + ARABIC_INDIC_DIGITS.indexOf(ch)
                in EXTENDED_ARABIC_DIGITS -> '0' + EXTENDED_ARABIC_DIGITS.indexOf(ch)
                '\u066B' -> '.'
                '\u066C' -> ','
                '\u060C' -> ','
                '\u00A0' -> ' '
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString().replace("\r\n", "\n").replace('\r', '\n')
    }

    /** Normalizes Arabic letter variants for label matching (not for display). */
    fun normalizeArabic(input: String): String {
        var s = DIACRITICS.replace(input, "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ى', 'ي').replace('ئ', 'ي').replace('ؤ', 'و')
            .replace('ة', 'ه')
        return s
            .replace('\u200f', ' ')
            .replace('\u200e', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.ROOT)
    }

    fun parse(rawText: String): ParsedInvoice {
        val text = normalizeText(rawText)
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ParsedInvoice()

        val paid = findLabeledAmount(lines, PAID_ALIASES)
        val balance = findLabeledAmount(lines, BALANCE_ALIASES)
        val total = findLabeledAmount(lines, TOTAL_ALIASES)

        val (dateStr, dateMonth, dateYear) = findDate(lines)
        val receiptNo = findReceiptNumber(lines, dateStr)
        val note = findLabeledText(lines, NOTE_ALIASES)
        val customerName = findCustomerName(lines)

        val resolved = resolveAmounts(paid = paid, balance = balance, total = total)
        val monthStr = findLabeledText(lines, MONTH_ALIASES)?.trim()?.takeIf { it.isNotEmpty() }
            ?: monthFromDate(dateMonth, dateYear)

        return ParsedInvoice(
            customerName = customerName,
            paidAmount = resolved.paid,
            balanceDue = resolved.balance,
            totalAmountDue = resolved.total,
            dateStr = dateStr,
            monthStr = monthStr,
            receiptNo = receiptNo,
            note = note
        )
    }

    // ---------------------------------------------------------------- amounts

    private data class ResolvedAmounts(val paid: Double?, val balance: Double?, val total: Double?)

    /**
     * Fills the gaps between the three money fields the way a receipt is read:
     * paid + balance = total.
     */
    private fun resolveAmounts(paid: Double?, balance: Double?, total: Double?): ResolvedAmounts {
        var p = paid
        var b = balance
        var t = total

        if (t == null && p != null && b != null) t = p + b
        if (b == null && t != null) {
            b = if (p != null) (t - p).coerceAtLeast(0.0) else t
        }
        if (p == null && t != null && b != null && t >= b) p = t - b
        return ResolvedAmounts(p, b, t)
    }

    private fun findLabeledAmount(lines: List<String>, aliases: List<String>): Double? {
        for (index in lines.indices) {
            val line = normalizeArabic(lines[index])
            val alias = aliases.firstOrNull { line.contains(it) } ?: continue
            val after = line.substring(line.indexOf(alias) + alias.length)
            firstAmount(after)?.let { return it }
            // Value is usually on the next line in two-column receipts.
            lines.getOrNull(index + 1)?.let { next ->
                firstAmount(normalizeArabic(next))?.let { return it }
            }
        }
        return null
    }

    private fun firstAmount(text: String): Double? {
        val match = NUMBER_REGEX.find(text) ?: return null
        val value = amountFromToken(match.value) ?: return null
        val tail = text.substring(match.range.last + 1).take(12)
        val multiplier = when {
            Regex("""^\s*(?:ألف|الف|آلاف|الاف)(?:\s|$)""").containsMatchIn(tail) -> 1_000.0
            Regex("""^\s*(?:مليون|ملايين)(?:\s|$)""").containsMatchIn(tail) -> 1_000_000.0
            else -> 1.0
        }
        return (value * multiplier).takeIf { it > 0.0 }
    }

    fun amountFromToken(raw: String): Double? {
        val token = raw.trim()
            .replace(" ", "")
            .replace("\u00A0", "")
            .replace("\u066C", ",")
            .replace("\u066B", ".")
        if (token.isEmpty()) return null
        val hasDot = token.contains('.')
        val hasComma = token.contains(',')
        val normalized = when {
            hasDot && hasComma -> {
                if (token.lastIndexOf(',') > token.lastIndexOf('.')) {
                    token.replace(".", "").replace(',', '.')
                } else {
                    token.replace(",", "")
                }
            }
            hasComma -> {
                val parts = token.split(',')
                if (parts.size == 2 && parts[1].length == 3) parts.joinToString("") else token.replace(',', '.')
            }
            hasDot -> {
                val parts = token.split('.')
                if (parts.size > 2 || (parts.size == 2 && parts[1].length == 3)) parts.joinToString("") else token
            }
            else -> token
        }
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    // ------------------------------------------------------------------- date

    private data class DateParts(val formatted: String?, val month: Int?, val year: Int?)

    private fun findDate(lines: List<String>): DateParts {
        // Prefer a line that carries a date label, then any line with a date.
        val ordered = lines.sortedByDescending { line ->
            val n = normalizeArabic(line)
            if (DATE_ALIASES.any { n.contains(it) }) 2 else if (DATE_REGEX.containsMatchIn(n)) 1 else 0
        }
        for (line in ordered) {
            val normalized = normalizeArabic(line)
            val match = DATE_REGEX.find(normalized) ?: continue
            val parsed = toDate(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            if (parsed.formatted != null) return parsed
        }
        // Textual Arabic month ("تموز 2026").
        for (line in lines) {
            val normalized = normalizeArabic(line)
            val monthIndex = MONTH_NAMES_NORMALIZED.indexOfFirst { normalized.contains(it) }
            if (monthIndex >= 0) {
                val year = Regex("""(20\d{2})""").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
                val month = monthIndex + 1
                val day = Regex("""\b(\d{1,2})\b""").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
                val formatted = if (day != null && year != null) {
                    String.format(Locale.US, "%02d/%02d/%04d", day, month, year)
                } else null
                return DateParts(formatted, month, year)
            }
        }
        return DateParts(null, null, null)
    }

    private fun toDate(first: String, middle: String, last: String): DateParts {
        fun int(s: String) = s.toIntOrNull() ?: 0
        val a = int(first)
        val b = int(middle)
        val c = int(last)
        if (a == 0 || b == 0 || c == 0) return DateParts(null, null, null)

        val (day, month, year) = when {
            first.length == 4 -> Triple(c, b, a)
            last.length == 4 -> if (b !in 1..12 && a in 1..12) Triple(b, a, c) else Triple(a, b, c)
            else -> {
                // dd/mm/yy → 2000s. A value above 31 in the first slot means year-first.
                val fullYear = if (c < 100) 2000 + c else c
                Triple(a, b, fullYear)
            }
        }
        if (day !in 1..31 || month !in 1..12 || year !in 1900..2100) return DateParts(null, null, null)
        return DateParts(
            formatted = String.format(Locale.US, "%02d/%02d/%04d", day, month, year),
            month = month,
            year = year
        )
    }

    private fun monthFromDate(month: Int?, year: Int?): String? {
        if (month == null || year == null) return null
        val name = MONTH_NAMES.getOrNull(month - 1) ?: return null
        return "$name / ${String.format(Locale.US, "%02d", month)} / $year"
    }

    // --------------------------------------------------------------- receipt

    private fun findReceiptNumber(lines: List<String>, dateStr: String?): String? {
        val receiptPattern = Regex("""[A-Za-z]?[-/]?\d[\d/\-]{0,14}""")
        for (index in lines.indices) {
            val raw = lines[index]
            val line = normalizeArabic(raw)
            val alias = RECEIPT_ALIASES.firstOrNull { line.contains(it) } ?: continue
            val rawIndex = indexOfIgnoringDiacritics(raw, alias)
            val after = if (rawIndex >= 0) raw.substring(rawIndex + alias.length) else ""
            val candidate = receiptPattern.find(after)?.value
                ?: receiptPattern.find(lines.getOrNull(index + 1).orEmpty())?.value
            if (!candidate.isNullOrBlank() && candidate != dateStr) return candidate.trim()
        }
        return null
    }

    // ------------------------------------------------------------------ text

    private fun findLabeledText(lines: List<String>, aliases: List<String>): String? {
        for (line in lines) {
            val raw = line.trim()
            val normalized = normalizeArabic(raw)
            val alias = aliases.firstOrNull { normalized.contains(it) } ?: continue
            val rawIndex = indexOfIgnoringDiacritics(raw, alias)
            val after = if (rawIndex >= 0) raw.substring(rawIndex + alias.length) else ""
            val cleaned = cleanValue(after)
            if (cleaned.isNotBlank()) return cleaned
        }
        return null
    }

    private fun findCustomerName(lines: List<String>): String? {
        for (line in lines) {
            val normalized = normalizeArabic(line)
            val alias = NAME_ALIASES.firstOrNull { normalized.contains(it) } ?: continue
            // "الاسم" alone is too generic; only accept real label hits.
            val rawIndex = indexOfIgnoringDiacritics(line, alias)
            if (rawIndex < 0) continue
            val after = cleanValue(line.substring(rawIndex + alias.length))
            if (looksLikeName(after)) return after
        }
        return null
    }

    private fun looksLikeName(text: String): Boolean {
        if (text.length !in 2..60) return false
        if (text.count { it.isLetter() } < 2) return false
        if (looksLikeAmount(text)) return false
        val n = normalizeArabic(text)
        return !PAID_ALIASES.any { n.startsWith(it) } &&
            !BALANCE_ALIASES.any { n.startsWith(it) } &&
            !TOTAL_ALIASES.any { n.startsWith(it) }
    }

    private fun looksLikeAmount(text: String): Boolean {
        val n = normalizeArabic(text).replace(" ", "")
        return n.matches(Regex("""[\d.,/:\-]+"""))
    }

    private fun cleanValue(value: String): String {
        return value
            .replace(Regex("""^[\s:：\-–—|/•*#.]+"""), "")
            .replace(Regex("""[\s:：\-–—|•*]+$"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun indexOfIgnoringDiacritics(haystack: String, normalizedNeedle: String): Int {
        if (normalizedNeedle.isEmpty()) return -1
        val buffer = StringBuilder(haystack.length)
        val map = IntArray(haystack.length + 1)
        var lastWasSpace = false
        for (i in haystack.indices) {
            val ch = haystack[i]
            if (DIACRITICS.matches(ch.toString())) continue
            val isSpace = ch.isWhitespace()
            if (isSpace && lastWasSpace) continue
            lastWasSpace = isSpace
            map[buffer.length] = i
            val mapped = when (ch) {
                'أ', 'إ', 'آ' -> 'ا'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ة' -> 'ه'
                '\u200f', '\u200e' -> ' '
                else -> ch
            }
            buffer.append(mapped.lowercaseChar())
        }
        map[buffer.length] = haystack.length
        val idx = buffer.indexOf(normalizedNeedle)
        return if (idx >= 0) map[idx] else haystack.indexOf(normalizedNeedle, ignoreCase = true)
    }
}
