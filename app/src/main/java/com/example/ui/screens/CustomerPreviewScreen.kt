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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatFullArabicTimestamp
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniTeal
import java.net.URLEncoder

@Composable
fun CustomerPreviewScreen(
    party: Party,
    partyDebts: List<Debt>,
    allPayments: List<Payment>,
    onExportPdf: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    val paymentsByDebt = remember(allPayments) { allPayments.groupBy { it.debtId } }

    // Customer-facing math for credit debts (what customer owes merchant) & debit debts
    val totals = remember(partyDebts, paymentsByDebt) {
        var creditTotalUsd = 0.0
        var creditPaidUsd = 0.0
        var creditTotalIqd = 0.0
        var creditPaidIqd = 0.0
        var debitTotalUsd = 0.0
        var debitPaidUsd = 0.0
        var debitTotalIqd = 0.0
        var debitPaidIqd = 0.0

        for (d in partyDebts) {
            val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
            if (d.type == "credit") {
                if (d.currency == "IQD") {
                    creditTotalIqd += d.amount
                    creditPaidIqd += paid
                } else {
                    creditTotalUsd += d.amount
                    creditPaidUsd += paid
                }
            } else {
                if (d.currency == "IQD") {
                    debitTotalIqd += d.amount
                    debitPaidIqd += paid
                } else {
                    debitTotalUsd += d.amount
                    debitPaidUsd += paid
                }
            }
        }
        object {
            val creditTotalUsd = creditTotalUsd
            val creditPaidUsd = creditPaidUsd
            val creditRemUsd = (creditTotalUsd - creditPaidUsd).coerceAtLeast(0.0)
            val creditTotalIqd = creditTotalIqd
            val creditPaidIqd = creditPaidIqd
            val creditRemIqd = (creditTotalIqd - creditPaidIqd).coerceAtLeast(0.0)
            val debitRemUsd = (debitTotalUsd - debitPaidUsd).coerceAtLeast(0.0)
            val debitRemIqd = (debitTotalIqd - debitPaidIqd).coerceAtLeast(0.0)
        }
    }

    val customerStatementText = remember(party, partyDebts, paymentsByDebt, totals) {
        buildString {
            append("بطاقة كشف حساب الزبون — ${party.name}\n")
            append("الرمز المرجعي: ${party.shareCode}\n")
            append("-------------------------\n")
            if (totals.creditTotalUsd > 0) {
                append("بالدولار ($): إجمالي ${formatAmount(totals.creditTotalUsd, "USD")} | المسدد ${formatAmount(totals.creditPaidUsd, "USD")} | المتبقي ${formatAmount(totals.creditRemUsd, "USD")}\n")
            }
            if (totals.creditTotalIqd > 0) {
                append("بالدينار (د.ع): إجمالي ${formatAmount(totals.creditTotalIqd, "IQD")} | المسدد ${formatAmount(totals.creditPaidIqd, "IQD")} | المتبقي ${formatAmount(totals.creditRemIqd, "IQD")}\n")
            }
            append("-------------------------\n")
            for (d in partyDebts) {
                val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                val rem = (d.amount - paid).coerceAtLeast(0.0)
                val lbl = if (d.type == "credit") "إعطاء الدين" else "دين علينا"
                append("• ${formatArabicDate(d.date)} | $lbl: ${formatAmount(d.amount, d.currency)} | المتبقي: ${formatAmount(rem, d.currency)}")
                if (!d.recordedBy.isNullOrBlank()) append(" | سجّله: ${d.recordedBy}")
                if (!d.note.isNullOrBlank()) append(" (${d.note})")
                append("\n")
            }
        }
    }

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
            // Header Profile Row (Screenshot 5 right phone: "عرض ديوني")
            item(key = "preview_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("customer_preview_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع"
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = party.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "عرض ديوني • الرمز: ${party.shareCode}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Total Debts Hero Green Box (Screenshot 5 right side)
                        Surface(
                            color = DiwaniTeal.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, DiwaniTeal.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "إجمالي الديون",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val showUsd = totals.creditTotalUsd > 0 || (totals.creditTotalIqd == 0.0 && party.preferredCurrency == "USD")
                                val showIqd = totals.creditTotalIqd > 0 || (totals.creditTotalUsd == 0.0 && party.preferredCurrency == "IQD")
                                if (showUsd) {
                                    Text(
                                        text = formatAmount(totals.creditTotalUsd, "USD"),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DiwaniTeal
                                    )
                                }
                                if (showIqd) {
                                    Text(
                                        text = formatAmount(totals.creditTotalIqd, "IQD"),
                                        fontSize = if (showUsd) 16.sp else 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DiwaniTeal
                                    )
                                }
                            }
                        }

                        // Paid vs Remaining side-by-side boxes
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = DiwaniTeal.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DiwaniTeal.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "المتبقي عليك",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val showUsd = totals.creditTotalUsd > 0 || (totals.creditTotalIqd == 0.0 && party.preferredCurrency == "USD")
                                    val showIqd = totals.creditTotalIqd > 0 || (totals.creditTotalUsd == 0.0 && party.preferredCurrency == "IQD")
                                    if (showUsd) {
                                        Text(
                                            text = formatAmount(totals.creditRemUsd, "USD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = DiwaniTeal
                                        )
                                    }
                                    if (showIqd) {
                                        Text(
                                            text = formatAmount(totals.creditRemIqd, "IQD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (showUsd) 13.sp else 16.sp,
                                            color = DiwaniTeal
                                        )
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                color = DiwaniRed.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DiwaniRed.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "المبلغ المسدد",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val showUsd = totals.creditTotalUsd > 0 || (totals.creditTotalIqd == 0.0 && party.preferredCurrency == "USD")
                                    val showIqd = totals.creditTotalIqd > 0 || (totals.creditTotalUsd == 0.0 && party.preferredCurrency == "IQD")
                                    if (showUsd) {
                                        Text(
                                            text = formatAmount(totals.creditPaidUsd, "USD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = DiwaniRed
                                        )
                                    }
                                    if (showIqd) {
                                        Text(
                                            text = formatAmount(totals.creditPaidIqd, "IQD"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (showUsd) 13.sp else 16.sp,
                                            color = DiwaniRed
                                        )
                                    }
                                }
                            }
                        }

                        if (totals.debitRemUsd > 0 || totals.debitRemIqd > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "رصيد لك بذمة التاجر: " + listOfNotNull(
                                        if (totals.debitRemUsd > 0) formatAmount(totals.debitRemUsd, "USD") else null,
                                        if (totals.debitRemIqd > 0) formatAmount(totals.debitRemIqd, "IQD") else null
                                    ).joinToString(" • "),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Direct Share Actions (WhatsApp, Copy, PDF)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cleanPhone = party.phone.filter { it.isDigit() }
                                    val normalizedPhone = when {
                                        cleanPhone.startsWith("00") -> cleanPhone.drop(2)
                                        cleanPhone.startsWith("07") && cleanPhone.length == 11 -> "964${cleanPhone.drop(1)}"
                                        cleanPhone.startsWith("0") -> cleanPhone.drop(1)
                                        else -> cleanPhone
                                    }
                                    val encoded = URLEncoder.encode(customerStatementText, "UTF-8")
                                    val url = if (normalizedPhone.isNotEmpty()) {
                                        "https://wa.me/$normalizedPhone?text=$encoded"
                                    } else {
                                        "https://wa.me/?text=$encoded"
                                    }
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    } catch (e: Exception) {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("كشف ديوني", customerStatementText))
                                        Toast.makeText(context, "تم نسخ الكشف للحافظة", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DiwaniTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("customer_share_whatsapp_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("واتساب", fontWeight = FontWeight.Bold)
                            }

                            FilledTonalButton(
                                onClick = onExportPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("customer_share_pdf_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ملف PDF", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("كشف حساب", customerStatementText))
                                Toast.makeText(context, "تم نسخ تفاصيل الكشف للحافظة", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("customer_copy_statement_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("نسخ ملخص الكشف")
                        }
                    }
                }
            }

            item(key = "details_label") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "تفاصيل الديون (${partyDebts.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            items(partyDebts, key = { it.id }) { debt ->
                val isCredit = debt.type == "credit"
                val paid = paymentsByDebt[debt.id].orEmpty().sumOf { it.amount }
                val rem = (debt.amount - paid).coerceAtLeast(0.0)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = if (isCredit) "↑ إعطاء الدين" else "↓ دين علينا",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCredit) DiwaniTeal else DiwaniRed,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = formatAmount(debt.amount, debt.currency),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "التاريخ: ${formatArabicDate(debt.date)}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (rem > 0) "المتبقي: ${formatAmount(rem, debt.currency)}" else "مسدد بالكامل ✓",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (rem > 0) (if (isCredit) DiwaniTeal else DiwaniRed) else DiwaniTeal
                            )
                        }

                        Text(
                            text = "أضيفت بتاريخ: ${formatFullArabicTimestamp(debt.date)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!debt.recordedBy.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "سجّله: ${debt.recordedBy}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (!debt.note.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ملاحظة: ${debt.note}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Customer assurance footer (Screenshot 5 bottom right)
            item(key = "assurance_footer") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "هذه بياناتك الشخصية للديون محدثة لحظة بلحظة من قِبل التاجر",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item(key = "bottom_pad") { Spacer(Modifier.height(16.dp)) }
        }
    }
}
