package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.formatAmount
import com.example.ui.components.formatIqd
import com.example.ui.components.formatUsd
import com.example.ui.theme.DiwaniDelay
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.AgingBucketSummary
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr

internal fun LazyListScope.dashboardStatsItems(
    partiesCount: Int,
    transactionsCount: Int,
    trashCount: Int,
    creditRemUsd: Double,
    debitRemUsd: Double,
    creditRemIqd: Double,
    debitRemIqd: Double,
    givenUsd: Double,
    paidUsd: Double,
    givenIqd: Double,
    paidIqd: Double,
    topDebtors: List<PartySummary>,
    agingReport: List<AgingBucketSummary>,
    onShowOverdueOnly: () -> Unit,
    onOpenTrash: () -> Unit,
    onPartyClick: (Int) -> Unit
) {
    item(key = "stats_overview_card") {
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
                SectionStripHeader(title = tr("الإحصائيات", "Statistics"), color = MaterialTheme.colorScheme.primary)
                StatsRow(
                    icon = Icons.Default.People,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = tr("إجمالي الأشخاص", "Total people"),
                    value = partiesCount.toString(),
                    valueColor = MaterialTheme.colorScheme.primary
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StatsRow(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    iconTint = DiwaniGold,
                    label = tr("إجمالي المعاملات", "Total transactions"),
                    value = transactionsCount.toString(),
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    onClick = onOpenTrash,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_trash_row")
                ) {
                    StatsRow(
                        icon = Icons.Default.DeleteOutline,
                        iconTint = DiwaniRed,
                        label = tr("سلة المحذوفات (اضغط للفتح)", "Trash (tap to open)"),
                        value = trashCount.toString(),
                        valueColor = DiwaniRed
                    )
                }
            }
        }
    }

    item(key = "stats_aging_card") {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("aging_card"),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(DiwaniSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                SectionStripHeader(title = tr("تقرير التقادم (أعمار الديون)", "Aging report (debt ages)"), color = DiwaniGold)
                Text(
                    text = tr(
                        "الديون المستحقة «لنا» موزعة حسب عمر الدين منذ تاريخ تسجيله — كل شريحة بلون تحذيرها.",
                        "Debts owed to us, grouped by age since recording — each band in its warning color."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                agingReport.forEach { row ->
                    val bucketColor = when (row.bucket.key) {
                        "0_30" -> DiwaniTeal
                        "31_60" -> DiwaniGold
                        "61_90" -> DiwaniDelay
                        else -> DiwaniRed
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = DiwaniSpacing.xs)
                            .testTag("aging_bucket_${row.bucket.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(bucketColor)
                            )
                            Column {
                                Text(
                                    text = tr("${row.bucket.label} يوماً", "${row.bucket.label} days"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = tr("${row.count} دين نشط", "${row.count} active debts"),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (row.totalUsd > 0) {
                                Text(
                                    text = formatUsd(row.totalUsd),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = bucketColor
                                )
                            }
                            if (row.totalIqd > 0) {
                                Text(
                                    text = formatIqd(row.totalIqd),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = bucketColor
                                )
                            }
                            if (row.totalUsd == 0.0 && row.totalIqd == 0.0) {
                                Text(
                                    text = "—",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onShowOverdueOnly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("aging_show_overdue_btn"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Default.FilterAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(DiwaniSpacing.sm))
                    Text(tr("عرض المتأخرين فقط", "Show overdue only"))
                }
            }
        }
    }

    item(key = "stats_net_card") {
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
                SectionStripHeader(title = tr("الرصيد الصافي", "Net balance"), color = DiwaniTeal)

                val netTotalUsd = creditRemUsd - debitRemUsd
                val netTotalIqd = creditRemIqd - debitRemIqd
                val toUs = tr(" لنا", " to us")
                val byUs = tr(" علينا", " by us")
                val netStr = buildList {
                    if (netTotalUsd != 0.0 || netTotalIqd == 0.0) {
                        add(
                            formatAmount(kotlin.math.abs(netTotalUsd), "USD") +
                                if (netTotalUsd > 0) toUs else if (netTotalUsd < 0) byUs else ""
                        )
                    }
                    if (netTotalIqd != 0.0) {
                        add(
                            formatAmount(kotlin.math.abs(netTotalIqd), "IQD") +
                                if (netTotalIqd > 0) toUs else byUs
                        )
                    }
                }.joinToString(" • ")

                StatsRow(
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    iconTint = DiwaniTeal,
                    label = tr("الرصيد الصافي (المتبقي)", "Net balance (remaining)"),
                    value = netStr,
                    valueColor = if (netTotalUsd >= 0 && netTotalIqd >= 0) DiwaniTeal else DiwaniRed
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StatsRow(
                    icon = Icons.Default.ArrowUpward,
                    iconTint = DiwaniTeal,
                    label = tr("إعطاء الدين (إجمالي القروض)", "Loans given (total)"),
                    value = buildList {
                        if (givenUsd > 0 || givenIqd == 0.0) add(formatUsd(givenUsd))
                        if (givenIqd > 0) add(formatIqd(givenIqd))
                    }.joinToString(" • "),
                    valueColor = DiwaniTeal
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StatsRow(
                    icon = Icons.Default.ArrowDownward,
                    iconTint = DiwaniRed,
                    label = tr("تسديد الدين (إجمالي المدفوع)", "Payments (total paid)"),
                    value = buildList {
                        if (paidUsd > 0 || paidIqd == 0.0) add(formatUsd(paidUsd))
                        if (paidIqd > 0) add(formatIqd(paidIqd))
                    }.joinToString(" • "),
                    valueColor = DiwaniRed
                )
            }
        }
    }

    item(key = "stats_top_debtors") {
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
                SectionStripHeader(title = tr("أكثر المدينين", "Top debtors"), color = MaterialTheme.colorScheme.primary)

                if (topDebtors.isEmpty()) {
                    Text(
                        text = tr("لا توجد ديون نشطة مستحقة حالياً", "No active debts due right now"),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    topDebtors.forEach { d ->
                        val amtStr = buildList {
                            if (d.netUsd > 0) add(formatUsd(d.netUsd))
                            if (d.netIqd > 0) add(formatIqd(d.netIqd))
                        }.joinToString(" • ")

                        Surface(
                            onClick = { onPartyClick(d.party.id) },
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = DiwaniSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(DiwaniTeal.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = DiwaniTeal,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Text(
                                        text = d.party.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = amtStr,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = DiwaniTeal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionStripHeader(title: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun StatsRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DiwaniSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(DiwaniSizes.iconSm)
            )
            Text(
                text = label,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
