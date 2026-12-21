package com.example.ui.components

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.Debt
import com.example.data.Party
import com.example.ui.MainViewModel
import com.example.ui.theme.*
import com.example.utils.PhoneUtils
import com.example.utils.parseDecimalInput
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import java.util.Calendar

@Composable
fun AddPartyDialog(
    initialParty: Party? = null,
    onImportContacts: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, currency: String, partyType: String) -> Unit
) {
    var name by remember(initialParty) { mutableStateOf(initialParty?.name ?: "") }
    var phone by remember(initialParty) { mutableStateOf(initialParty?.phone ?: "") }
    var currency by remember(initialParty) { mutableStateOf(initialParty?.preferredCurrency ?: "USD") }
    var partyType by remember(initialParty) {
        mutableStateOf(if (initialParty?.partyType == "supplier") "supplier" else "customer")
    }
    var nameError by remember { mutableStateOf(false) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (initialParty == null) tr("إضافة شخص / جهة جديدة", "Add new person / party") else tr("تعديل بيانات الشخص", "Edit person details"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(tr("الاسم الكامل *", "Full name *")) },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(tr("يرجى إدخال اسم الشخص أو الجهة", "Please enter the person or party name")) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_name_input"),
                    shape = MaterialTheme.shapes.small
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        phoneError = null
                    },
                    label = { Text(tr("رقم الهاتف (للتذكير عبر واتساب)", "Phone number (for WhatsApp reminders)")) },
                    placeholder = { Text(tr("مثال: 07701234567 أو +9647701234567", "e.g. 07701234567 or +9647701234567")) },
                    isError = phoneError != null,
                    supportingText = {
                        Text(
                            phoneError ?: tr("يُحوَّل تلقائياً للصيغة الدولية E.164 (+964...) عند الحفظ", "Auto-converts to E.164 (+964...) on save")
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_phone_input"),
                    shape = MaterialTheme.shapes.small
                )

                if (onImportContacts != null) {
                    OutlinedButton(
                        onClick = onImportContacts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("import_contacts_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Contacts,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("استيراد من جهات الاتصال", "Import from contacts"))
                    }
                }

                Text(
                    text = tr("نوع الطرف", "Party type"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    FilterChip(
                        selected = partyType == "customer",
                        onClick = { partyType = "customer" },
                        label = { Text(tr("عميل (لنا)", "Customer (to us)")) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(DiwaniTeal)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("party_type_customer_btn")
                    )
                    FilterChip(
                        selected = partyType == "supplier",
                        onClick = { partyType = "supplier" },
                        label = { Text(tr("مورد (علينا)", "Supplier (by us)")) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(DiwaniRed)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("party_type_supplier_btn")
                    )
                }

                Text(
                    text = tr("العملة الافتراضية", "Default currency"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    FilterChip(
                        selected = currency == "USD",
                        onClick = { currency = "USD" },
                        label = { Text(tr("دولار ($)", "US Dollar ($)")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("cur_usd_btn")
                    )
                    FilterChip(
                        selected = currency == "IQD",
                        onClick = { currency = "IQD" },
                        label = { Text(tr("دينار عراقي (د.ع)", "Iraqi Dinar (IQD)")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("cur_iqd_btn")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val validationError = PhoneUtils.phoneValidationError(phone)
                    nameError = trimmed.isEmpty()
                    phoneError = validationError
                    if (!nameError && validationError == null) {
                        onConfirm(trimmed, phone.trim(), currency, partyType)
                    }
                },
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("save_party_btn")
            ) {
                Text(tr("حفظ", "Save"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text(tr("إلغاء", "Cancel"))
            }
        }
    )
}

@Composable
fun AddDebtDialog(
    parties: List<Party>,
    preselectedPartyId: Int? = null,
    initialDebt: Debt? = null,
    defaultExchangeRate: Double = 1500.0,
    initialVoiceResult: MainViewModel.ParsedVoiceResult? = null,
    noFridayReminders: Boolean = false,
    onDismiss: () -> Unit,
    onAddDebt: (
        partyId: Int,
        type: String,
        amount: Double,
        currency: String,
        note: String?,
        collateral: String?,
        collateralType: String?,
        exchangeRate: Double?,
        reminderDate: Long?,
        customDate: Long?,
        partyName: String,
        attachmentPath: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val isArabic = LocalAppLanguage.current == AppLanguage.AR
    val isEditing = initialDebt != null

    val initialParty = remember(parties, preselectedPartyId, initialDebt, initialVoiceResult) {
        when {
            initialDebt != null -> parties.find { it.id == initialDebt.partyId }
            preselectedPartyId != null -> parties.find { it.id == preselectedPartyId }
            initialVoiceResult?.partyName != null -> parties.find {
                it.name.contains(initialVoiceResult.partyName, ignoreCase = true)
            } ?: parties.firstOrNull()
            else -> parties.firstOrNull()
        }
    }

    var selectedPartyId by remember(initialParty, initialDebt) {
        mutableStateOf(initialDebt?.partyId ?: initialParty?.id)
    }
    var partyDropdownExpanded by remember { mutableStateOf(false) }

    var debtType by remember(initialDebt, initialVoiceResult) {
        mutableStateOf(initialDebt?.type ?: initialVoiceResult?.type ?: "credit")
    }
    var amountText by remember(initialDebt, initialVoiceResult) {
        val preAmount = initialDebt?.amount ?: initialVoiceResult?.amount
        mutableStateOf(
            preAmount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var currency by remember(initialDebt, initialParty, initialVoiceResult) {
        mutableStateOf(
            initialDebt?.currency ?: initialVoiceResult?.currency ?: initialParty?.preferredCurrency ?: "USD"
        )
    }
    var exchangeRateText by remember(initialDebt, defaultExchangeRate) {
        val rate = initialDebt?.originalExchangeRate ?: defaultExchangeRate
        mutableStateOf(rate.toLong().toString())
    }
    var noteText by remember(initialDebt) { mutableStateOf(initialDebt?.note ?: "") }
    var collateralText by remember(initialDebt) { mutableStateOf(initialDebt?.collateral ?: "") }
    var collateralType by remember(initialDebt) { mutableStateOf(initialDebt?.collateralType ?: "other") }
    var debtDateMillis by remember(initialDebt) { mutableStateOf(initialDebt?.date ?: System.currentTimeMillis()) }
    var reminderDateMillis by remember(initialDebt) { mutableStateOf<Long?>(initialDebt?.reminderDate) }
    var attachmentPath by remember(initialDebt) { mutableStateOf(initialDebt?.attachmentPath) }
    var showCalculator by remember { mutableStateOf(false) }

    var showAmountError by remember { mutableStateOf(false) }
    var showPartyError by remember { mutableStateOf(false) }

    val openDatePicker = { currentMillis: Long, onSelected: (Long) -> Unit ->
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 12, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onSelected(picked.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val openReminderPicker = {
        val base = reminderDateMillis ?: (System.currentTimeMillis() + 86_400_000L)
        val cal = Calendar.getInstance().apply { timeInMillis = base }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 9, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                reminderDateMillis = picked.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openReminderPicker()
        } else {
            Toast.makeText(
                context,
                if (isArabic) "يرجى منح إذن الإشعارات لتفعيل تنبيهات مواعيد السداد" else "Please grant notification permission to enable due-date alerts",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val selectedParty = parties.find { it.id == selectedPartyId }
    val isFridayReminder = remember(reminderDateMillis, noFridayReminders) {
        val rem = reminderDateMillis ?: return@remember false
        if (!noFridayReminders) return@remember false
        Calendar.getInstance().apply { timeInMillis = rem }.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (isEditing) tr("تعديل بيانات الدين", "Edit debt details") else tr("إضافة دين جديد", "Add new debt"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                // Party selector
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedParty?.name ?: tr("اختر الشخص...", "Select person..."),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(tr("الشخص / الجهة *", "Person / party *")) },
                        isError = showPartyError,
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = tr("اختر الشخص", "Select person")
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = preselectedPartyId == null && !isEditing) {
                                partyDropdownExpanded = true
                            }
                            .testTag("contact_picker_trigger"),
                        enabled = false,
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = if (showPartyError) DiwaniRed else MaterialTheme.colorScheme.outline,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = MaterialTheme.shapes.small
                    )

                    if (preselectedPartyId == null && !isEditing) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { partyDropdownExpanded = true }
                        )
                    }

                    DropdownMenu(
                        expanded = partyDropdownExpanded,
                        onDismissRequest = { partyDropdownExpanded = false }
                    ) {
                        if (parties.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text(tr("لا يوجد أشخاص مضافون بعد", "No people added yet")) },
                                onClick = { partyDropdownExpanded = false }
                            )
                        } else {
                            parties.forEach { party ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${party.name} (${party.preferredCurrency})")
                                    },
                                    onClick = {
                                        selectedPartyId = party.id
                                        currency = party.preferredCurrency
                                        showPartyError = false
                                        partyDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Debt Type selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    FilterChip(
                        selected = debtType == "credit",
                        onClick = { debtType = "credit" },
                        label = { Text(tr("إعطاء الدين (لنا)", "Loan given (to us)")) },
                        leadingIcon = if (debtType == "credit") {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DiwaniTeal.copy(alpha = 0.16f),
                            selectedLabelColor = DiwaniTeal,
                            selectedLeadingIconColor = DiwaniTeal
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("type_credit_btn")
                    )

                    FilterChip(
                        selected = debtType == "debit",
                        onClick = { debtType = "debit" },
                        label = { Text(tr("علينا (استلفت)", "We borrowed (by us)")) },
                        leadingIcon = if (debtType == "debit") {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DiwaniRed.copy(alpha = 0.16f),
                            selectedLabelColor = DiwaniRed,
                            selectedLeadingIconColor = DiwaniRed
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("type_debit_btn")
                    )
                }

                // Amount + Currency
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        showAmountError = false
                    },
                    label = { Text(tr("المبلغ *", "Amount *")) },
                    isError = showAmountError,
                    supportingText = if (showAmountError) {
                        { Text(tr("أدخل مبلغاً صحيحاً أكبر من صفر", "Enter a valid amount greater than zero")) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    trailingIcon = {
                        IconButton(
                            onClick = { showCalculator = true },
                            modifier = Modifier.testTag("debt_calc_btn")
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = tr("الحاسبة", "Calculator"))
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_amount_input"),
                    shape = MaterialTheme.shapes.small
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    FilterChip(
                        selected = currency == "USD",
                        onClick = { currency = "USD" },
                        label = { Text(tr("دولار ($)", "US Dollar ($)")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                    )
                    FilterChip(
                        selected = currency == "IQD",
                        onClick = { currency = "IQD" },
                        label = { Text(tr("دينار عراقي (د.ع)", "Iraqi Dinar (IQD)")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                    )
                }

                if (currency == "IQD") {
                    OutlinedTextField(
                        value = exchangeRateText,
                        onValueChange = { exchangeRateText = it },
                        label = { Text(tr("سعر صرف الدولار (مثال: 1500)", "USD exchange rate (e.g. 1500)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exchange_rate_input"),
                        shape = MaterialTheme.shapes.small
                    )
                }

                // Debt Date selector
                OutlinedButton(
                    onClick = {
                        openDatePicker(debtDateMillis) { newMillis ->
                            debtDateMillis = newMillis
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("select_debt_date_btn"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(DiwaniSpacing.sm))
                    Text(tr("تاريخ الدين: ${formatArabicDate(debtDateMillis)}", "Debt date: ${formatArabicDate(debtDateMillis)}"))
                }

                // Optional Reminder Date selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openReminderPicker()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("select_reminder_date_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(
                            if (reminderDateMillis != null)
                                tr("تذكير: ${formatArabicDate(reminderDateMillis!!)}", "Reminder: ${formatArabicDate(reminderDateMillis!!)}")
                            else
                                tr("تحديد موعد تذكير", "Set a reminder date")
                        )
                    }
                    if (reminderDateMillis != null) {
                        IconButton(
                            onClick = { reminderDateMillis = null },
                            modifier = Modifier.size(DiwaniSizes.touchTarget)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = tr("إزالة التذكير", "Remove reminder"))
                        }
                    }
                }

                if (isFridayReminder) {
                    Text(
                        text = tr("ملاحظة: يوافق هذا الموعد يوم الجمعة، وسيتم تأجيل التذكير تلقائياً إلى السبت 9:00 صباحاً.", "Note: this date falls on Friday; the reminder will auto-postpone to Saturday 9:00 AM."),
                        fontSize = 12.sp,
                        color = DiwaniGold
                    )
                }

                AttachmentPickerField(
                    attachmentPath = attachmentPath,
                    prefix = if (isEditing) "debt_${initialDebt?.id ?: 0}" else "debt",
                    onPicked = { attachmentPath = it }
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(tr("ملاحظات / البيان", "Notes / description")) },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_note_input"),
                    shape = MaterialTheme.shapes.small
                )

                OutlinedTextField(
                    value = collateralText,
                    onValueChange = { collateralText = it },
                    label = { Text(tr("الرهن أو الضمان (اختياري)", "Collateral (optional)")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collateral_input"),
                    shape = MaterialTheme.shapes.small
                )

                if (collateralText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        val types = listOf(
                            "device" to tr("جهاز", "Device"),
                            "document" to tr("وثيقة", "Document"),
                            "jewelry" to tr("ذهب", "Jewelry"),
                            "key" to tr("مفتاح", "Key"),
                            "other" to tr("أخرى", "Other")
                        )
                        types.forEach { (key, label) ->
                            FilterChip(
                                selected = collateralType == key,
                                onClick = { collateralType = key },
                                label = { Text(label, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 40.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val party = selectedParty
                    val parsedAmount = parseDecimalInput(amountText)
                    if (party == null) {
                        showPartyError = true
                        return@Button
                    }
                    if (parsedAmount == null || parsedAmount <= 0.0) {
                        showAmountError = true
                        return@Button
                    }
                    val parsedRate = if (currency == "IQD") {
                        parseDecimalInput(exchangeRateText)?.takeIf { it > 0 } ?: defaultExchangeRate
                    } else {
                        null
                    }
                    onAddDebt(
                        party.id,
                        debtType,
                        parsedAmount,
                        currency,
                        noteText.trim().takeIf { it.isNotEmpty() },
                        collateralText.trim().takeIf { it.isNotEmpty() },
                        if (collateralText.isNotBlank()) collateralType else null,
                        parsedRate,
                        reminderDateMillis,
                        debtDateMillis,
                        party.name,
                        attachmentPath
                    )
                },
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("save_debt_btn")
            ) {
                Text(if (isEditing) tr("حفظ التعديلات", "Save changes") else tr("حفظ الدين", "Save debt"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text(tr("إلغاء", "Cancel"))
            }
        }
    )
    if (showCalculator) {
        CalculatorDialog(
            onDismiss = { showCalculator = false },
            onUseResult = { value ->
                amountText = value
                showAmountError = false
            }
        )
    }
}
