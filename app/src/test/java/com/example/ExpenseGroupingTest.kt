package com.example

import com.example.data.Expense
import com.example.utils.groupExpensesByYearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

/** Tests for the year → month → expenses structure shown on the Expenses screen. */
class ExpenseGroupingTest {

    private val months = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private fun date(year: Int, month: Int, day: Int = 1): Long =
        Calendar.getInstance(Locale.US).apply {
            clear()
            set(year, month, day, 12, 0, 0)
        }.timeInMillis

    @Test
    fun `groups expenses by year and month newest first with totals`() {
        val expenses = listOf(
            Expense(id = 1, amount = 10.0, date = date(2025, 5)),   // يونيو 2025
            Expense(id = 2, amount = 20.0, date = date(2026, 0)),   // يناير 2026
            Expense(id = 3, amount = 30.0, date = date(2026, 11)),  // ديسمبر 2026
            Expense(id = 4, amount = 5.0, date = date(2026, 11, 20)) // ديسمبر 2026 (أقدم)
        )

        val groups = groupExpensesByYearMonth(expenses, months)

        assertEquals(listOf(2026, 2025), groups.map { it.year })
        assertEquals(listOf(11, 0), groups[0].months.map { it.monthIndex })
        assertEquals(listOf("ديسمبر", "يناير"), groups[0].months.map { it.monthName })
        assertEquals(arrayListOf(4, 3), groups[0].months[0].expenses.map { it.id })
        assertEquals(35.0, groups[0].months[0].total, 0.0)
        assertEquals(55.0, groups[0].total, 0.0)
        assertEquals(1, groups[1].months.size)
        assertEquals(5, groups[1].months[0].monthIndex)
        assertEquals(10.0, groups[1].total, 0.0)
        assertEquals(4, groups.sumOf { it.count })
    }

    @Test
    fun `empty expenses produce no groups`() {
        assertTrue(groupExpensesByYearMonth(emptyList(), months).isEmpty())
    }
}
