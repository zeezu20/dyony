package com.example

import com.example.data.Debt
import com.example.data.Payment
import com.example.utils.AgingCalculator
import com.example.utils.CalculatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgingAndCalculatorTest {

    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun debt(id: Int, amount: Double, ageDays: Int, currency: String = "USD", type: String = "credit") =
        Debt(id = id, partyId = 1, type = type, amount = amount, currency = currency, date = now - ageDays * day)

    @Test
    fun `aging places outstanding credit debts into the four buckets`() {
        val debts = listOf(
            debt(1, 100.0, 5),      // 0-30
            debt(2, 200.0, 40),     // 31-60
            debt(3, 300.0, 75),     // 61-90
            debt(4, 400.0, 120)     // >90
        )
        val report = AgingCalculator.buildReport(debts, emptyList(), now)
        assertEquals(listOf("0–30", "31–60", "61–90", "أكثر من 90"), report.map { it.bucket.label })
        assertEquals(100.0, report[0].totalUsd, 0.0)
        assertEquals(200.0, report[1].totalUsd, 0.0)
        assertEquals(300.0, report[2].totalUsd, 0.0)
        assertEquals(400.0, report[3].totalUsd, 0.0)
        assertEquals(1, report[3].count)
    }

    @Test
    fun `aging subtracts payments and drops settled debts`() {
        val debts = listOf(debt(1, 100.0, 10), debt(2, 100.0, 10))
        val payments = listOf(
            Payment(id = 1, debtId = 1, amount = 40.0, date = now),
            Payment(id = 2, debtId = 2, amount = 100.0, date = now)
        )
        val report = AgingCalculator.buildReport(debts, payments, now)
        assertEquals(60.0, report[0].totalUsd, 0.0)
        assertEquals(1, report[0].count)
    }

    @Test
    fun `aging separates currencies and ignores debit debts`() {
        val debts = listOf(
            debt(1, 50000.0, 100, currency = "IQD"),
            debt(2, 999.0, 100, type = "debit")
        )
        val report = AgingCalculator.buildReport(debts, emptyList(), now)
        assertEquals(0.0, report[3].totalUsd, 0.0)
        assertEquals(50000.0, report[3].totalIqd, 0.0)
        assertEquals(1, report[3].count)
    }

    @Test
    fun `boundary days map to the expected bucket`() {
        assertEquals("0–30", AgingCalculator.bucketFor(0).label)
        assertEquals("0–30", AgingCalculator.bucketFor(30).label)
        assertEquals("31–60", AgingCalculator.bucketFor(31).label)
        assertEquals("31–60", AgingCalculator.bucketFor(60).label)
        assertEquals("61–90", AgingCalculator.bucketFor(61).label)
        assertEquals("61–90", AgingCalculator.bucketFor(90).label)
        assertEquals("أكثر من 90", AgingCalculator.bucketFor(91).label)
    }

    @Test
    fun `aging days never negative for future dates`() {
        assertEquals(0, AgingCalculator.daysSince(now + 5 * day, now))
    }

    // ---------- Calculator ----------

    @Test
    fun `calculator respects precedence and parentheses`() {
        assertEquals(14.0, CalculatorEngine.evaluate("2+3*4")!!, 0.0001)
        assertEquals(20.0, CalculatorEngine.evaluate("(2+3)*4")!!, 0.0001)
        assertEquals(10.0, CalculatorEngine.evaluate("20/2")!!, 0.0001)
        assertEquals(1.5, CalculatorEngine.evaluate("0.5+1")!!, 0.0001)
    }

    @Test
    fun `calculator supports subtraction percent and arabic digits`() {
        assertEquals(7.0, CalculatorEngine.evaluate("10-3")!!, 0.0001)
        assertEquals(50.0, CalculatorEngine.evaluate("200*25%")!!, 0.0001)
        assertEquals(30.0, CalculatorEngine.evaluate("٣٠")!!, 0.0001)
        assertEquals(-5.0, CalculatorEngine.evaluate("-5")!!, 0.0001)
    }

    @Test
    fun `calculator returns null for invalid expressions and division by zero`() {
        assertNull(CalculatorEngine.evaluate(""))
        assertNull(CalculatorEngine.evaluate("2+"))
        assertNull(CalculatorEngine.evaluate("2/0"))
        assertNull(CalculatorEngine.evaluate("2+*3"))
        assertNull(CalculatorEngine.evaluate("abc"))
    }

    @Test
    fun `calculator formats results without trailing zeros`() {
        assertEquals("14", CalculatorEngine.formatResult(14.0))
        assertEquals("1.5", CalculatorEngine.formatResult(1.5))
        assertTrue(CalculatorEngine.formatResult(1.0 / 3.0).startsWith("0.333"))
    }
}
