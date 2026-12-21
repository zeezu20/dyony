package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Party
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.parseDecimalInput
import com.example.utils.InvoiceData
import com.example.utils.InvoiceOcrEngine
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ScanInvoiceDialog(
    parties: List<Party>,
    isScanning: Boolean,
    scannedData: InvoiceData?,
    scanError: String?,
    scanProgress: InvoiceOcrEngine.Progress?,
    defaultExchangeRate: Double,
    onDismiss: () -> Unit,
    onScanImage: (Uri) -> Unit,
    onSaveToExistingParty: (
        partyId: Int,
        partyName: String,
        amount: Double,
        currency: String,
        note: String,
        dateMillis: Long?,
        attachmentName: String?
    ) -> Unit,
    onSaveAsNewParty: (
        name: String,
        amount: Double,
        currency: String,
        note: String,
        dateMillis: Long?,
        attachmentName: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val isArabic = LocalAppLanguage.current == AppLanguage.AR

    var customerName by remember { mutableStateOf("") }
    var paidAmountText by remember { mutableStateOf("") }
    var balanceDueText by remember { mutableStateOf("") }
    var totalAmountText by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf("") }
    var monthStr by remember { mutableStateOf("") }
    var noteStr by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("IQD") }
    var showRawText by remember(scannedData) { mutableStateOf(false) }

    LaunchedEffect(scannedData) {
        if (scannedData != null) {
            customerName = scannedData.customerName ?: ""
            paidAmountText = scannedData.paidAmount?.let { formatNum(it) } ?: ""
            balanceDueText = scannedData.balanceDue?.let { formatNum(it) } ?: ""
            totalAmountText = scannedData.totalAmountDue?.let { formatNum(it) } ?: ""
            dateStr = scannedData.dateStr ?: ""
            monthStr = scannedData.monthStr ?: ""
            val autoNote = buildString {
                if (!scannedData.note.isNullOrBlank()) append(scannedData.note)
                if (!scannedData.receiptNo.isNullOrBlank()) {
                    if (isNotEmpty()) append(" | ")
                    if (isArabic) append("وصل رقم: ${scannedData.receiptNo}") else append("Receipt no: ${scannedData.receiptNo}")
                }
            }
            noteStr = autoNote
        }
    }

    var scannedImageName by remember { mutableStateOf<String?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onScanImage(uri)
            scannedImageName = com.example.utils.AttachmentStore.saveFromUri(
                context,
                uri,
                "invoice_scan"
            )
        }
    }

    val paidVal = parseLocaleNumber(paidAmountText)
    val balanceVal = parseLocaleNumber(balanceDueText)
    val totalVal = parseLocaleNumber(totalAmountText)

    val computedRemainingDebt = when {
        balanceVal > 0 -> balanceVal
        totalVal > 0 && paidVal == 0.0 -> totalVal
        totalVal > paidVal -> (totalVal - paidVal).coerceAtLeast(0.0)
        else -> 0.0
    }
    val isFullyPaidReceipt = balanceDueText.isNotBlank() && balanceVal == 0.0 && paidVal > 0

    Dialog(
        onDismissRequest = { if (!isScanning) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .fillMaxHeight(0.92f)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ScanDialogHeader(onClose = onDismiss, enabled = !isScanning)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DiwaniSpacing.xl)
                        .padding(bottom = DiwaniSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.lg)
                ) {
                    ScanSourceButton(
                        isScanning = isScanning,
                        hasResult = scannedData != null,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    if (isScanning) {
                        ScanningProgress(scanProgress)
                    }

                    if (!scanError.isNullOrBlank()) {
                        ScanErrorCard(scanError)
                    }

                    if (isFullyPaidReceipt) {
                        InfoCard(
                            icon = Icons.Default.Verified,
                            color = DiwaniGold,
                            text = tr("تشير البيانات إلى أن الفاتورة مدفوعة بالكامل (المتبقي 0). إذا أردت تسجيل مبلغ كدين، أدخله في حقل (المتبقي المستحق).", "The data shows the invoice is fully paid (remaining 0). To record an amount as a debt, enter it in the Amount due field.")
                        )
                    }

                    if (scannedData != null) {
                        ResultHintCard(
                            showRawText = showRawText,
                            onToggleRaw = { showRawText = !showRawText },
                            rawText = scannedData.rawResponse
                        )
                    }

                    FieldSection(title = tr("بيانات العميل", "Customer details")) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it },
                            label = { Text(tr("اسم العميل / الجهة *", "Customer / party name *")) },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invoice_customer_input"),
                            shape = MaterialTheme.shapes.small
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                            FilterChip(
                                selected = currency == "USD",
                                onClick = { currency = "USD" },
                                label = { Text(tr("دولار ($)", "US Dollar ($)")) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = currency == "IQD",
                                onClick = { currency = "IQD" },
                                label = { Text(tr("دينار (د.ع)", "Dinar (IQD)")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    FieldSection(title = tr("المبالغ", "Amounts")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                            OutlinedTextField(
                                value = paidAmountText,
                                onValueChange = { paidAmountText = it },
                                label = { Text(tr("المدفوع", "Paid")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_paid_input"),
                                shape = MaterialTheme.shapes.small
                            )

                            OutlinedTextField(
                                value = balanceDueText,
                                onValueChange = { balanceDueText = it },
                                label = { Text(tr("المتبقي المستحق *", "Amount due *")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_balance_input"),
                                shape = MaterialTheme.shapes.small
                            )
                        }

                        OutlinedTextField(
                            value = totalAmountText,
                            onValueChange = { totalAmountText = it },
                            label = { Text(tr("الإجمالي الكلي", "Grand total")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invoice_total_input"),
                            shape = MaterialTheme.shapes.small
                        )

                        NetDebtPill(amount = computedRemainingDebt, currency = currency)
                    }

                    FieldSection(title = tr("التاريخ والمرجع", "Date and reference")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                            OutlinedTextField(
                                value = dateStr,
                                onValueChange = { dateStr = it },
                                label = { Text(tr("التاريخ", "Date")) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_date_input"),
                                shape = MaterialTheme.shapes.small
                            )

                            OutlinedTextField(
                                value = monthStr,
                                onValueChange = { monthStr = it },
                                label = { Text(tr("الشهر", "Month")) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_month_input"),
                                shape = MaterialTheme.shapes.small
                            )
                        }

                        OutlinedTextField(
                            value = noteStr,
                            onValueChange = { noteStr = it },
                            label = { Text(tr("ملاحظات / البيان", "Notes / description")) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invoice_note_input"),
                            shape = MaterialTheme.shapes.small
                        )
                    }

                    Spacer(Modifier.height(DiwaniSpacing.xs))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isScanning,
                        modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
                    ) {
                        Text(tr("إلغاء", "Cancel"))
                    }

                    Spacer(Modifier.weight(1f))

                    Button(
                        onClick = {
                            val cleanName = customerName.trim()
                            if (cleanName.isEmpty()) {
                                Toast.makeText(context, if (isArabic) "يرجى إدخال اسم العميل" else "Please enter the customer name", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (computedRemainingDebt <= 0.0) {
                                Toast.makeText(
                                    context,
                                    if (isArabic) "يرجى إدخال مبلغ متبقي مستحق أكبر من صفر لحفظه كدين" else "Enter an amount due greater than zero to save it as a debt",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }

                            val parsedDate = parseInvoiceDate(dateStr)
                            val fullNote = buildString {
                                if (noteStr.isNotBlank()) append(noteStr.trim())
                                if (monthStr.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    if (isArabic) append("الشهر: ${monthStr.trim()}") else append("Month: ${monthStr.trim()}")
                                }
                                if (paidVal > 0) {
                                    if (isNotEmpty()) append(" • ")
                                    if (isArabic) append("المدفوع مسبقاً: ${formatNum(paidVal)}") else append("Previously paid: ${formatNum(paidVal)}")
                                }
                            }

                            val matched = parties.find { it.name.trim().equals(cleanName, ignoreCase = true) }
                            if (matched != null) {
                                onSaveToExistingParty(
                                    matched.id,
                                    matched.name,
                                    computedRemainingDebt,
                                    currency,
                                    fullNote,
                                    parsedDate,
                                    scannedImageName
                                )
                            } else {
                                onSaveAsNewParty(
                                    cleanName,
                                    computedRemainingDebt,
                                    currency,
                                    fullNote,
                                    parsedDate,
                                    scannedImageName
                                )
                            }
                        },
                        enabled = !isScanning,
                        modifier = Modifier
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("save_scanned_invoice_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("حفظ كدين", "Save as debt"))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanDialogHeader(onClose: () -> Unit, enabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .padding(start = DiwaniSpacing.xl, end = DiwaniSpacing.md, top = DiwaniSpacing.xl, bottom = DiwaniSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
            modifier = Modifier.size(DiwaniSizes.avatar)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.DocumentScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tr("مسح فاتورة / إيصال", "Scan invoice / receipt"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = DiwaniTeal,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = tr("قراءة محلية على جهازك • بدون إنترنت", "Read locally on your device • offline"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(Icons.Default.Close, contentDescription = tr("إغلاق", "Close"))
        }
    }
}

@Composable
private fun ScanSourceButton(isScanning: Boolean, hasResult: Boolean, onClick: () -> Unit) {
    val label = when {
        isScanning -> tr("جاري قراءة الفاتورة...", "Reading the invoice...")
        hasResult -> tr("اختيار صورة أخرى", "Choose another image")
        else -> tr("اختيار صورة الفاتورة", "Choose invoice image")
    }
    Button(
        onClick = onClick,
        enabled = !isScanning,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("pick_invoice_image_btn"),
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Default.PhotoCamera, contentDescription = null)
        Spacer(Modifier.width(DiwaniSpacing.sm))
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScanningProgress(progress: InvoiceOcrEngine.Progress?) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = progress?.message ?: tr("جاري قراءة الفاتورة...", "Reading the invoice..."),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            LinearProgressIndicator(
                progress = { progress?.fraction?.coerceIn(0.02f, 0.98f) ?: 0.05f },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
            )
        }
    }
}

@Composable
private fun ScanErrorCard(message: String) {
    Surface(
        color = DiwaniRed.copy(alpha = 0.10f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(DiwaniSizes.borderWidth, DiwaniRed.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(DiwaniSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = DiwaniRed, modifier = Modifier.size(DiwaniSizes.iconSm))
            Text(
                text = message,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun InfoCard(icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, text: String) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(DiwaniSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(DiwaniSizes.iconSm))
            Text(
                text = text,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ResultHintCard(
    showRawText: Boolean,
    onToggleRaw: () -> Unit,
    rawText: String?
) {
    Surface(
        color = DiwaniTeal.copy(alpha = 0.10f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(DiwaniSizes.borderWidth, DiwaniTeal.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(DiwaniSpacing.md), verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = DiwaniTeal, modifier = Modifier.size(18.dp))
                Text(
                    text = tr("تمت القراءة — راجع البيانات قبل الحفظ", "Read successfully — review the data before saving"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!rawText.isNullOrBlank()) {
                TextButton(
                    onClick = onToggleRaw,
                    contentPadding = PaddingValues(horizontal = DiwaniSpacing.xs, vertical = DiwaniSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Text(
                        text = if (showRawText) tr("إخفاء النص المقروء", "Hide extracted text") else tr("عرض النص المقروء", "Show extracted text"),
                        fontSize = 12.sp,
                        color = DiwaniTeal
                    )
                }
                if (showRawText) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = rawText,
                                fontSize = 11.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(DiwaniSpacing.md)
                                    .heightIn(max = 160.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

@Composable
private fun NetDebtPill(amount: Double, currency: String) {
    Surface(
        color = if (amount > 0) DiwaniTeal.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("صافي الدين الذي سيتم تسجيله", "Net debt to be recorded"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${formatNum(amount)} $currency",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (amount > 0) DiwaniTeal else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatNum(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}

private fun parseLocaleNumber(raw: String): Double = parseDecimalInput(raw) ?: 0.0

private fun parseInvoiceDate(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val patterns = listOf("dd/MM/yyyy", "yyyy-MM-dd", "yyyy/MM/dd", "dd-MM-yyyy", "dd.MM.yyyy")
    for (p in patterns) {
        try {
            val parsed = SimpleDateFormat(p, Locale.US).parse(clean)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {
        }
    }
    return null
}
