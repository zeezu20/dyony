package com.example.utils

import com.example.data.Expense
import java.util.Calendar
import java.util.Locale

/** All expenses of one Gregorian month, sorted newest first. */
data class ExpenseMonthGroup(
    val monthIndex: Int,
    val monthName: String,
    val expenses: List<Expense>
) {
    val total: Double get() = expenses.sumOf { it.amount }
}

/** All months of one year, newest month first. */
data class ExpenseYearGroup(
    val year: Int,
    val months: List<ExpenseMonthGroup>
) {
    val total: Double get() = months.sumOf { it.total }
    val count: Int get() = months.sumOf { it.expenses.size }
}

/**
 * Groups expenses into a year → month hierarchy used by the Expenses screen.
 * Years and months are ordered newest first; expenses within a month too.
 */
fun groupExpensesByYearMonth(
    expenses: List<Expense>,
    monthNames: List<String>
): List<ExpenseYearGroup> {
    if (expenses.isEmpty()) return emptyList()

    val byYearMonth = linkedMapOf<Pair<Int, Int>, MutableList<Expense>>()
    for (expense in expenses.sortedByDescending { it.date }) {
        val cal = Calendar.getInstance(Locale.US).apply { timeInMillis = expense.date }
        val key = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
        byYearMonth.getOrPut(key) { mutableListOf() }.add(expense)
    }

    return byYearMonth.keys
        .groupBy { it.first }
        .toSortedMap(compareByDescending { it })
        .map { (year, keys) ->
            ExpenseYearGroup(
                year = year,
                months = keys.sortedByDescending { it.second }.map { (_, month) ->
                    ExpenseMonthGroup(
                        monthIndex = month,
                        monthName = monthNames[month],
                        expenses = byYearMonth[year to month]!!.toList()
                    )
                }
            )
        }
}
