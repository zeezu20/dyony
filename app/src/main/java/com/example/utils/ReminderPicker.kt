package com.example.utils

import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount

/** A customer that currently owes us money (positive net credit balance). */
data class ReminderTarget(
    val party: Party,
    val balanceUsd: Double,
    val balanceIqd: Double,
    val oldestUnpaidDate: Long?,
    val oldestUnpaidCurrency: String?,
    val oldestUnpaidAmount: Double,
    val lastMovementType: String,
    val lastMovementAmount: Double,
    val lastMovementCurrency: String,
    val lastMovementDate: Long?
) {
    /** Human-readable positive balances (USD and/or IQD). */
    val balanceText: String
        get() = buildList {
            if (balanceUsd > 0.0) add(formatAmount(balanceUsd, "USD"))
            if (balanceIqd > 0.0) add(formatAmount(balanceIqd, "IQD"))
        }.joinToString(" + ")
}

/**
 * Pure selection logic for the bulk-reminders screen:
 * parties with net credit > 0, sorted by balance DESC then oldest unpaid credit debt ASC.
 */
object ReminderPicker {

    private const val USD_TO_IQD = 1500.0

    fun pickTargets(
        parties: List<Party>,
        debts: List<Debt>,
        payments: List<Payment>
    ): List<ReminderTarget> {
        val paymentsByDebt = payments.groupBy { it.debtId }
        val debtsByParty = debts.groupBy { it.partyId }

        val result = mutableListOf<ReminderTarget>()
        for (party in parties) {
            val partyDebts = debtsByParty[party.id].orEmpty()
            if (partyDebts.isEmpty()) continue

            var creditUsd = 0.0
            var creditIqd = 0.0
            var debitUsd = 0.0
            var debitIqd = 0.0
            var oldestUnpaidDate: Long? = null
            var oldestCurrency: String? = null
            var oldestAmount = 0.0

            var lastType = "—"
            var lastAmount = 0.0
            var lastCurrency = "USD"
            var lastDate: Long? = null

            fun considerMovement(date: Long, type: String, amount: Double, currency: String) {
                if (lastDate == null || date > lastDate!!) {
                    lastDate = date
                    lastType = type
                    lastAmount = amount
                    lastCurrency = currency
                }
            }

            for (d in partyDebts) {
                val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                val remaining = (d.amount - paid).coerceAtLeast(0.0)
                considerMovement(d.date, "دين", d.amount, d.currency)
                for (p in paymentsByDebt[d.id].orEmpty()) {
                    considerMovement(p.date, "دفعة", p.amount, d.currency)
                }

                if (remaining > 0.0) {
                    if (d.type == "credit") {
                        if (d.currency == "IQD") creditIqd += remaining else creditUsd += remaining
                        if (oldestUnpaidDate == null || d.date < oldestUnpaidDate!!) {
                            oldestUnpaidDate = d.date
                            oldestCurrency = d.currency
                            oldestAmount = remaining
                        }
                    } else {
                        if (d.currency == "IQD") debitIqd += remaining else debitUsd += remaining
                    }
                }
            }

            val netUsd = creditUsd - debitUsd
            val netIqd = creditIqd - debitIqd
            if (netUsd <= 0.0 && netIqd <= 0.0) continue

            result.add(
                ReminderTarget(
                    party = party,
                    balanceUsd = netUsd,
                    balanceIqd = netIqd,
                    oldestUnpaidDate = oldestUnpaidDate,
                    oldestUnpaidCurrency = oldestCurrency,
                    oldestUnpaidAmount = oldestAmount,
                    lastMovementType = lastType,
                    lastMovementAmount = lastAmount,
                    lastMovementCurrency = lastCurrency,
                    lastMovementDate = lastDate
                )
            )
        }

        return result.sortedWith(
            compareByDescending<ReminderTarget> { it.balanceUsd * USD_TO_IQD + it.balanceIqd }
                .thenBy { it.oldestUnpaidDate ?: Long.MAX_VALUE }
        )
    }
}
