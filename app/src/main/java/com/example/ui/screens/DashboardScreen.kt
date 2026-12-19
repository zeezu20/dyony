package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.MainViewModel
import com.example.ui.components.formatIqd
import com.example.ui.components.formatUsd
import com.example.utils.AgingCalculator
import com.example.ui.theme.DiwaniDelay
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import java.util.concurrent.TimeUnit

private enum class DashboardTab(val label: String, val tag: String) {
    DEBTS("الديون", "tab_debts"),
    PERSONS("الأشخاص", "tab_persons"),
    STATS("الإحصائيات", "tab_stats")
}

private enum class DashboardFilter(val label: String, val tag: String) {
    ALL("الكل", "filter_all"),
    CREDIT("لنا", "filter_credit"),
    DEBIT("علينا", "filter_debit"),
    OVERDUE("متأخر", "filter_overdue"),
    SETTLED("خالص", "filter_settled")
}

private enum class SortOption(val label: String) {
    HIGHEST_BALANCE("الأعلى رصيداً"),
    LOWEST_BALANCE("الأقل رصيداً"),
    NEWEST("الأحدث إضافة"),
    ALPHABETICAL("أبجدياً (أ - ي)")
}

@Composable
fun DashboardScreen(
    parties: List<Party>,
    debts: List<Debt>,
    payments: List<Payment>,
    trashCount: Int,
    showPaymentSummary: Boolean,
    activeRecorderName: String,
    searchQuery: String,
    isDarkTheme: Boolean,
    hasPinEnabled: Boolean,
    onToggleDarkTheme: () -> Unit,
    onLockApp: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAddPartyClick: () -> Unit,
    onAddDebtClick: () -> Unit,
    onAddDebtForParty: (Int) -> Unit,
    onShareCustomerLink: (Int) -> Unit,
    onSoftDeleteParty: (Party) -> Unit,
    onOpenTrash: () -> Unit,
    onScanInvoiceClick: () -> Unit,
    onVoiceCommandParsed: (MainViewModel.ParsedVoiceResult) -> Unit,
    onPartyClick: (Int) -> Unit,
    parseVoiceText: (String) -> MainViewModel.ParsedVoiceResult
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(DashboardTab.DEBTS) }
    var activeFilter by remember { mutableStateOf(DashboardFilter.ALL) }
    var sortOption by remember { mutableStateOf(SortOption.NEWEST) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var expandedPartyIds by remember { mutableStateOf(setOf<Int>()) }
    var partyPendingTrash by remember { mutableStateOf<Party?>(null) }

    val now = remember { System.currentTimeMillis() }
    val ninetyDaysMs = TimeUnit.DAYS.toMillis(90)
    val paymentsByDebt = remember(payments) { payments.groupBy { it.debtId } }
    val agingReport = remember(debts, payments) { AgingCalculator.buildReport(debts, payments, now) }

    val metrics = remember(parties, debts, paymentsByDebt) {
        var totalGivenUsd = 0.0
        var totalPaidUsd = 0.0
        var totalGivenIqd = 0.0
        var totalPaidIqd = 0.0
        var totalCreditRemUsd = 0.0
        var totalDebitRemUsd = 0.0
        var totalCreditRemIqd = 0.0
        var totalDebitRemIqd = 0.0
        var overdueCount = 0
        var overdueUsd = 0.0
        var overdueIqd = 0.0

        val debtsByParty = debts.groupBy { it.partyId }
        val summaries = parties.map { party ->
            val pDebts = debtsByParty[party.id].orEmpty()
            var pNetUsd = 0.0
            var pNetIqd = 0.0
            var activeCredit = 0
            var activeDebit = 0
            var pCreditCount = 0
            var pPaymentsCount = 0
            var pLastPaymentDate: Long? = null
            var pHasOverdue = false
            var pHasUsd = false
            var pHasIqd = false

            for (d in pDebts) {
                val dPayments = paymentsByDebt[d.id].orEmpty()
                pPaymentsCount += dPayments.size
                for (p in dPayments) {
                    if (pLastPaymentDate == null || p.date > pLastPaymentDate) {
                        pLastPaymentDate = p.date
                    }
                }
                val paid = dPayments.sumOf { it.amount }
                val remaining = (d.amount - paid).coerceAtLeast(0.0)
                val isCredit = d.type == "credit"
                if (isCredit) {
                    pCreditCount++
                    if (d.currency == "IQD") {
                        totalGivenIqd += d.amount
                        totalPaidIqd += paid
                    } else {
                        totalGivenUsd += d.amount
                        totalPaidUsd += paid
                    }
                }

                if (remaining > 0.0) {
                    if (isCredit) activeCredit++ else activeDebit++

                    if (d.currency == "IQD") {
                        pHasIqd = true
                        if (isCredit) {
                            pNetIqd += remaining
                            totalCreditRemIqd += remaining
                        } else {
                            pNetIqd -= remaining
                            totalDebitRemIqd += remaining
                        }
                    } else {
                        pHasUsd = true
                        if (isCredit) {
                            pNetUsd += remaining
                            totalCreditRemUsd += remaining
                        } else {
                            pNetUsd -= remaining
                            totalDebitRemUsd += remaining
                        }
                    }

                    if (isCredit && (now - d.date) >= ninetyDaysMs) {
                        pHasOverdue = true
                        overdueCount++
                        if (d.currency == "IQD") overdueIqd += remaining else overdueUsd += remaining
                    }
                }
            }

            PartySummary(
                party = party,
                netUsd = pNetUsd,
                netIqd = pNetIqd,
                creditCount = pCreditCount,
                paymentsCount = pPaymentsCount,
                activeCreditCount = activeCredit,
                activeDebitCount = activeDebit,
                totalDebtsCount = pDebts.size,
                lastPaymentDate = pLastPaymentDate,
                hasOverdue = pHasOverdue,
                hasUsdActive = pHasUsd,
                hasIqdActive = pHasIqd,
                partyDebts = pDebts
            )
        }

        object {
            val summaries = summaries
            val creditRemUsd = totalCreditRemUsd
            val debitRemUsd = totalDebitRemUsd
            val creditRemIqd = totalCreditRemIqd
            val debitRemIqd = totalDebitRemIqd
            val givenUsd = totalGivenUsd
            val paidUsd = totalPaidUsd
            val givenIqd = totalGivenIqd
            val paidIqd = totalPaidIqd
            val overdueCount = overdueCount
            val overdueUsd = overdueUsd
            val overdueIqd = overdueIqd
        }
    }

    val filteredSummaries = remember(metrics.summaries, searchQuery, activeFilter, sortOption) {
        val q = searchQuery.trim().lowercase()
        val filtered = metrics.summaries.filter { item ->
            val matchesFilter = when (activeFilter) {
                DashboardFilter.ALL -> true
                DashboardFilter.CREDIT -> item.netUsd > 0 || item.netIqd > 0 || item.activeCreditCount > 0
                DashboardFilter.DEBIT -> item.netUsd < 0 || item.netIqd < 0 || item.activeDebitCount > 0
                DashboardFilter.OVERDUE -> item.hasOverdue
                DashboardFilter.SETTLED -> item.totalDebtsCount > 0 && item.activeCreditCount == 0 && item.activeDebitCount == 0
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true

            item.party.name.lowercase().contains(q) ||
                item.party.phone.lowercase().contains(q) ||
                (q == "متأخر" && item.hasOverdue) ||
                (q == "دولار" && item.hasUsdActive) ||
                (q == "دينار" && item.hasIqdActive)
        }

        when (sortOption) {
            SortOption.HIGHEST_BALANCE -> filtered.sortedByDescending {
                kotlin.math.abs(it.netUsd) * 1500.0 + kotlin.math.abs(it.netIqd)
            }
            SortOption.LOWEST_BALANCE -> filtered.sortedBy {
                kotlin.math.abs(it.netUsd) * 1500.0 + kotlin.math.abs(it.netIqd)
            }
            SortOption.NEWEST -> filtered.sortedByDescending { it.party.createdAt }
            SortOption.ALPHABETICAL -> filtered.sortedBy { it.party.name }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val transcript = matches?.firstOrNull()
            if (!transcript.isNullOrBlank()) {
                val parsed = parseVoiceText(transcript)
                if (parsed.amount != null) {
                    onVoiceCommandParsed(parsed)
                } else {
                    onSearchQueryChange(transcript)
                }
            }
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
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            // Greeting & Quick Controls Row
            item(key = "header") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = DiwaniSpacing.lg, end = DiwaniSpacing.sm, top = DiwaniSpacing.md, bottom = DiwaniSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.size(DiwaniSizes.avatar)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "د",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "مرحباً بك في تطبيق ديوني",
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "المسجّل: $activeRecorderName • ${parties.size} جهة • ${debts.size} دين",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleDarkTheme,
                                modifier = Modifier
                                    .size(DiwaniSizes.touchTarget)
                                    .testTag("quick_dark_mode_btn")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (isDarkTheme) "الوضع النهاري" else "الوضع الليلي",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(DiwaniSizes.iconSm)
                                )
                            }

                            if (hasPinEnabled) {
                                IconButton(
                                    onClick = onLockApp,
                                    modifier = Modifier
                                        .size(DiwaniSizes.touchTarget)
                                        .testTag("quick_lock_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "قفل التطبيق",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(DiwaniSizes.iconSm)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Segmented 3-Tab Switcher + Sort Button
            item(key = "tab_switcher") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DiwaniSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                        ) {
                            DashboardTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 42.dp)
                                        .testTag(tab.tag)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = tab.label,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box {
                        Surface(
                            onClick = { sortMenuExpanded = true },
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(DiwaniSizes.touchTarget)
                                .testTag("sort_toggle_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "ترتيب القائمة",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = if (sortOption == option) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                    } else null,
                                    onClick = {
                                        sortOption = option
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (activeTab == DashboardTab.STATS) {
                val topDebtors = metrics.summaries
                    .filter { it.netUsd > 0 || it.netIqd > 0 }
                    .sortedByDescending { it.netUsd * 1500.0 + it.netIqd }
                    .take(5)

                dashboardStatsItems(
                    partiesCount = parties.size,
                    transactionsCount = debts.size + payments.size,
                    trashCount = trashCount,
                    creditRemUsd = metrics.creditRemUsd,
                    debitRemUsd = metrics.debitRemUsd,
                    creditRemIqd = metrics.creditRemIqd,
                    debitRemIqd = metrics.debitRemIqd,
                    givenUsd = metrics.givenUsd,
                    paidUsd = metrics.paidUsd,
                    givenIqd = metrics.givenIqd,
                    paidIqd = metrics.paidIqd,
                    topDebtors = topDebtors,
                    agingReport = agingReport,
                    onShowOverdueOnly = {
                        activeTab = DashboardTab.DEBTS
                        activeFilter = DashboardFilter.OVERDUE
                    },
                    onOpenTrash = onOpenTrash,
                    onPartyClick = onPartyClick
                )
            } else {
                // Quick Actions placed right under tabs so they stay immediately visible above fold
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                    ) {
                        Button(
                            onClick = onAddPartyClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("add_party_action_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(DiwaniSizes.iconSm))
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text("شخص جديد")
                        }

                        FilledTonalButton(
                            onClick = onAddDebtClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("add_debt_action_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(DiwaniSizes.iconSm))
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text("دين جديد")
                        }
                    }
                }

                if (activeTab == DashboardTab.DEBTS) {
                    item(key = "summary_card") {
                        DashboardSummaryCard(
                            creditRemUsd = metrics.creditRemUsd,
                            debitRemUsd = metrics.debitRemUsd,
                            creditRemIqd = metrics.creditRemIqd,
                            debitRemIqd = metrics.debitRemIqd,
                            paidUsd = metrics.paidUsd,
                            paidIqd = metrics.paidIqd
                        )
                    }
                }

                if (metrics.overdueCount > 0) {
                    item(key = "bad_debt_banner") {
                        val overdueAmounts = buildList {
                            if (metrics.overdueUsd > 0) add(formatUsd(metrics.overdueUsd))
                            if (metrics.overdueIqd > 0) add(formatIqd(metrics.overdueIqd))
                        }.joinToString(" • ")

                        Card(
                            onClick = {
                                activeFilter = if (activeFilter == DashboardFilter.OVERDUE) {
                                    DashboardFilter.ALL
                                } else {
                                    DashboardFilter.OVERDUE
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bad_debt_banner"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = DiwaniDelay.copy(alpha = 0.10f)),
                            border = BorderStroke(DiwaniSizes.borderWidth, DiwaniDelay.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(DiwaniSpacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = "تنبيه ديون متأخرة",
                                    tint = DiwaniDelay
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "تنبيه: ${metrics.overdueCount} ديون متجاوزة 90 يوماً",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = DiwaniDelay
                                    )
                                    if (overdueAmounts.isNotEmpty()) {
                                        Text(
                                            text = "المتبقي المتأخر: $overdueAmounts (اضغط للتصفية)",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeTab == DashboardTab.DEBTS) {
                    item(key = "scan_invoice_banner_item") {
                        Surface(
                            onClick = onScanInvoiceClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_invoice_banner"),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.size(DiwaniSizes.avatar)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.DocumentScanner,
                                            contentDescription = "مسح فاتورة",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(DiwaniSizes.iconMd)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                                    Text(
                                        text = "مسح فاتورة أو وصل",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "قراءة عربية على جهازك • بدون إنترنت",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                item(key = "search_bar") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("ابحث بالاسم أو الهاتف أو (متأخر / دولار / دينار)...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث") },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.size(DiwaniSizes.touchTarget)
                                    ) {
                                        Icon(Icons.Default.Clear, contentDescription = "مسح البحث")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
                                            putExtra(RecognizerIntent.EXTRA_PROMPT, "مثال: أقرضت أحمد 100 دولار")
                                        }
                                        try {
                                            voiceLauncher.launch(intent)
                                        } catch (e: ActivityNotFoundException) {
                                            Toast.makeText(
                                                context,
                                                "ميزة الإدخال الصوتي غير مدعومة على هذا الجهاز",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .size(DiwaniSizes.touchTarget)
                                        .testTag("mic_search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "إدخال صوتي",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input")
                    )
                }

                item(key = "filter_chips") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                        items(DashboardFilter.entries, key = { it.name }) { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .testTag(filter.tag)
                            )
                        }
                    }
                }

                item(key = "parties_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeTab == DashboardTab.DEBTS)
                                "قائمة الديون (${filteredSummaries.size})"
                            else
                                "الأشخاص والجهات (${filteredSummaries.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = sortOption.label,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (filteredSummaries.isEmpty()) {
                    item(key = "empty_state") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DiwaniSpacing.xxl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PeopleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(42.dp)
                                )
                                Text(
                                    text = if (parties.isEmpty()) "لا يوجد أشخاص بعد" else "لا توجد نتائج مطابقة للبحث",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (parties.isEmpty()) "اضغط على (شخص جديد) للبدء بتسجيل الديون" else "جرّب تغيير نص البحث أو الفلتر المختار",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredSummaries, key = { it.party.id }) { summary ->
                        if (activeTab == DashboardTab.DEBTS) {
                            DebtsTabPartyCard(
                                summary = summary,
                                paymentsByDebt = paymentsByDebt,
                                showPaymentSummary = showPaymentSummary,
                                expanded = summary.party.id in expandedPartyIds,
                                onToggleExpand = {
                                    expandedPartyIds = if (summary.party.id in expandedPartyIds) {
                                        expandedPartyIds - summary.party.id
                                    } else {
                                        expandedPartyIds + summary.party.id
                                    }
                                },
                                onClick = { onPartyClick(summary.party.id) }
                            )
                        } else {
                            PersonsTabPartyCard(
                                summary = summary,
                                onAddDebt = { onAddDebtForParty(summary.party.id) },
                                onViewDebts = { onPartyClick(summary.party.id) },
                                onShareLink = { onShareCustomerLink(summary.party.id) },
                                onSoftDelete = { partyPendingTrash = summary.party }
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    partyPendingTrash?.let { target ->
        AlertDialog(
            onDismissRequest = { partyPendingTrash = null },
            title = { Text("نقل إلى سلة المحذوفات", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم نقل (${target.name}) وجميع ديونه إلى سلة المحذوفات ويمكنك استعادته لاحقاً.") },
            confirmButton = {
                Button(
                    onClick = {
                        onSoftDeleteParty(target)
                        partyPendingTrash = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) {
                    Text("نقل للسلة", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { partyPendingTrash = null }) { Text("إلغاء") }
            }
        )
    }
}
