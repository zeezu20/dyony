package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.utils.ExpenseMonthGroup
import com.example.utils.ExpenseYearGroup
import com.example.utils.AppLanguage
import com.example.utils.parseDecimalInput
import com.example.utils.LocalAppLanguage
import com.example.utils.groupExpensesByYearMonth
import com.example.utils.tr
import java.util.Calendar

private val ArabicMonths = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

private val EnglishMonths = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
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

    val isArabic = LocalAppLanguage.current == AppLanguage.AR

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
    val monthNames = if (isArabic) ArabicMonths else EnglishMonths
    val yearGroups = remember(filteredExpenses, monthNames) {
        groupExpensesByYearMonth(filteredExpenses, monthNames)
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
                .widthIn(max = DiwaniSizes.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            item(key = "expense_summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DiwaniSpacing.xl),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                            Text(
                                text = if (selectedCategoryName == null) tr("إجمالي المصاريف", "Total expenses") else tr("إجمالي ($selectedCategoryName)", "Total ($selectedCategoryName)"),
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
                                text = tr("${expensesList.size} عملية مسجلة", "${expensesList.size} recorded transactions"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }

                        Button(
                            onClick = { showAddExpenseDialog = true },
                            modifier = Modifier
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("add_expense_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text(tr("إضافة مصروف", "Add expense"))
                        }
                    }
                }
            }

            item(key = "category_chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "all_cats") {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text(tr("الكل", "All")) }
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
                            label = { Text(tr("+ تصنيف", "+ category")) },
                            modifier = Modifier.testTag("add_category_btn")
                        )
                    }
                }
            }

            if (expensesList.isEmpty()) {
                item(key = "empty_expenses") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DiwaniSpacing.xxxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = tr("لا توجد مصاريف مسجلة", "No expenses recorded"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = tr("سجّل مصروفاتك اليومية لتنظيم ميزانيتك بجانب الديون", "Record daily expenses to organize your budget alongside debts"),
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
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(DiwaniSpacing.lg),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                                        Text(
                                            text = tr("سنة ${row.group.year}", "Year ${row.group.year}"),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = tr("${row.group.count} مصروف • ${formatIqd(row.group.total)}", "${row.group.count} expenses • ${formatIqd(row.group.total)}"),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (row.expanded) tr("طي السنة", "Collapse year") else tr("فتح السنة", "Expand year"),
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
                                    .padding(start = DiwaniSpacing.xl)
                                    .testTag("expense_month_${row.year}_${row.group.monthIndex}"),
                                onClick = {
                                    val key = row.year to row.group.monthIndex
                                    expandedMonths = if (key in expandedMonths) {
                                        expandedMonths - key
                                    } else {
                                        expandedMonths + key
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(DiwaniSpacing.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                                        Text(
                                            text = row.group.monthName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = tr("${row.group.expenses.size} مصروف • ${formatIqd(row.group.total)}", "${row.group.expenses.size} expenses • ${formatIqd(row.group.total)}"),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (row.expanded) tr("طي الشهر", "Collapse month") else tr("فتح الشهر", "Expand month"),
                                        modifier = Modifier.rotate(if (row.expanded) 180f else 0f),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        is ExpenseTreeRow.ExpenseCard -> {
                            val exp = row.expense
                            val catName = categoryMap[exp.categoryId]?.name ?: tr("عام", "General")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = DiwaniSpacing.xxxl),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(DiwaniSpacing.lg),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = catName,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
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
                                            modifier = Modifier.size(DiwaniSizes.touchTarget)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = tr("حذف المصروف", "Delete expense"),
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

            item(key = "bottom_spacer") { Spacer(Modifier.height(DiwaniSpacing.lg)) }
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
            title = { Text(tr("إضافة تصنيف مصاريف", "Add expense category"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    label = { Text(tr("اسم التصنيف", "Category name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_category_input"),
                    shape = MaterialTheme.shapes.small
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
                ) { Text(tr("حفظ", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }

    expenseToDelete?.let { exp ->
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = { Text(tr("حذف المصروف", "Delete expense"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("هل تريد حذف هذا المصروف (${formatIqd(exp.amount)})؟", "Delete this expense (${formatIqd(exp.amount)})?")) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpense(exp)
                        expenseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) { Text(tr("حذف", "Delete"), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDelete = null }) { Text(tr("إلغاء", "Cancel")) }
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
        title = { Text(tr("إضافة مصروف", "Add expense"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        showError = false
                    },
                    label = { Text(tr("المبلغ *", "Amount *")) },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(tr("أدخل مبلغاً أكبر من صفر", "Enter an amount greater than zero")) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input"),
                    shape = MaterialTheme.shapes.small
                )

                if (categories.isNotEmpty()) {
                    Text(tr("التصنيف", "Category"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = DiwaniSizes.touchTarget)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(DiwaniSpacing.sm))
                    Text(tr("التاريخ: ${formatArabicDate(dateMillis)}", "Date: ${formatArabicDate(dateMillis)}"))
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(tr("ملاحظة (اختياري)", "Note (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_note_input"),
                    shape = MaterialTheme.shapes.small
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = parseDecimalInput(amountText)
                    if (parsed == null || parsed <= 0.0) {
                        showError = true
                    } else {
                        onConfirm(parsed, selectedCategoryId, noteText.trim().takeIf { it.isNotEmpty() }, dateMillis)
                    }
                },
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget).testTag("save_expense_btn")
            ) {
                Text(tr("حفظ", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                Text(tr("إلغاء", "Cancel"))
            }
        }
    )
}
