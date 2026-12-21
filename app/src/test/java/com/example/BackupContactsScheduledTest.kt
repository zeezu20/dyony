package com.example

import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.utils.ContactImporter
import com.example.utils.ScheduledReminderPlanner
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class BackupContactsScheduledTest {

    private val day = TimeUnit.DAYS.toMillis(1)
    private val now = 1_800_000_000_000L

    @Test
    fun `contacts normalize dedupe iraqi numbers and skip existing phones`() {
        val normalized = ContactImporter.normalizeContacts(
            listOf(
                "علي" to "07701234567",
                "علي مكرر" to "+9647701234567",
                "سالم" to "07711112222",
                "" to "07733334444"
            )
        )
        assertEquals(2, normalized.size)
        assertEquals("+9647701234567", normalized.first { it.name == "علي" }.phone)
        val fresh = ContactImporter.filterNewContacts(normalized, setOf("+9647701234567"))
        assertEquals(1, fresh.size)
        assertEquals("سالم", fresh.single().name)
    }

    @Test
    fun `scheduled planner finds overdue and pre-due credit debts only`() {
        val parties = listOf(Party(id = 1, name = "أحمد"), Party(id = 2, name = "البائع"))
        val debts = listOf(
            Debt(id = 10, partyId = 1, type = "credit", amount = 100.0, date = now - 100 * day, currency = "USD"),
            Debt(id = 11, partyId = 1, type = "credit", amount = 50.0, date = now - 10 * day, reminderDate = now + TimeUnit.HOURS.toMillis(3), currency = "USD"),
            Debt(id = 12, partyId = 2, type = "debit", amount = 80.0, date = now - 200 * day, currency = "USD"),
            Debt(id = 13, partyId = 1, type = "credit", amount = 60.0, date = now - 120 * day, currency = "USD")
        )
        val payments = listOf(Payment(id = 20, debtId = 13, amount = 60.0))

        val overdue = ScheduledReminderPlanner.overdueDebts(debts, payments, parties, now)
        assertEquals(listOf(10), overdue.map { it.debtId })
        assertEquals("أحمد", overdue.single().partyName)

        val preDue = ScheduledReminderPlanner.preDueDebts(debts, payments, parties, now)
        assertEquals(listOf(11), preDue.map { it.debtId })
    }

    @Test
    fun `next trigger is today when before nine and tomorrow when after`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val morning = cal.timeInMillis
        val trigger = ScheduledReminderPlanner.nextTriggerAt(9, morning)
        assertTrue(trigger > morning)
        assertTrue(trigger - morning <= TimeUnit.HOURS.toMillis(1))

        cal.set(Calendar.HOUR_OF_DAY, 12)
        val noon = cal.timeInMillis
        val nextDay = ScheduledReminderPlanner.nextTriggerAt(9, noon)
        assertTrue(nextDay > noon)
        assertTrue(nextDay - noon <= TimeUnit.DAYS.toMillis(1))
    }
}
