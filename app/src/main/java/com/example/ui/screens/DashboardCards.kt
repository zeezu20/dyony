package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import java.util.concurrent.TimeUnit
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatIqd
import com.example.ui.components.formatRelativeDaysArabic
import com.example.ui.components.formatUsd
import com.example.ui.theme.DiwaniBlue
import com.example.ui.theme.DiwaniDelay
import com.example.ui.theme.DiwaniMotion
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.tr

internal data class PartySummary(
    val party: Party,
    val netUsd: Double,
    val netIqd: Double,
    val creditCount: Int,
    val paymentsCount: Int,
    val activeCreditCount: Int,
    val activeDebitCount: Int,
    val totalDebtsCount: Int,
    val lastPaymentDate: Long?,
    val hasOverdue: Boolean,
    val hasUsdActive: Boolean,
    val hasIqdActive: Boolean,
    val partyDebts: List<Debt>
)

@Composable
internal fun DashboardSummaryCard(
    creditRemUsd: Double,
    debitRemUsd: Double,
    creditRemIqd: Double,
    debitRemIqd: Double,
    paidUsd: Double,
    paidIqd: Double
) {
    val netUsd = creditRemUsd - debitRemUsd
    val netIqd = creditRemIqd - debitRemIqd

    // 1.097 hero: dark surface gradient with a gold touch on the net balance;
    // mint/rose columns. No hex — everything comes from the theme.
    val heroStart = MaterialTheme.colorScheme.surface
    val heroEnd = MaterialTheme.colorScheme.surfaceContainerHigh
    val heroText = MaterialTheme.colorScheme.onSurface
    val heroMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val positive = MaterialTheme.colorScheme.secondary
    val negative = MaterialTheme.colorScheme.error

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary_balance_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(Brush.linearGradient(listOf(heroStart, heroEnd)))
                .border(
                    BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant),
                    MaterialTheme.shapes.large
                )
                .drawBehind {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.055f),
                        radius = size.minDimension * 0.72f,
                        center = Offset(size.width * 0.94f, size.height * 0.04f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.04f),
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.12f, size.height * 0.98f)
                    )
                }
        ) {
            Column(
                modifier = Modifier.padding(DiwaniSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.lg)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = tr("صافي الرصيد", "Net balance"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = heroMuted
                    )
                    Surface(
                        color = Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.10f else 0.14f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = tr("محفظة الديون", "Debt wallet"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroMuted,
                            modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.xs)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                    Text(
                        text = signedAmount(kotlin.math.abs(netUsd), "USD", netUsd),
                        style = MaterialTheme.typography.headlineLarge,
                        color = if (netUsd == 0.0) heroText else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (netIqd != 0.0) {
                        Text(
                            text = signedAmount(kotlin.math.abs(netIqd), "IQD", netIqd),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (netIqd > 0) positive else negative
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.lg)
                ) {
                    SummaryHeroColumn(
                        label = tr("لنا", "To us"),
                        caption = tr("إعطاء الدين", "Loans given"),
                        usd = creditRemUsd,
                        iqd = creditRemIqd,
                        accent = positive,
                        textColor = heroText,
                        mutedColor = heroMuted,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryHeroColumn(
                        label = tr("علينا", "By us"),
                        caption = tr("تسديد الدين", "Payments made"),
                        usd = debitRemUsd,
                        iqd = debitRemIqd,
                        accent = negative,
                        textColor = heroText,
                        mutedColor = heroMuted,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (paidUsd > 0 || paidIqd > 0) {
                    Text(
                        text = tr("إجمالي المسدد: ${formatUsd(paidUsd)}", "Total paid: ${formatUsd(paidUsd)}") +
                            if (paidIqd > 0) " • ${formatIqd(paidIqd)}" else "",
                        fontSize = 10.sp,
                        color = heroMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun signedAmount(amount: Double, currency: String, signedValue: Double): String {
    val formatted = formatAmount(amount, currency)
    return when {
        signedValue > 0 -> tr("$formatted لنا", "$formatted to us")
        signedValue < 0 -> tr("$formatted علينا", "$formatted by us")
        else -> formatted
    }
}

@Composable
private fun SummaryHeroColumn(
    label: String,
    caption: String,
    usd: Double,
    iqd: Double,
    accent: Color,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Text(
                text = "• $caption",
                fontSize = 9.sp,
                color = mutedColor
            )
        }
        Text(
            text = formatUsd(usd),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (iqd > 0) {
            Text(
                text = formatIqd(iqd),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DebtsTabPartyCard(
    summary: PartySummary,
    paymentsByDebt: Map<Int, List<Payment>>,
    showPaymentSummary: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit
) {
    val party = summary.party
    val nowMs = remember { System.currentTimeMillis() }
    val isSupplierParty = party.partyType == "supplier"
    val partyTypeColor = if (isSupplierParty) DiwaniRed else DiwaniTeal
    val avatarColor = when {
        summary.netUsd > 0 || summary.netIqd > 0 -> DiwaniTeal
        summary.netUsd < 0 || summary.netIqd < 0 -> DiwaniRed
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("party_card_${party.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(DiwaniSpacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("expand_party_btn_${party.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) tr("طي التفاصيل", "Collapse details") else tr("عرض سريع", "Quick view"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Text(
                            text = party.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = partyTypeColor.copy(alpha = 0.12f),
                            shape = CircleShape,
                            modifier = Modifier.testTag("party_type_badge_${party.id}")
                        ) {
                            Text(
                                text = tr(if (isSupplierParty) "مورد" else "عميل", if (isSupplierParty) "Supplier" else "Customer"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = partyTypeColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                            )
                        }
                        if (summary.hasOverdue) {
                            Surface(
                                color = DiwaniDelay.copy(alpha = 0.14f),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = tr("متأخر", "Overdue"),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DiwaniDelay,
                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                )
                            }
                        }
                    }

                    val balanceLabel = buildList {
                        if (summary.netUsd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netUsd), "USD") + if (summary.netUsd > 0) tr(" لنا", " to us") else tr(" علينا", " by us"))
                        }
                        if (summary.netIqd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netIqd), "IQD") + if (summary.netIqd > 0) tr(" لنا", " to us") else tr(" علينا", " by us"))
                        }
                    }.ifEmpty { listOf(tr("خالص", "Settled")) }.joinToString(" • ")

                    Text(
                        text = tr("الرصيد الصافي: $balanceLabel", "Net balance: $balanceLabel"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = avatarColor
                    )

                    if (showPaymentSummary) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = DiwaniTeal.copy(alpha = 0.10f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(DiwaniSizes.borderWidth, DiwaniTeal.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = tr("إعطاء الدين: ${summary.creditCount}", "Loans given: ${summary.creditCount}"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DiwaniTeal,
                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                )
                            }
                            Surface(
                                color = DiwaniRed.copy(alpha = 0.10f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(DiwaniSizes.borderWidth, DiwaniRed.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = tr("تسديد الدين: ${summary.paymentsCount}", "Payments: ${summary.paymentsCount}"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DiwaniRed,
                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(DiwaniSizes.avatar)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = party.name.trim().firstOrNull()?.toString() ?: tr("؟", "?"),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(DiwaniMotion.normal, easing = DiwaniMotion.easeOut)) +
                    expandVertically(tween(DiwaniMotion.slow, easing = DiwaniMotion.easeOut)),
                exit = fadeOut(tween(DiwaniMotion.fast, easing = DiwaniMotion.easeOut)) +
                    shrinkVertically(tween(DiwaniMotion.fast, easing = DiwaniMotion.easeOut))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = DiwaniSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (summary.partyDebts.isEmpty()) {
                        Text(
                            text = tr("لا توجد معاملات مسجلة بعد", "No transactions yet"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        summary.partyDebts.take(3).forEach { d ->
                            val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                            val rem = (d.amount - paid).coerceAtLeast(0.0)
                            val isCredit = d.type == "credit"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• ${formatArabicDate(d.date)}${if (!d.note.isNullOrBlank()) " — ${d.note}" else ""}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val debtOverdue = isCredit && rem > 0.0 && (nowMs - d.date) >= TimeUnit.DAYS.toMillis(90)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                ) {
                                    if (debtOverdue) {
                                        Surface(
                                            color = DiwaniDelay.copy(alpha = 0.16f),
                                            shape = CircleShape,
                                            modifier = Modifier.testTag("debt_overdue_badge_${d.id}")
                                        ) {
                                            Text(
                                                text = tr("متأخر", "Overdue"),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = DiwaniDelay,
                                                modifier = Modifier.padding(horizontal = DiwaniSpacing.xs, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatAmount(if (rem > 0) rem else d.amount, d.currency) +
                                            if (rem == 0.0) " ✓" else "",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCredit) DiwaniTeal else DiwaniRed
                                    )
                                }
                            }
                        }
                        if (summary.partyDebts.size > 3) {
                            Text(
                                text = tr("عرض جميع المعاملات (${summary.partyDebts.size})...", "Show all transactions (${summary.partyDebts.size})..."),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PersonsTabPartyCard(
    summary: PartySummary,
    onAddDebt: () -> Unit,
    onViewDebts: () -> Unit,
    onShareLink: () -> Unit,
    onSoftDelete: () -> Unit
) {
    val party = summary.party
    val balanceColor = when {
        summary.netUsd > 0 || summary.netIqd > 0 -> DiwaniTeal
        summary.netUsd < 0 || summary.netIqd < 0 -> DiwaniRed
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        onClick = onViewDebts,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("party_card_${party.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Text(
                            text = party.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val isSupplier = party.partyType == "supplier"
                        val typeColor = if (isSupplier) DiwaniRed else DiwaniTeal
                        Surface(
                            color = typeColor.copy(alpha = 0.12f),
                            shape = CircleShape,
                            modifier = Modifier.testTag("party_type_badge_persons_${party.id}")
                        ) {
                            Text(
                                text = tr(if (isSupplier) "مورد" else "عميل", if (isSupplier) "Supplier" else "Customer"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = typeColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                            )
                        }
                    }

                    val balanceText = buildList {
                        if (summary.netUsd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netUsd), "USD") + if (summary.netUsd > 0) tr(" (لنا)", " (to us)") else tr(" (علينا)", " (by us)"))
                        }
                        if (summary.netIqd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netIqd), "IQD") + if (summary.netIqd > 0) tr(" (لنا)", " (to us)") else tr(" (علينا)", " (by us)"))
                        }
                    }.ifEmpty { listOf(tr("0 (خالص)", "0 (settled)")) }.joinToString(" • ")

                    Text(
                        text = tr("الرصيد الصافي: $balanceText", "Net balance: $balanceText"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = balanceColor
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("عدد الديون: ${summary.totalDebtsCount}", "Debts count: ${summary.totalDebtsCount}"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr("تاريخ الإضافة: ${formatArabicDate(party.createdAt)}", "Added: ${formatArabicDate(party.createdAt)}"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = if (summary.lastPaymentDate != null)
                            tr("آخر دفعة: ${formatRelativeDaysArabic(summary.lastPaymentDate)}", "Last payment: ${formatRelativeDaysArabic(summary.lastPaymentDate)}")
                        else
                            tr("لا توجد دفعات بعد", "No payments yet"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (summary.lastPaymentDate != null) DiwaniTeal else DiwaniRed.copy(alpha = 0.8f)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(DiwaniSizes.avatar)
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
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PersonCardActionPill(
                    icon = Icons.Default.Add,
                    label = tr("دين جديد", "New debt"),
                    tint = DiwaniTeal,
                    onClick = onAddDebt,
                    modifier = Modifier.weight(1f).testTag("quick_add_debt_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.Visibility,
                    label = tr("عرض الديون", "View debts"),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onViewDebts,
                    modifier = Modifier.weight(1f).testTag("quick_view_debts_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.Share,
                    label = tr("رابط الديون", "Debts link"),
                    tint = DiwaniBlue,
                    onClick = onShareLink,
                    modifier = Modifier.weight(1f).testTag("quick_share_link_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.DeleteOutline,
                    label = tr("حذف", "Delete"),
                    tint = DiwaniRed,
                    onClick = onSoftDelete,
                    modifier = Modifier.weight(1f).testTag("quick_delete_party_${party.id}")
                )
            }
        }
    }
}

@Composable
private fun PersonCardActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs),
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = DiwaniSpacing.xs)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(DiwaniSizes.iconSm)
            )
        }
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
