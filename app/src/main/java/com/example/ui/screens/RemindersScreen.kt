package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.ReminderPicker
import com.example.utils.ReminderTarget
import com.example.utils.WhatsAppHelper
import com.example.utils.WhatsAppLauncher
import com.example.utils.tr

/**
 * Bulk WhatsApp reminders for customers who still owe us money:
 * sorted by balance DESC then oldest unpaid debt ASC, with per-item and bulk send.
 */
@Composable
fun RemindersScreen(
    parties: List<Party>,
    debts: List<Debt>,
    payments: List<Payment>,
    storeName: String,
    template: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    val targets = remember(parties, debts, payments) {
        ReminderPicker.pickTargets(parties, debts, payments)
    }
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    var sentIds by remember { mutableStateOf(setOf<Int>()) }

    val selectedPending = targets.filter { it.party.id in selectedIds && it.party.id !in sentIds }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = DiwaniSizes.contentMaxWidth)
                .fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(DiwaniSizes.touchTarget)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("رجوع", "Back"))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("تذكيرات واتساب", "WhatsApp reminders"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr("${targets.size} عميل عليهم رصيد مستحق • مرتّبون حسب الأعلى رصيداً", "${targets.size} customers owe • sorted by highest balance"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (targets.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DiwaniSpacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md, Alignment.CenterVertically)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = DiwaniTeal,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        tr("لا توجد مبالغ مستحقة حالياً", "No amounts due right now"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        tr("ستظهر هنا قائمة الأشخاص الذين لديهم ديون «لنا» غير مسددة بالكامل.", "People with fully unpaid «owed to us» debts will appear here."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val allSelected = targets.all { it.party.id in selectedIds }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilterChip(
                        selected = allSelected,
                        onClick = {
                            selectedIds = if (allSelected) emptySet() else targets.map { it.party.id }.toSet()
                        },
                        label = { Text(if (allSelected) tr("إلغاء تحديد الكل", "Clear all") else tr("تحديد الكل", "Select all")) },
                        modifier = Modifier
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("reminders_select_all")
                    )
                    Text(
                        text = tr("المحدد: ${selectedIds.size} • تم الفتح: ${sentIds.size}", "Selected: ${selectedIds.size} • Opened: ${sentIds.size}"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = DiwaniSpacing.lg,
                        end = DiwaniSpacing.lg,
                        top = DiwaniSpacing.sm,
                        bottom = DiwaniSpacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    items(targets, key = { it.party.id }) { target ->
                        ReminderRow(
                            target = target,
                            checked = target.party.id in selectedIds,
                            sent = target.party.id in sentIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + target.party.id else selectedIds - target.party.id
                            },
                            onSend = {
                                val ok = WhatsAppLauncher.sendReminder(
                                    context = context,
                                    party = target.party,
                                    partyDebts = debts.filter { it.partyId == target.party.id },
                                    allPayments = payments,
                                    storeName = storeName,
                                    template = template
                                )
                                if (ok) sentIds = sentIds + target.party.id
                            }
                        )
                    }
                }

                // Sticky bottom bulk action
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                    ) {
                        Button(
                            onClick = {
                                val next = selectedPending.firstOrNull() ?: return@Button
                                val ok = WhatsAppLauncher.sendReminder(
                                    context = context,
                                    party = next.party,
                                    partyDebts = debts.filter { it.partyId == next.party.id },
                                    allPayments = payments,
                                    storeName = storeName,
                                    template = template
                                )
                                if (ok) sentIds = sentIds + next.party.id
                            },
                            enabled = selectedPending.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("reminders_send_bulk_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(DiwaniSizes.iconSm)
                            )
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text(
                                if (selectedPending.isNotEmpty()) tr("إرسال عبر واتساب (${selectedPending.size} متبقي)", "Send via WhatsApp (${selectedPending.size} left)")
                                else tr("حدّد عملاء ثم أرسل التذكير", "Select customers then send reminders")
                            )
                        }
                        Text(
                            text = tr("سيفتح واتساب لكل عميل برسالة جاهزة — ارجع للتطبيق واضغط «إرسال» للعميل التالي.", "WhatsApp opens for each customer with a ready message — return to the app and tap send for the next."),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderRow(
    target: ReminderTarget,
    checked: Boolean,
    sent: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onSend: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminder_item_${target.party.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DiwaniSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag("reminder_check_${target.party.id}")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = target.party.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = target.balanceText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = DiwaniTeal,
                    modifier = Modifier.testTag("reminder_balance_${target.party.id}")
                )
                val oldest = target.oldestUnpaidDate
                val oldestText = if (oldest != null) {
                    tr("أقدم دين غير مسدد: ${formatArabicDate(oldest)}", "Oldest unpaid debt: ${formatArabicDate(oldest)}") +
                        (target.oldestUnpaidCurrency?.let { c ->
                            " • " + formatAmount(target.oldestUnpaidAmount, c)
                        } ?: "")
                } else ""
                if (oldestText.isNotEmpty()) {
                    Text(
                        text = oldestText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (sent) tr("✓ تم فتح واتساب", "✓ WhatsApp opened") else target.party.phone.ifBlank { tr("بدون رقم هاتف", "No phone number") },
                    fontSize = 11.sp,
                    color = if (sent) DiwaniTeal else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSend,
                modifier = Modifier
                    .size(DiwaniSizes.touchTarget)
                    .testTag("reminder_send_${target.party.id}")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Chat,
                    contentDescription = tr("إرسال تذكير واتساب", "Send WhatsApp reminder"),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** Default values used when the user has not customised the template/store yet. */
object WhatsAppReminderDefaults {
    const val STORE_KEY = "store_name"
    const val TEMPLATE_KEY = "whatsapp_template"
    val defaultTemplate = WhatsAppHelper.DEFAULT_TEMPLATE
    val defaultStore = WhatsAppHelper.DEFAULT_STORE_NAME
}
