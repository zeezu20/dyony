package com.example.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate

/** Builds and opens the wa.me link in the user's WhatsApp (free, local, no permissions). */
object WhatsAppLauncher {

    fun buildVars(target: ReminderTarget, storeName: String): WhatsAppTemplateVars {
        val currency = when {
            target.balanceUsd > 0.0 && target.balanceIqd > 0.0 -> "USD/IQD"
            target.balanceIqd > 0.0 -> "IQD"
            else -> "USD"
        }
        val movementDate = target.lastMovementDate?.let { formatArabicDate(it) } ?: "—"
        return WhatsAppTemplateVars(
            name = target.party.name,
            balance = target.balanceText,
            currency = currency,
            store = storeName.ifBlank { WhatsAppHelper.DEFAULT_STORE_NAME },
            type = target.lastMovementType,
            amount = if (target.lastMovementDate != null) formatAmount(target.lastMovementAmount, target.lastMovementCurrency) else "—",
            date = movementDate,
            phone = PhoneUtils.toE164(target.party.phone)
        )
    }

    fun buildReminderMessage(target: ReminderTarget, storeName: String, template: String): String =
        WhatsAppHelper.fillTemplate(template, buildVars(target, storeName))

    /** Builds the link for a party from its debts/payments; null when the party owes nothing. */
    fun buildReminderLink(
        party: Party,
        partyDebts: List<Debt>,
        allPayments: List<Payment>,
        storeName: String,
        template: String
    ): String? {
        val target = ReminderPicker.pickTargets(listOf(party), partyDebts, allPayments).firstOrNull()
            ?: return null
        val message = buildReminderMessage(target, storeName, template)
        return WhatsAppHelper.buildWhatsAppLink(party.phone, message)
    }

    fun openUrl(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "تعذر فتح واتساب — تأكد من تثبيته", Toast.LENGTH_LONG).show()
            false
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر فتح واتساب", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Opens a WhatsApp reminder for the given party; shows a friendly toast and
     * returns false when the party has no outstanding balance or no usable number.
     */
    fun sendReminder(
        context: Context,
        party: Party,
        partyDebts: List<Debt>,
        allPayments: List<Payment>,
        storeName: String,
        template: String
    ): Boolean {
        val target = ReminderPicker.pickTargets(listOf(party), partyDebts, allPayments).firstOrNull()
        if (target == null) {
            Toast.makeText(context, "لا يوجد رصيد مستحق لهذا الشخص", Toast.LENGTH_SHORT).show()
            return false
        }
        if (!PhoneUtils.isValidIraqiPhone(party.phone) && PhoneUtils.toE164(party.phone).isEmpty()) {
            Toast.makeText(context, "أضف رقم هاتف صحيحاً للشخص أولاً", Toast.LENGTH_LONG).show()
            return false
        }
        val trimmedPhone = party.phone.trim()
        val digits = PhoneUtils.toE164(trimmedPhone)
        // wa.me needs a country code; fall back to the long international form without '+'.
        if (digits.isEmpty()) {
            Toast.makeText(context, "رقم الهاتف غير صالح", Toast.LENGTH_SHORT).show()
            return false
        }
        val message = buildReminderMessage(target, storeName, template)
        return openUrl(context, WhatsAppHelper.buildWaMeLink(digits, message))
    }
}
