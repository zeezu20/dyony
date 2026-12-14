package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Category
import com.example.data.Expense
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatIqd
import com.example.ui.theme.DiwaniRed
import com.example.utils.ExpenseMonthGroup
import com.example.utils.ExpenseYearGroup
import com.example.utils.groupExpensesByYearMonth
import java.util.Calendar

private val ArabicMonths = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

/** Rows of the expandable year → month → expenses tree. */
private sealed interface ExpenseTreeRow {
    data class Year(val group: ExpenseYearGroup, val expanded: Boolean) : ExpenseTreeRow
    data class Month(val year: Int, val group: ExpenseMonthGroup, val expanded: Boolean) : ExpenseTreeRow
    data class ExpenseCard(val expense: Expense) : ExpenseTreeRow
}

private fun currentYearAndMonth(): Pair<Int, Int> =
    Calendar.getInstance(java.util.Locale.US).let {
        it.get(Calendar.YEAR) to it.get(Calendar.MONTH)
    }

@Composable
fun ExpensesScreen(
    expenses: List<Expense>,
    categories: List<Category>,
    onAddExpense: (amount: Double, categoryId: Int?, note: String?, date: Long) -> Unit,
    onDeleteExpense: (Expense) -> Unit,
    onAddCategory: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var selectedCategoryId by remember { mutableStateOf<Int?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var expenseToDelete by remember { mutableStateOf<Expense?>(null) }

    // Current year/month start expanded so the user immediately sees where to add expenses.
    val (currentYear, currentMonth) = remember { currentYearAndMonth() }
    var expandedYears by remember { mutableStateOf(setOf(currentYear)) }
    var expandedMonths by remember { mutableStateOf(setOf(currentYear to currentMonth)) }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    val filteredExpenses = remember(expenses, selectedCategoryId) {
        expenses
            .filter { selectedCategoryId == null || it.categoryId == selectedCategoryId }
            .sortedByDescending { it.date }
    }

    // Sorted years → months → expenses, with totals for each level.
    val yearGroups = remember(filteredExpenses) {
        groupExpensesByYearMonth(filteredExpenses, ArabicMonths)
    }

    // Flatten only the expanded branches for the LazyColumn.
    val treeRows = remember(yearGroups, expandedYears, expandedMonths) {
        buildList {
            yearGroups.forEach { yearGroup ->
                val yearExpanded = yearGroup.year in expandedYears
                add(ExpenseTreeRow.Year(yearGroup, yearExpanded))
                if (yearExpanded) {
                    yearGroup.months.forEach { monthGroup ->
                        val monthKey = yearGroup.year to monthGroup.monthIndex
                        val monthExpanded = monthKey in expandedMonths
                        add(ExpenseTreeRow.Month(yearGroup.year, monthGroup, monthExpanded))
                        if (monthExpanded) {
                            monthGroup.expenses.forEach { add(ExpenseTreeRow.ExpenseCard(it)) }
                        }
                    }
                }
            }
        }
    }

    val expensesList = filteredExpenses
    val totalFiltered = remember(expensesList) { expensesList.sumOf { it.amount } }
    val selectedCategoryName = selectedCategoryId?.let { categoryMap[it]?.name }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "expense_summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (selectedCategoryName == null) "إجمالي المصاريف" else "إجمالي ($selectedCategoryName)",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatIqd(totalFiltered),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${expensesList.size} عملية مسجلة",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }

                        Button(
                            onClick = { showAddExpenseDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_expense_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة مصروف")
                        }
                    }
                }
            }

            item(key = "category_chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "all_cats") {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text("الكل") }
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                            },
                            label = { Text(cat.name) }
                        )
                    }
                    item(key = "add_cat_chip") {
                        AssistChip(
                            onClick = { showAddCategoryDialog = true },
                            label = { Text("+ تصنيف") },
                            modifier = Modifier.testTag("add_category_btn")
                        )
                    }
                }
            }

            if (expensesList.isEmpty()) {
                item(key = "empty_expenses") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "لا توجد مصاريف مسجلة",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "سجّل مصروفاتك اليومية لتنظيم ميزانيتك بجانب الديون",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Expandable tree: year → months → expenses inside the month.
                items(
                    count = treeRows.size,
                    key = { index -> "tree_row_$index" }
                ) { index ->
                    when (val row = treeRows[index]) {
                        is ExpenseTreeRow.Year -> {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("expense_year_${row.group.year}"),
                                onClick = {
                                    expandedYears = if (row.group.year in expandedYears) {
                                        expandedYears - row.group.year
                                    } else {
                                        expandedYears + row.group.year
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "سنة ${row.group.year}",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${row.group.count} مصروف • ${formatIqd(row.group.total)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (row.expanded) "طي السنة" else "فتح السنة",
                                        modifier = Modifier.rotate(if (row.expanded) 180f else 0f),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        is ExpenseTreeRow.Month -> {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp)
                                    .testTag("expense_month_${row.year}_${row.group.monthIndex}"),
                                onClick = {
                                    val key = row.year to row.group.monthIndex
                                    expandedMonths = if (key in expandedMonths) {
                                        expandedMonths - key
                                    } else {
                                        expandedMonths + key
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = row.group.monthName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "${row.group.expenses.size} مصروف • ${formatIqd(row.group.total)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (row.expanded) "طي الشهر" else "فتح الشهر",
                                        modifier = Modifier.rotate(if (row.expanded) 180f else 0f),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        is ExpenseTreeRow.ExpenseCard -> {
                            val exp = row.expense
                            val catName = categoryMap[exp.categoryId]?.name ?: "عام"
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 36.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = catName,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = formatArabicDate(exp.date),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!exp.note.isNullOrBlank()) {
                                            Text(
                                                text = exp.note,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = formatIqd(exp.amount),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = DiwaniRed
                                        )
                                        IconButton(
                                            onClick = { expenseToDelete = exp },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "حذف المصروف",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            categories = categories,
            defaultCategoryId = selectedCategoryId ?: categories.firstOrNull()?.id,
            onDismiss = { showAddExpenseDialog = false },
            onConfirm = { amount, catId, note, date ->
                onAddExpense(amount, catId, note, date)
                showAddExpenseDialog = false
            }
        )
    }

    if (showAddCategoryDialog) {
        var newCatName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text("إضافة تصنيف مصاريف", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    label = { Text("اسم التصنيف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_category_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCatName.isNotBlank()) {
                            onAddCategory(newCatName.trim())
                            showAddCategoryDialog = false
                        }
                    }
                ) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) { Text("إلغاء") }
            }
        )
    }

    expenseToDelete?.let { exp ->
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = { Text("حذف المصروف", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف هذا المصروف (${formatIqd(exp.amount)})؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpense(exp)
                        expenseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) { Text("حذف", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDelete = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun AddExpenseDialog(
    categories: List<Category>,
    defaultCategoryId: Int?,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, categoryId: Int?, note: String?, date: Long) -> Unit
) {
    val context = LocalContext.current
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedCategoryId by remember(defaultCategoryId) { mutableStateOf(defaultCategoryId) }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مصروف", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        showError = false
                    },
                    label = { Text("المبلغ *") },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("أدخل مبلغاً أكبر من صفر") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                if (categories.isNotEmpty()) {
                    Text("التصنيف", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                val picked = Calendar.getInstance().apply {
                                    set(year, month, day, 12, 0, 0)
                                }
                                dateMillis = picked.timeInMillis
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("التاريخ: ${formatArabicDate(dateMillis)}")
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_note_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = amountText.trim().toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        showError = true
                    } else {
                        onConfirm(parsed, selectedCategoryId, noteText.trim().takeIf { it.isNotEmpty() }, dateMillis)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_expense_btn")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("إلغاء")
            }
        }
    )
}
