package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatIqd
import com.example.ui.components.formatRelativeDaysArabic
import com.example.ui.components.formatUsd
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniTeal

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

    val darkHero = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val heroStart = if (darkHero) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary
    val heroEnd = if (darkHero) MaterialTheme.colorScheme.surfaceVariant else Color(0xFF082823)
    val heroText = if (darkHero) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFFFFFDF8)
    val heroMuted = heroText.copy(alpha = 0.72f)
    val positive = if (darkHero) Color(0xFF9AE6C9) else Color(0xFFA7E8CF)
    val negative = if (darkHero) Color(0xFFF3A9A4) else Color(0xFFF7B4AE)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary_balance_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(heroStart, heroEnd)))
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
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "صافي الرصيد",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = heroMuted
                    )
                    Surface(
                        color = Color.White.copy(alpha = if (darkHero) 0.10f else 0.14f),
                        shape = RoundedCornerShape(30.dp)
                    ) {
                        Text(
                            text = "محفظة الديون",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = signedAmount(kotlin.math.abs(netUsd), "USD", netUsd),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (netUsd == 0.0) heroText else if (netUsd > 0) positive else negative,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (netIqd != 0.0) {
                        Text(
                            text = signedAmount(kotlin.math.abs(netIqd), "IQD", netIqd),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (netIqd > 0) positive else negative
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryHeroColumn(
                        label = "لنا",
                        caption = "إعطاء الدين",
                        usd = creditRemUsd,
                        iqd = creditRemIqd,
                        accent = positive,
                        textColor = heroText,
                        mutedColor = heroMuted,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryHeroColumn(
                        label = "علينا",
                        caption = "تسديد الدين",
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
                        text = "إجمالي المسدد: ${formatUsd(paidUsd)}" +
                            if (paidIqd > 0) " • ${formatIqd(paidIqd)}" else "",
                        fontSize = 10.sp,
                        color = heroMuted
                    )
                }
            }
        }
    }
}

private fun signedAmount(amount: Double, currency: String, signedValue: Double): String {
    val formatted = formatAmount(amount, currency)
    return when {
        signedValue > 0 -> "$formatted لنا"
        signedValue < 0 -> "$formatted علينا"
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
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("expand_party_btn_${party.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "طي التفاصيل" else "عرض سريع",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                        if (summary.hasOverdue) {
                            Surface(
                                color = DiwaniRed.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "متأخر",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DiwaniRed,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val balanceLabel = buildList {
                        if (summary.netUsd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netUsd), "USD") + if (summary.netUsd > 0) " لنا" else " علينا")
                        }
                        if (summary.netIqd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netIqd), "IQD") + if (summary.netIqd > 0) " لنا" else " علينا")
                        }
                    }.ifEmpty { listOf("خالص") }.joinToString(" • ")

                    Text(
                        text = "الرصيد الصافي: $balanceLabel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = avatarColor
                    )

                    if (showPaymentSummary) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = DiwaniTeal.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, DiwaniTeal.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = "إعطاء الدين: ${summary.creditCount}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DiwaniTeal,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                color = DiwaniRed.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, DiwaniRed.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = "تسديد الدين: ${summary.paymentsCount}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DiwaniRed,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = party.name.trim().firstOrNull()?.toString() ?: "؟",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (summary.partyDebts.isEmpty()) {
                        Text(
                            text = "لا توجد معاملات مسجلة بعد",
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
                                Text(
                                    text = formatAmount(if (rem > 0) rem else d.amount, d.currency) +
                                        if (rem == 0.0) " ✓" else "",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCredit) DiwaniTeal else DiwaniRed
                                )
                            }
                        }
                        if (summary.partyDebts.size > 3) {
                            Text(
                                text = "عرض جميع المعاملات (${summary.partyDebts.size})...",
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = party.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val balanceText = buildList {
                        if (summary.netUsd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netUsd), "USD") + if (summary.netUsd > 0) " (لنا)" else " (علينا)")
                        }
                        if (summary.netIqd != 0.0) {
                            add(formatAmount(kotlin.math.abs(summary.netIqd), "IQD") + if (summary.netIqd > 0) " (لنا)" else " (علينا)")
                        }
                    }.ifEmpty { listOf("0 (خالص)") }.joinToString(" • ")

                    Text(
                        text = "الرصيد الصافي: $balanceText",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = balanceColor
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "عدد الديون: ${summary.totalDebtsCount}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "تاريخ الإضافة: ${formatArabicDate(party.createdAt)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = if (summary.lastPaymentDate != null)
                            "آخر دفعة: ${formatRelativeDaysArabic(summary.lastPaymentDate)}"
                        else
                            "لا توجد دفعات بعد",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (summary.lastPaymentDate != null) DiwaniTeal else DiwaniRed.copy(alpha = 0.8f)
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
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PersonCardActionPill(
                    icon = Icons.Default.Add,
                    label = "دين جديد",
                    tint = DiwaniTeal,
                    onClick = onAddDebt,
                    modifier = Modifier.testTag("quick_add_debt_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.Visibility,
                    label = "عرض الديون",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onViewDebts,
                    modifier = Modifier.testTag("quick_view_debts_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.Share,
                    label = "رابط الديون",
                    tint = Color(0xFF0284C7),
                    onClick = onShareLink,
                    modifier = Modifier.testTag("quick_share_link_${party.id}")
                )
                PersonCardActionPill(
                    icon = Icons.Default.DeleteOutline,
                    label = "حذف",
                    tint = DiwaniRed,
                    onClick = onSoftDelete,
                    modifier = Modifier.testTag("quick_delete_party_${party.id}")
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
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
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
    }
}
