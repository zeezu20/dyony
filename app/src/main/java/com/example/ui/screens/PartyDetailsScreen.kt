package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.AddPartyDialog
import com.example.ui.components.AttachmentThumbnail
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatFullArabicTimestamp
import com.example.ui.theme.*
import com.example.utils.PaymentError
import com.example.utils.WhatsAppLauncher
import com.example.utils.validatePaymentInput
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Composable
fun PartyDetailsScreen(
    party: Party,
    partyDebts: List<Debt>,
    allPayments: List<Payment>,
    defaultExchangeRate: Double,
    isFridayBlocked: Boolean,
    calculateExchangeGainLoss: (Debt, List<Payment>) -> Double,
    onBack: () -> Unit,
    onAddDebtForParty: () -> Unit,
    onEditDebt: (Debt) -> Unit,
    onOpenCustomerPreview: () -> Unit,
    onExportPartyPdf: () -> Unit,
    onPrintPartyPdf: () -> Unit = {},
    onUpdateParty: (Party) -> Unit,
    onDeleteParty: (Party) -> Unit,
    onDeleteDebt: (Debt) -> Unit,
    onRecordPayment: (debtId: Int, amount: Double, exchangeRate: Double?, debt: Debt, attachmentPath: String?) -> Unit,
    onDeletePayment: (Payment) -> Unit,
    onReturnCollateral: (Debt) -> Unit,
    storeName: String = "ديوني",
    whatsappTemplate: String = ""
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    val paymentsByDebt = remember(allPayments) { allPayments.groupBy { it.debtId } }
    val now = remember { System.currentTimeMillis() }
    val ninetyDaysMs = TimeUnit.DAYS.toMillis(90)

    var showEditPartyDialog by remember { mutableStateOf(false) }
    var showDeletePartyConfirm by remember { mutableStateOf(false) }
    var debtToDelete by remember { mutableStateOf<Debt?>(null) }
    var paymentToDelete by remember { mutableStateOf<Payment?>(null) }
    var debtForPayment by remember { mutableStateOf<Pair<Debt, Double>?>(null) }
    var debtForWhatsApp by remember { mutableStateOf<Pair<Debt, Double>?>(null) }

    val ledgerStats = remember(partyDebts, paymentsByDebt) {
        var netUsd = 0.0
        var netIqd = 0.0
        var givenUsd = 0.0
        var givenIqd = 0.0
        var givenCount = 0
        var paidUsd = 0.0
        var paidIqd = 0.0
        var paidCount = 0

        for (d in partyDebts) {
            val dPays = paymentsByDebt[d.id].orEmpty()
            val paid = dPays.sumOf { it.amount }
            val rem = (d.amount - paid).coerceAtLeast(0.0)
            val sign = if (d.type == "credit") 1.0 else -1.0

            if (d.type == "credit") {
                givenCount++
                paidCount += dPays.size
                if (d.currency == "IQD") {
                    givenIqd += d.amount
                    paidIqd += paid
                } else {
                    givenUsd += d.amount
                    paidUsd += paid
                }
            }
            if (d.currency == "IQD") netIqd += sign * rem else netUsd += sign * rem
        }
        object {
            val netUsd = netUsd
            val netIqd = netIqd
            val givenUsd = givenUsd
            val givenIqd = givenIqd
            val givenCount = givenCount
            val paidUsd = paidUsd
            val paidIqd = paidIqd
            val paidCount = paidCount
        }
    }

    fun shareTextStatement() {
        val sb = StringBuilder()
        sb.append("كشف حساب: ${party.name}\n")
        if (party.phone.isNotBlank()) sb.append("الهاتف: ${party.phone}\n")
        sb.append("الرمز المرجعي: ${party.shareCode}\n")
        sb.append("----------------------------\n")
        for (d in partyDebts) {
            val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
            val rem = (d.amount - paid).coerceAtLeast(0.0)
            val typeLabel = if (d.type == "credit") "لنا عليه" else "له علينا"
            sb.append("• ${formatArabicDate(d.date)} | $typeLabel: ${formatAmount(d.amount, d.currency)}")
            sb.append(" | المدفوع: ${formatAmount(paid, d.currency)}")
            sb.append(" | المتبقي: ${formatAmount(rem, d.currency)}")
            if (!d.recordedBy.isNullOrBlank()) sb.append(" | سجّله: ${d.recordedBy}")
            if (!d.note.isNullOrBlank()) sb.append(" (${d.note})")
            sb.append("\n")
        }
        sb.append("----------------------------\n")
        if (ledgerStats.netUsd != 0.0) {
            val lbl = if (ledgerStats.netUsd > 0) "صافي لنا بالدولار" else "صافي علينا بالدولار"
            sb.append("$lbl: ${formatAmount(kotlin.math.abs(ledgerStats.netUsd), "USD")}\n")
        }
        if (ledgerStats.netIqd != 0.0) {
            val lbl = if (ledgerStats.netIqd > 0) "صافي لنا بالدينار" else "صافي علينا بالدينار"
            sb.append("$lbl: ${formatAmount(kotlin.math.abs(ledgerStats.netIqd), "IQD")}\n")
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, "مشاركة كشف الحساب"))
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر فتح قائمة المشاركة", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = DiwaniSizes.contentMaxWidth)
                .fillMaxSize()
                .testTag("party_details_list"),
            contentPadding = PaddingValues(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            // Header Card (Screenshots 5 & 7: 3 summary cards + actions)
            item(key = "party_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(DiwaniSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(DiwaniSizes.touchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع"
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = party.name.trim().firstOrNull()?.toString() ?: "؟",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                            ) {
                                Text(
                                    text = "الديون - ${party.name}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                ) {
                                    val isSupplier = party.partyType == "supplier"
                                    val typeColor = if (isSupplier) DiwaniRed else DiwaniTeal
                                    Surface(
                                        color = typeColor.copy(alpha = 0.12f),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.testTag("party_type_badge_details")
                                    ) {
                                        Text(
                                            text = if (isSupplier) "مورد" else "عميل",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = typeColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = DiwaniSpacing.xs, vertical = 1.dp)
                                        )
                                    }
                                    Text(
                                        text = if (party.phone.isNotBlank()) "${party.phone} • ${party.preferredCurrency}" else "العملة: ${party.preferredCurrency}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("party_header_meta")
                                    )
                                }
                            }
                        }

                        // Secondary actions live on their own row so long names/phones never squeeze the header.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            OutlinedButton(
                                onClick = { showEditPartyDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DiwaniSizes.touchTarget)
                                    .testTag("edit_party_btn"),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "تعديل بيانات الشخص",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("تعديل", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onExportPartyPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DiwaniSizes.touchTarget)
                                    .testTag("export_party_pdf_btn"),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = "تصدير PDF",
                                    tint = DiwaniRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onPrintPartyPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DiwaniSizes.touchTarget)
                                    .testTag("print_party_pdf_btn"),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = "طباعة PDF",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("طباعة", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        // 2 Side-by-Side Cards: ↑ إعطاء الدين & ↓ تسديد الدين (Screenshot 7)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                color = DiwaniTeal.copy(alpha = 0.09f),
                                border = BorderStroke(DiwaniSizes.borderWidth, DiwaniTeal.copy(alpha = 0.28f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(DiwaniSpacing.md),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.TrendingUp,
                                            contentDescription = null,
                                            tint = DiwaniTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "إعطاء الدين",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DiwaniTeal
                                        )
                                    }
                                    if (ledgerStats.givenUsd > 0 || (ledgerStats.givenIqd == 0.0 && party.preferredCurrency == "USD")) {
                                        Text(
                                            text = formatAmount(ledgerStats.givenUsd, "USD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = DiwaniTeal
                                        )
                                    }
                                    if (ledgerStats.givenIqd > 0 || (ledgerStats.givenUsd == 0.0 && party.preferredCurrency == "IQD")) {
                                        Text(
                                            text = formatAmount(ledgerStats.givenIqd, "IQD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = DiwaniTeal
                                        )
                                    }
                                    Text(
                                        text = "${ledgerStats.givenCount} الديون",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                color = DiwaniRed.copy(alpha = 0.09f),
                                border = BorderStroke(DiwaniSizes.borderWidth, DiwaniRed.copy(alpha = 0.28f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(DiwaniSpacing.md),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.TrendingDown,
                                            contentDescription = null,
                                            tint = DiwaniRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "تسديد الدين",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DiwaniRed
                                        )
                                    }
                                    if (ledgerStats.paidUsd > 0 || (ledgerStats.paidIqd == 0.0 && party.preferredCurrency == "USD")) {
                                        Text(
                                            text = formatAmount(ledgerStats.paidUsd, "USD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = DiwaniRed
                                        )
                                    }
                                    if (ledgerStats.paidIqd > 0 || (ledgerStats.paidUsd == 0.0 && party.preferredCurrency == "IQD")) {
                                        Text(
                                            text = formatAmount(ledgerStats.paidIqd, "IQD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = DiwaniRed
                                        )
                                    }
                                    Text(
                                        text = "${ledgerStats.paidCount} الدفعات",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Full-Width Net Balance Card (Screenshot 7: الرصيد الصافي)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(DiwaniSpacing.md),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                            ) {
                                Text(
                                    text = "الرصيد الصافي",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val showUsd = ledgerStats.netUsd != 0.0 || ledgerStats.netIqd == 0.0
                                if (showUsd) {
                                    Text(
                                        text = if (ledgerStats.netUsd == 0.0) "$0.00 (خالص)" else {
                                            "${formatAmount(kotlin.math.abs(ledgerStats.netUsd), "USD")} (${if (ledgerStats.netUsd > 0) "لنا" else "علينا"})"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = when {
                                            ledgerStats.netUsd > 0 -> DiwaniTeal
                                            ledgerStats.netUsd < 0 -> DiwaniRed
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                                if (ledgerStats.netIqd != 0.0) {
                                    Text(
                                        text = "${formatAmount(kotlin.math.abs(ledgerStats.netIqd), "IQD")} (${if (ledgerStats.netIqd > 0) "لنا" else "علينا"})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (ledgerStats.netIqd > 0) DiwaniTeal else DiwaniRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Actions in dedicated LazyColumn item so small viewports scroll cleanly to every button
            item(key = "party_actions") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Button(
                        onClick = onAddDebtForParty,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("add_debt_for_party_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(
                            text = "إضافة دين جديد لـ ${party.name}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = { shareTextStatement() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("share_statement_btn"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة كشف", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { showDeletePartyConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DiwaniRed),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("delete_party_btn"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("نقل للسلة", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Share Customer Card / Preview Section (Screenshot 5 bottom left)
            item(key = "share_customer_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(DiwaniSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "مشاركة الديون مع الزبون",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "افتح بطاقة الزبون أو شارك كشفاً عبر واتساب أو PDF",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "الرمز المرجعي: ${party.shareCode}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("رمز الزبون", party.shareCode))
                                        Toast.makeText(context, "تم نسخ الرمز المرجعي", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(DiwaniSizes.avatar)
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "نسخ الرمز",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            Button(
                                onClick = onOpenCustomerPreview,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("open_customer_preview_btn"),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("عرض البطاقة", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }

                            FilledTonalButton(
                                onClick = onExportPartyPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير PDF", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        // WhatsApp reminder for outstanding credit balance (1.098)
                        val canRemind = ledgerStats.netUsd > 0.0 || ledgerStats.netIqd > 0.0
                        Button(
                            onClick = {
                                WhatsAppLauncher.sendReminder(
                                    context = context,
                                    party = party,
                                    partyDebts = partyDebts,
                                    allPayments = allPayments,
                                    storeName = storeName,
                                    template = whatsappTemplate
                                )
                            },
                            enabled = canRemind,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("party_whatsapp_reminder_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text(if (canRemind) "إرسال تذكير واتساب" else "لا يوجد رصيد مستحق")
                        }
                    }
                }
            }

            // Collaterals Card
            val activeCollateralDebts = partyDebts.filter {
                !it.collateral.isNullOrBlank() && it.collateralReturnedAt == null
            }
            if (activeCollateralDebts.isNotEmpty()) {
                item(key = "collaterals") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = DiwaniGold.copy(alpha = 0.12f))
                    ) {
                        Column(
                            modifier = Modifier.padding(DiwaniSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            Text(
                                text = "الرهونات والضمانات المحتجزة",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            activeCollateralDebts.forEach { d ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• ${d.collateral}",
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    TextButton(
                                        onClick = { onReturnCollateral(d) },
                                        modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
                                    ) {
                                        Text("إرجاع الرهن")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "debts_title") {
                Text(
                    text = "سجل الديون والحركات (${partyDebts.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (partyDebts.isEmpty()) {
                item(key = "no_debts") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DiwaniSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "لا توجد ديون مسجلة لهذا الشخص",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(partyDebts, key = { it.id }) { debt ->
                    val debtPayments = paymentsByDebt[debt.id].orEmpty()
                    val paid = debtPayments.sumOf { it.amount }
                    val remaining = (debt.amount - paid).coerceAtLeast(0.0)
                    val progress = if (debt.amount > 0) (paid / debt.amount).toFloat().coerceIn(0f, 1f) else 1f
                    val isCredit = debt.type == "credit"
                    val isOverdue = isCredit && remaining > 0 && (now - debt.date) >= ninetyDaysMs
                    val gainLoss = calculateExchangeGainLoss(debt, debtPayments)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(DiwaniSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            // Top row: Badge + Amount + Edit + Delete (Screenshot 7)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.14f),
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(DiwaniSizes.borderWidth, (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.3f))
                                    ) {
                                        Text(
                                            text = if (isCredit) "↑ إعطاء الدين" else "↓ دين علينا",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCredit) DiwaniTeal else DiwaniRed,
                                            modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                        )
                                    }

                                    if (isOverdue) {
                                        Surface(
                                            color = DiwaniRed.copy(alpha = 0.14f),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "متأخر >90 يوم",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = DiwaniRed,
                                                modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onEditDebt(debt) },
                                        modifier = Modifier
                                            .size(DiwaniSizes.avatar)
                                            .testTag("edit_debt_btn_${debt.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "تعديل الدين",
                                            tint = DiwaniGold
                                        )
                                    }
                                    IconButton(
                                        onClick = { debtToDelete = debt },
                                        modifier = Modifier
                                            .size(DiwaniSizes.avatar)
                                            .testTag("delete_debt_btn_${debt.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "حذف الدين",
                                            tint = DiwaniRed
                                        )
                                    }
                                }
                            }

                            // Amounts row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "المبلغ الأصلي",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatAmount(debt.amount, debt.currency),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (remaining > 0) "المتبقي" else "الحالة",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (remaining > 0) formatAmount(remaining, debt.currency) else "مسدد بالكامل ✓",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (remaining > 0) {
                                            if (isCredit) DiwaniTeal else DiwaniRed
                                        } else {
                                            DiwaniTeal
                                        }
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (isCredit) DiwaniTeal else MaterialTheme.colorScheme.primary
                            )

                            // Date + Exact Timestamp + Recorder badge (Screenshot 7)
                            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                ) {
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "التاريخ: ${formatArabicDate(debt.date)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "تاريخ الإضافة: ${formatFullArabicTimestamp(debt.date)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                    ) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "سجّله: ${debt.recordedBy ?: "المالك"}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            if (!debt.note.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "ملاحظة: ${debt.note}",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(DiwaniSpacing.md)
                                    )
                                }
                            }

                            if (!debt.attachmentPath.isNullOrBlank()) {
                                AttachmentThumbnail(
                                    path = debt.attachmentPath,
                                    modifier = Modifier.testTag("debt_attachment_${debt.id}")
                                )
                            }

                            if (debt.currency == "IQD" && kotlin.math.abs(gainLoss) >= 0.01) {
                                val gainColor = if (gainLoss >= 0) DiwaniTeal else DiwaniRed
                                val gainLabel = if (gainLoss >= 0) "ربح فرق صرف" else "خسارة فرق صرف"
                                Text(
                                    text = "$gainLabel: ${formatAmount(kotlin.math.abs(gainLoss), "USD")}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = gainColor
                                )
                            }

                            if (remaining > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                ) {
                                    Button(
                                        onClick = { debtForPayment = debt to remaining },
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .heightIn(min = DiwaniSizes.touchTarget)
                                            .testTag("record_pay_btn_${debt.id}"),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text("تسجيل دفعة")
                                    }
                                    if (isCredit) {
                                        OutlinedButton(
                                            onClick = { debtForWhatsApp = debt to remaining },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = DiwaniSizes.touchTarget)
                                                .testTag("reminder_templates_btn_${debt.id}"),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Message,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(DiwaniSpacing.xs))
                                            Text("تذكير")
                                        }
                                    }
                                }
                            }

                            if (debtPayments.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = DiwaniSpacing.xs))
                                Text(
                                    text = "الدفعات المسجلة (${debtPayments.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                debtPayments.forEach { p ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = formatAmount(p.amount, debt.currency),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = buildString {
                                                    append(formatArabicDate(p.date))
                                                    if (debt.currency == "IQD" && p.exchangeRate != null) {
                                                        append(" • صرف: ${p.exchangeRate.toInt()}")
                                                    }
                                                    if (!p.recordedBy.isNullOrBlank()) {
                                                        append(" • سجّله: ${p.recordedBy}")
                                                    }
                                                },
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!p.attachmentPath.isNullOrBlank()) {
                                            AttachmentThumbnail(
                                                path = p.attachmentPath,
                                                modifier = Modifier.testTag("payment_attachment_${p.id}")
                                            )
                                        }
                                        IconButton(
                                            onClick = { paymentToDelete = p },
                                            modifier = Modifier
                                                .size(DiwaniSizes.touchTarget)
                                                .testTag("delete_payment_btn_${p.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "حذف الدفعة",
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

            item(key = "spacer") { Spacer(Modifier.height(DiwaniSpacing.lg)) }
        }
    }

    if (showEditPartyDialog) {
        AddPartyDialog(
            initialParty = party,
            onDismiss = { showEditPartyDialog = false },
            onConfirm = { name, phone, currency, partyType ->
                onUpdateParty(
                    party.copy(
                        name = name,
                        phone = phone,
                        preferredCurrency = currency,
                        partyType = partyType
                    )
                )
                showEditPartyDialog = false
            }
        )
    }

    if (showDeletePartyConfirm) {
        AlertDialog(
            onDismissRequest = { showDeletePartyConfirm = false },
            title = { Text("نقل الشخص إلى سلة المحذوفات", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم نقل (${party.name}) وجميع ديونه إلى سلة المحذوفات ويمكنك استعادتها لاحقاً. هل تريد المتابعة؟") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeletePartyConfirm = false
                        onDeleteParty(party)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed),
                    modifier = Modifier.testTag("confirm_soft_delete_party_btn")
                ) {
                    Text("نقل للسلة", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePartyConfirm = false }) { Text("إلغاء") }
            }
        )
    }

    debtToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { debtToDelete = null },
            title = { Text("نقل الدين إلى سلة المحذوفات", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم نقل هذا الدين (${formatAmount(target.amount, target.currency)}) إلى سلة المحذوفات ويمكنك استعادته في أي وقت.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDebt(target)
                        debtToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) {
                    Text("نقل للسلة", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { debtToDelete = null }) { Text("إلغاء") }
            }
        )
    }

    paymentToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { paymentToDelete = null },
            title = { Text("حذف الدفعة", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف هذه الدفعة (${target.amount})؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePayment(target)
                        paymentToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) {
                    Text("حذف", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { paymentToDelete = null }) { Text("إلغاء") }
            }
        )
    }

    debtForPayment?.let { (debt, remaining) ->
        PaymentDialog(
            debt = debt,
            remaining = remaining,
            defaultExchangeRate = defaultExchangeRate,
            onDismiss = { debtForPayment = null },
            onConfirm = { amount, rate, attachmentPath ->
                onRecordPayment(debt.id, amount, rate, debt, attachmentPath)
                debtForPayment = null
            }
        )
    }

    debtForWhatsApp?.let { (debt, remaining) ->
        WhatsAppTemplateDialog(
            party = party,
            debt = debt,
            remaining = remaining,
            isFridayBlocked = isFridayBlocked,
            onDismiss = { debtForWhatsApp = null }
        )
    }
}

@Composable
private fun PaymentDialog(
    debt: Debt,
    remaining: Double,
    defaultExchangeRate: Double,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, exchangeRate: Double?, attachmentPath: String?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val amountFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        amountFocusRequester.requestFocus()
    }
    var amountText by remember(debt.id) { mutableStateOf("") }
    var exchangeRateText by remember(debt.id, defaultExchangeRate) {
        mutableStateOf(if (defaultExchangeRate > 0.0) defaultExchangeRate.toLong().toString() else "")
    }
    var saving by remember { mutableStateOf(false) }
    var attachmentPath by remember(debt.id) { mutableStateOf<String?>(null) }
    var showCalculator by remember { mutableStateOf(false) }

    // Empty at open; validation lives in a pure, testable helper.
    val validation = validatePaymentInput(amountText, remaining)
    val errorText = when (validation.error) {
        PaymentError.INVALID -> "أدخل رقماً صحيحاً"
        PaymentError.NOT_POSITIVE -> "أدخل مبلغاً أكبر من صفر"
        PaymentError.EXCEEDS_REMAINING -> "المبلغ أكبر من المتبقي حالياً"
        PaymentError.EMPTY, null -> null
    }
    // The amount field must look active even before it is focused. Error colors still win
    // when validation fails, and the container stays solid in both light and dark themes.
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.primary,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        cursorColor = MaterialTheme.colorScheme.primary,
        errorBorderColor = MaterialTheme.colorScheme.error,
        errorLabelColor = MaterialTheme.colorScheme.error,
        errorTextColor = MaterialTheme.colorScheme.error,
        errorPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل دفعة سداد", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)) {
                Text(
                    text = "المتبقي حالياً: ${formatAmount(remaining, debt.currency)}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        amountText = if (remaining % 1.0 == 0.0) remaining.toLong().toString() else remaining.toString()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                ) {
                    Text("تعبئة كامل المتبقي")
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("المبلغ المدفوع (${debt.currency}) *") },
                    placeholder = { Text("أدخل المبلغ") },
                    isError = errorText != null,
                    supportingText = errorText?.let { message ->
                        { Text(message, color = MaterialTheme.colorScheme.error) }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Next) }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showCalculator = true },
                            modifier = Modifier.testTag("payment_calc_btn")
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = "الحاسبة")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocusRequester)
                        .testTag("payment_amount_input"),
                    shape = MaterialTheme.shapes.small,
                    colors = fieldColors
                )

                com.example.ui.components.AttachmentPickerField(
                    attachmentPath = attachmentPath,
                    prefix = "payment_${debt.id}",
                    onPicked = { attachmentPath = it }
                )

                if (debt.currency == "IQD") {
                    OutlinedTextField(
                        value = exchangeRateText,
                        onValueChange = { exchangeRateText = it },
                        label = { Text("سعر صرف الدولار اليوم") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exchange_rate_payment_input"),
                        shape = MaterialTheme.shapes.small,
                        colors = fieldColors
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = validation.amount ?: return@Button
                    if (saving) return@Button
                    saving = true
                    val rate = if (debt.currency == "IQD") {
                        validatePaymentInput(exchangeRateText, Double.MAX_VALUE).amount
                            ?: defaultExchangeRate.takeIf { it > 0.0 }
                    } else null
                    onConfirm(amount, rate, attachmentPath)
                },
                enabled = validation.amount != null && !saving,
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("save_payment_btn")
            ) {
                Text("حفظ الدفعة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                Text("إلغاء")
            }
        }
    )
    if (showCalculator) {
        com.example.ui.components.CalculatorDialog(
            onDismiss = { showCalculator = false },
            onUseResult = { value -> amountText = value }
        )
    }
}

@Composable
private fun WhatsAppTemplateDialog(
    party: Party,
    debt: Debt,
    remaining: Double,
    isFridayBlocked: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val formattedRemaining = formatAmount(remaining, debt.currency)
    val templates = remember(party.name, formattedRemaining) {
        listOf(
            "السلام عليكم أخي ${party.name}، تحية طيبة. أود تذكيركم بلطف بمبلغ ($formattedRemaining) المتبقي من الدين، متى ما تيسّر لكم السداد. بارك الله فيكم.",
            "أهلاً أخي ${party.name}، عساك بخير. تذكير ودي بحسابكم البالغ ($formattedRemaining). شاكرين تعاونكم مقدماً.",
            "مرحباً ${party.name}، تذكير بموعد تسديد الدفعة المستحقة وقدرها ($formattedRemaining). مع خالص التقدير."
        )
    }
    var messageText by remember(templates) { mutableStateOf(templates.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إرسال تذكير لطيف", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)) {
                if (isFridayBlocked) {
                    Surface(
                        color = DiwaniGold.copy(alpha = 0.16f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "تنبيه: اليوم هو الجمعة، وميزة احترام يوم الجمعة مفعلة في الإعدادات.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(DiwaniSpacing.md)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                    templates.forEachIndexed { idx, tpl ->
                        FilterChip(
                            selected = messageText == tpl,
                            onClick = { messageText = tpl },
                            label = { Text("نموذج ${idx + 1}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    label = { Text("نص الرسالة") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("reminder_msg_input"),
                    shape = MaterialTheme.shapes.small
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanPhone = normalizeIraqPhone(party.phone)
                    val encoded = URLEncoder.encode(messageText, "UTF-8")
                    val url = if (cleanPhone.isNotEmpty()) {
                        "https://wa.me/$cleanPhone?text=$encoded"
                    } else {
                        "https://wa.me/?text=$encoded"
                    }
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        onDismiss()
                    } catch (e: Exception) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("تذكير", messageText))
                        Toast.makeText(
                            context,
                            "لم يتم العثور على واتساب، تم نسخ الرسالة للحافظة",
                            Toast.LENGTH_LONG
                        ).show()
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("send_whatsapp_btn")
            ) {
                Text("إرسال واتساب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                Text("إغلاق")
            }
        }
    )
}

private fun normalizeIraqPhone(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.isEmpty() -> ""
        digits.startsWith("00") -> digits.drop(2)
        digits.startsWith("07") && digits.length == 11 -> "964${digits.drop(1)}"
        digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }
}
