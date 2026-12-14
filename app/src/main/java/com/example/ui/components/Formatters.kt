package com.example.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

val arabicLocale: Locale = Locale.forLanguageTag("ar")

fun formatUsd(amount: Double, withPlusSign: Boolean = false): String {
    val prefix = if (withPlusSign && amount > 0) "+" else if (amount < 0) "-" else ""
    return prefix + String.format(Locale.US, "$%,.2f", kotlin.math.abs(amount))
}

fun formatIqd(amount: Double, withPlusSign: Boolean = false): String {
    val prefix = if (withPlusSign && amount > 0) "+" else if (amount < 0) "-" else ""
    return prefix + String.format(Locale.US, "%,.0f د.ع", kotlin.math.abs(amount))
}

fun formatAmount(amount: Double, currency: String, withPlusSign: Boolean = false): String {
    return if (currency == "IQD") formatIqd(amount, withPlusSign) else formatUsd(amount, withPlusSign)
}

fun formatArabicDate(timestampMs: Long, pattern: String = "dd-MM-yyyy"): String {
    return SimpleDateFormat(pattern, Locale.US).format(Date(timestampMs))
}

fun formatFullArabicTimestamp(timestampMs: Long): String {
    return SimpleDateFormat("EEEE dd MMMM yyyy • hh:mm a", arabicLocale).format(Date(timestampMs))
}

fun formatRelativeDaysArabic(timestampMs: Long): String {
    val diffDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - timestampMs).coerceAtLeast(0L))
    return when {
        diffDays == 0L -> "اليوم"
        diffDays == 1L -> "منذ يوم واحد"
        diffDays == 2L -> "منذ يومين"
        diffDays in 3..10 -> "منذ $diffDays أيام"
        else -> "منذ $diffDays يوماً"
    }
}
