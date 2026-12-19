package com.example

import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.utils.PhoneUtils
import com.example.utils.ReminderPicker
import com.example.utils.WhatsAppHelper
import com.example.utils.WhatsAppTemplateVars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure logic tests for WhatsApp reminders, phone normalization and bulk reminder picking. */
class WhatsAppReminderTest {

    // ---------- Phone normalization ----------

    @Test
    fun `iraqi local mobile is normalized to E164`() {
        assertEquals("9647701234567", PhoneUtils.toE164("07701234567"))
        assertEquals("9647701234567", PhoneUtils.toE164("+964 770 123 4567"))
        assertEquals("9647701234567", PhoneUtils.toE164("00964-770-123-4567"))
        assertEquals("9647701234567", PhoneUtils.toE164("9647701234567"))
        assertEquals("971501234567", PhoneUtils.toE164("+971 50 123 4567"))
        assertEquals("447911123456", PhoneUtils.toE164("00447911123456"))
        assertEquals("+971501234567", PhoneUtils.toStoredPhone("+971 50 123 4567"))
        assertEquals("9647701234567", PhoneUtils.toE164("٧٧٠١٢٣٤٥٦٧"))
    }

    @Test
    fun `iraqi mobile validation accepts only 07 or +9647 forms`() {
        assertTrue(PhoneUtils.isValidIraqiPhone("07701234567"))
        assertTrue(PhoneUtils.isValidIraqiPhone("+9647701234567"))
        assertFalse(PhoneUtils.isValidIraqiPhone("0770123456"))
        assertFalse(PhoneUtils.isValidIraqiPhone("12345"))
        assertFalse(PhoneUtils.isValidIraqiPhone(""))
    }

    @Test
    fun `empty or non numeric phone yields blank E164`() {
        assertEquals("", PhoneUtils.toE164(""))
        assertEquals("", PhoneUtils.toE164("abc"))
    }

    // ---------- Template ----------

    private val vars = WhatsAppTemplateVars(
        name = "أحمد",
        balance = "150.00 $",
        currency = "USD",
        store = "متجر النور",
        type = "دين",
        amount = "200.00 $",
        date = "01-12-2026",
        phone = "9647701234567"
    )

    @Test
    fun `template fills all supported placeholders`() {
        val template = "مرحباً {name}، رصيدك لدى {store}: {balance} {currency} — آخر حركة: {type} {amount} بتاريخ {date} ({phone})"
        val out = WhatsAppHelper.fillTemplate(template, vars)
        assertTrue(out.contains("أحمد"))
        assertTrue(out.contains("متجر النور"))
        assertTrue(out.contains("150.00 $"))
        assertTrue(out.contains("USD"))
        assertTrue(out.contains("دين"))
        assertTrue(out.contains("200.00 $"))
        assertTrue(out.contains("01-12-2026"))
        assertTrue(out.contains("9647701234567"))
        assertFalse(out.contains("{"))
    }

    @Test
    fun `unknown placeholders are left untouched and default template is usable`() {
        assertEquals("x {unknown}", WhatsAppHelper.fillTemplate("x {unknown}", vars))
        val def = WhatsAppHelper.fillTemplate(WhatsAppHelper.DEFAULT_TEMPLATE, vars)
        assertTrue(def.contains("أحمد"))
        assertTrue(def.contains("150.00 $"))
        assertFalse(def.contains("{"))
    }

    @Test
    fun `wa me link encodes message and strips plus sign`() {
        val link = WhatsAppHelper.buildWaMeLink("+9647701234567", "مرحباً أحمد\nالرصيد: 10 $")
        assertTrue(link.startsWith("https://wa.me/9647701234567?text="))
        assertFalse(link.contains("+964"))
        assertFalse(link.contains(" "))
        assertTrue(link.contains("%D9%85%D8%B1%D8%AD%D8%A8%D8%A7"))
    }

    @Test
    fun `whatsapp link is null when phone cannot be normalized`() {
        assertNull(WhatsAppHelper.buildWhatsAppLink("", "hi"))
        assertEquals(
            "https://wa.me/9647701234567?text=hi",
            WhatsAppHelper.buildWhatsAppLink("07701234567", "hi")
        )
    }

    // ---------- Reminder picker ----------

    private fun party(id: Int, name: String, phone: String = "0770123456$id") =
        Party(id = id, name = name, phone = phone)

    @Test
    fun `picker keeps only parties with positive net credit balance and sorts by balance desc`() {
        val parties = listOf(
            party(1, "أ"), // 100 credit → owed 100
            party(2, "ب"), // 300 credit → owed 300
            party(3, "ج"), // 50 credit and 80 debit → net negative → excluded
            party(4, "د")  // no debts → excluded
        )
        val debts = listOf(
            Debt(id = 1, partyId = 1, type = "credit", amount = 100.0, currency = "USD", date = 1_000),
            Debt(id = 2, partyId = 2, type = "credit", amount = 300.0, currency = "USD", date = 2_000),
            Debt(id = 3, partyId = 3, type = "credit", amount = 50.0, currency = "USD", date = 3_000),
            Debt(id = 4, partyId = 3, type = "debit", amount = 80.0, currency = "USD", date = 3_500)
        )
        val targets = ReminderPicker.pickTargets(parties, debts, emptyList())
        assertEquals(listOf(2, 1), targets.map { it.party.id })
        assertEquals(300.0, targets[0].balanceUsd, 0.0)
        assertEquals(100.0, targets[1].balanceUsd, 0.0)
        assertTrue(targets[0].balanceText.contains("300"))
    }

    @Test
    fun `picker tie breaks by oldest unpaid credit debt`() {
        val parties = listOf(party(1, "أ"), party(2, "ب"))
        val debts = listOf(
            Debt(id = 1, partyId = 1, type = "credit", amount = 100.0, currency = "USD", date = 5_000),
            Debt(id = 2, partyId = 2, type = "credit", amount = 100.0, currency = "USD", date = 1_000)
        )
        val targets = ReminderPicker.pickTargets(parties, debts, emptyList())
        assertEquals(listOf(2, 1), targets.map { it.party.id })
        assertEquals(1_000L, targets[0].oldestUnpaidDate)
    }

    @Test
    fun `picker subtracts payments and drops fully paid parties`() {
        val parties = listOf(party(1, "أ"), party(2, "ب"))
        val debts = listOf(
            Debt(id = 1, partyId = 1, type = "credit", amount = 100.0, currency = "USD", date = 1_000),
            Debt(id = 2, partyId = 2, type = "credit", amount = 100.0, currency = "USD", date = 1_000)
        )
        val payments = listOf(
            Payment(id = 1, debtId = 1, amount = 100.0, date = 2_000),
            Payment(id = 2, debtId = 2, amount = 40.0, date = 2_000)
        )
        val targets = ReminderPicker.pickTargets(parties, debts, payments)
        assertEquals(listOf(2), targets.map { it.party.id })
        assertEquals(60.0, targets[0].balanceUsd, 0.0)
    }

    @Test
    fun `picker sums both currencies and tracks last movement`() {
        val parties = listOf(party(1, "أ"))
        val debts = listOf(
            Debt(id = 1, partyId = 1, type = "credit", amount = 100.0, currency = "USD", date = 1_000),
            Debt(id = 2, partyId = 1, type = "credit", amount = 50000.0, currency = "IQD", date = 3_000)
        )
        val payments = listOf(Payment(id = 1, debtId = 1, amount = 25.0, date = 9_000))
        val targets = ReminderPicker.pickTargets(parties, debts, payments)
        assertEquals(1, targets.size)
        val t = targets[0]
        assertEquals(75.0, t.balanceUsd, 0.0)
        assertEquals(50000.0, t.balanceIqd, 0.0)
        assertEquals("دفعة", t.lastMovementType)
        assertEquals(25.0, t.lastMovementAmount, 0.0)
        assertEquals(9_000L, t.lastMovementDate)
        assertTrue(t.balanceText.contains("75"))
        assertTrue(t.balanceText.contains("50"))
    }

    @Test
    fun `debit-only party is never reminded`() {
        val parties = listOf(party(1, "أ"))
        val debts = listOf(
            Debt(id = 1, partyId = 1, type = "debit", amount = 500.0, currency = "USD", date = 1_000)
        )
        assertTrue(ReminderPicker.pickTargets(parties, debts, emptyList()).isEmpty())
    }
}
