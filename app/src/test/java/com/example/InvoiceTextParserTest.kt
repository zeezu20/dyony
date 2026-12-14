package com.example

import com.example.utils.InvoiceTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceTextParserTest {

    @Test
    fun `parses a fully labelled Arabic receipt`() {
        val text = """
            فاتورة مبيعات
            السادة / شركة النور للتجارة
            رقم الوصل: 12907
            التاريخ: 29/07/2026
            المدفوع: 50,000
            المتبقي المستحق: 12,000
            الإجمالي الكلي: 62,000
            ملاحظات: دفعة أولى
        """.trimIndent()

        val parsed = InvoiceTextParser.parse(text)

        assertEquals("شركة النور للتجارة", parsed.customerName)
        assertEquals(50_000.0, parsed.paidAmount ?: 0.0, 0.01)
        assertEquals(12_000.0, parsed.balanceDue ?: 0.0, 0.01)
        assertEquals(62_000.0, parsed.totalAmountDue ?: 0.0, 0.01)
        assertEquals("29/07/2026", parsed.dateStr)
        assertEquals("تموز / 07 / 2026", parsed.monthStr)
        assertEquals("12907", parsed.receiptNo)
        assertTrue(parsed.note?.contains("دفعة أولى") == true)
    }

    @Test
    fun `normalizes Arabic-Indic digits and separators`() {
        val text = """
            اسم العميل: أحمد عبد الله
            التاريخ: ٢٩/٠٧/٢٠٢٦
            المدفوع: ٥٠٬٠٠٠
            المتبقي: ١٢٬٥٠٠
        """.trimIndent()

        val parsed = InvoiceTextParser.parse(text)

        assertEquals("أحمد عبد الله", parsed.customerName)
        assertEquals(50_000.0, parsed.paidAmount ?: 0.0, 0.01)
        assertEquals(12_500.0, parsed.balanceDue ?: 0.0, 0.01)
        assertEquals("29/07/2026", parsed.dateStr)
    }

    @Test
    fun `understands thousand-word multipliers`() {
        val text = """
            السيد علي حسن
            دفع 25 الف دينار
            المطلوب 50 الف دينار
        """.trimIndent()

        val parsed = InvoiceTextParser.parse(text)

        assertEquals(25_000.0, parsed.paidAmount ?: 0.0, 0.01)
        assertEquals(50_000.0, parsed.balanceDue ?: 0.0, 0.01)
        assertEquals(75_000.0, parsed.totalAmountDue ?: 0.0, 0.01)
    }

    @Test
    fun `derives the remaining balance from total and paid`() {
        val text = """
            اسم العميل: مؤسسة الرافدين
            المدفوع: 40,000
            الإجمالي: 100,000
        """.trimIndent()

        val parsed = InvoiceTextParser.parse(text)

        assertEquals(40_000.0, parsed.paidAmount ?: 0.0, 0.01)
        assertEquals(60_000.0, parsed.balanceDue ?: 0.0, 0.01)
        assertEquals(100_000.0, parsed.totalAmountDue ?: 0.0, 0.01)
    }

    @Test
    fun `parses English receipts`() {
        val text = """
            INVOICE
            Customer Name: Al Noor Trading
            Receipt No: A-5541
            Date: 2026-07-29
            Amount Paid: 1,250.75
            Balance Due: 500.25
            Total: 1,751.00
        """.trimIndent()

        val parsed = InvoiceTextParser.parse(text)

        assertEquals("Al Noor Trading", parsed.customerName)
        assertEquals("A-5541", parsed.receiptNo)
        assertEquals("29/07/2026", parsed.dateStr)
        assertEquals(1_250.75, parsed.paidAmount ?: 0.0, 0.01)
        assertEquals(500.25, parsed.balanceDue ?: 0.0, 0.01)
        assertEquals(1_751.0, parsed.totalAmountDue ?: 0.0, 0.01)
    }

    @Test
    fun `returns empty result for text without invoice fields`() {
        val parsed = InvoiceTextParser.parse("hello world")
        assertNull(parsed.customerName)
        assertNull(parsed.paidAmount)
        assertNull(parsed.balanceDue)
        assertNull(parsed.totalAmountDue)
    }
}
