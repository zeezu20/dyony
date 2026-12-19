package com.example.utils

import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class ReminderDebtInfo(
    val debtId: Int,
    val partyName: String,
    val remaining: Double,
    val currency: String,
    val ageDays: Long,
    val dueAt: Long?
)

/**
 * Pure planning logic for the local scheduled notifications:
 * - daily morning reminder for overdue credit debts (> 90 days old, still unpaid)
 * - pre-due reminder for credit debts whose reminder/due date is within 24 hours
 */
object ScheduledReminderPlanner {

    const val OVERDUE_DAYS = 90L
    val PRE_DUE_WINDOW_MS = TimeUnit.HOURS.toMillis(24)

    fun overdueDebts(
        debts: List<Debt>,
        payments: List<Payment>,
        parties: List<Party>,
        now: Long
    ): List<ReminderDebtInfo> {
        val partyNames = parties.associate { it.id to it.name }
        val paidByDebt = payments.groupBy { it.debtId }.mapValues { e -> e.value.sumOf { it.amount } }
        return debts
            .filter { !it.isDeleted && it.type == "credit" }
            .mapNotNull { d ->
                val remaining = (d.amount - (paidByDebt[d.id] ?: 0.0)).coerceAtLeast(0.0)
                val ageDays = ((now - d.date).coerceAtLeast(0L)) / TimeUnit.DAYS.toMillis(1)
                if (remaining <= 0.0 || ageDays < OVERDUE_DAYS) null
                else ReminderDebtInfo(
                    debtId = d.id,
                    partyName = partyNames[d.partyId] ?: "غير معروف",
                    remaining = remaining,
                    currency = d.currency,
                    ageDays = ageDays,
                    dueAt = d.reminderDate
                )
            }
            .sortedByDescending { it.ageDays }
    }

    fun preDueDebts(
        debts: List<Debt>,
        payments: List<Payment>,
        parties: List<Party>,
        now: Long
    ): List<ReminderDebtInfo> {
        val partyNames = parties.associate { it.id to it.name }
        val paidByDebt = payments.groupBy { it.debtId }.mapValues { e -> e.value.sumOf { it.amount } }
        return debts
            .filter { !it.isDeleted && it.type == "credit" }
            .mapNotNull { d ->
                val due = d.reminderDate ?: return@mapNotNull null
                val remaining = (d.amount - (paidByDebt[d.id] ?: 0.0)).coerceAtLeast(0.0)
                val ageDays = ((now - d.date).coerceAtLeast(0L)) / TimeUnit.DAYS.toMillis(1)
                if (remaining <= 0.0) return@mapNotNull null
                if (due <= now || due > now + PRE_DUE_WINDOW_MS) return@mapNotNull null
                ReminderDebtInfo(
                    debtId = d.id,
                    partyName = partyNames[d.partyId] ?: "غير معروف",
                    remaining = remaining,
                    currency = d.currency,
                    ageDays = ageDays,
                    dueAt = due
                )
            }
            .sortedBy { it.dueAt ?: Long.MAX_VALUE }
    }

    /** Next occurrence (epoch millis) of [hour]:00 local time strictly after [now]. */
    fun nextTriggerAt(hour: Int, now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= now) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
