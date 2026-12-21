package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Payment
import com.example.ui.components.formatIqd
import com.example.ui.components.formatUsd
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.AppLanguage
import com.example.utils.parseDecimalInput
import com.example.utils.LocalAppLanguage
import com.example.utils.tr

@Composable
fun ZakatScreen(
    debts: List<Debt>,
    payments: List<Payment>,
    defaultGoldPricePerGramUsd: Double,
    defaultExchangeRate: Double,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var madhhab by remember { mutableStateOf("shafai") }
    var goldPriceText by remember(defaultGoldPricePerGramUsd) {
        mutableStateOf(
            if (defaultGoldPricePerGramUsd % 1.0 == 0.0)
                defaultGoldPricePerGramUsd.toLong().toString()
            else
                defaultGoldPricePerGramUsd.toString()
        )
    }

    val safeRate = defaultExchangeRate.takeIf { it > 0 } ?: 1500.0
    val goldPriceUsd = parseDecimalInput(goldPriceText)?.takeIf { it > 0 } ?: defaultGoldPricePerGramUsd
    val nisabGrams = 85.0
    val nisabUsd = nisabGrams * goldPriceUsd

    val paymentsByDebt = remember(payments) { payments.groupBy { it.debtId } }

    val calculation = remember(debts, paymentsByDebt, madhhab, safeRate, nisabUsd) {
        var totalReceivableUsd = 0.0
        var totalPayableUsd = 0.0

        for (d in debts) {
            val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
            val remaining = (d.amount - paid).coerceAtLeast(0.0)
            if (remaining <= 0.0) continue

            val remainingInUsd = if (d.currency == "IQD") remaining / safeRate else remaining
            if (d.type == "credit") {
                totalReceivableUsd += remainingInUsd
            } else {
                totalPayableUsd += remainingInUsd
            }
        }

        val zakatableUsd = if (madhhab == "hanafi") {
            (totalReceivableUsd - totalPayableUsd).coerceAtLeast(0.0)
        } else {
            totalReceivableUsd.coerceAtLeast(0.0)
        }

        val reachedNisab = zakatableUsd >= nisabUsd && nisabUsd > 0
        val zakatDueUsd = if (reachedNisab) zakatableUsd * 0.025 else 0.0
        val zakatDueIqd = zakatDueUsd * safeRate
        val progress = if (nisabUsd > 0) (zakatableUsd / nisabUsd).toFloat().coerceIn(0f, 1f) else 0f

        object {
            val receivableUsd = totalReceivableUsd
            val payableUsd = totalPayableUsd
            val zakatableUsd = zakatableUsd
            val reachedNisab = reachedNisab
            val zakatDueUsd = zakatDueUsd
            val zakatDueIqd = zakatDueIqd
            val progress = progress
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = DiwaniSizes.contentMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.lg)
        ) {
            Text(
                text = tr("حاسبة زكاة الديون", "Debt zakat calculator"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Madhhab Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                FilterChip(
                    selected = madhhab == "shafai",
                    onClick = { madhhab = "shafai" },
                    label = { Text(tr("الشافعي / الجمهور", "Shafi'i / Jumhur")) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("shafai_tab_btn")
                )
                FilterChip(
                    selected = madhhab == "hanafi",
                    onClick = { madhhab = "hanafi" },
                    label = { Text(tr("الحنفي (خصم الديون)", "Hanafi (deduct debts)")) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("hanafi_tab_btn")
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    OutlinedTextField(
                        value = goldPriceText,
                        onValueChange = { goldPriceText = it },
                        label = { Text(tr("سعر غرام الذهب عيار 24 (بالدولار $)", "Price of 1g of 24k gold (in USD $)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gold_price_input"),
                        shape = MaterialTheme.shapes.small
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("نصاب الزكاة (85 غرام ذهب):", "Zakat nisab (85g of gold):"),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatUsd(nisabUsd),
                            fontWeight = FontWeight.Bold,
                            color = DiwaniGold
                        )
                    }

                    LinearProgressIndicator(
                        progress = { calculation.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (calculation.reachedNisab) DiwaniTeal else DiwaniGold
                    )

                    Text(
                        text = tr("نسبة بلوغ النصاب: ${(calculation.progress * 100).toInt()}%", "Nisab reached: ${(calculation.progress * 100).toInt()}%"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Breakdown card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr("الديون المرجو سدادها (لنا):", "Debts to be collected (owed to us):"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatUsd(calculation.receivableUsd), fontWeight = FontWeight.Bold, color = DiwaniTeal)
                    }

                    if (madhhab == "hanafi") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(tr("يُخصم الديون التي علينا:", "Debts we owe are deducted:"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("- ${formatUsd(calculation.payableUsd)}", fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr("الوعاء الزكوي (ما يعادل الدولار):", "Zakatable base (USD equivalent):"), fontWeight = FontWeight.SemiBold)
                        Text(formatUsd(calculation.zakatableUsd), fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Result Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = if (calculation.reachedNisab) {
                        DiwaniTeal.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Icon(
                            imageVector = if (calculation.reachedNisab) Icons.Default.CheckCircle else Icons.Default.Calculate,
                            contentDescription = null,
                            tint = if (calculation.reachedNisab) DiwaniTeal else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (calculation.reachedNisab) tr("مقدار الزكاة الواجبة (2.5%)", "Zakat due (2.5%)") else tr("لم يبلغ النصاب بعد", "Nisab not reached yet"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (calculation.reachedNisab) {
                        Text(
                            text = formatUsd(calculation.zakatDueUsd),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = DiwaniTeal
                        )
                        Text(
                            text = tr("ما يعادل: ${formatIqd(calculation.zakatDueIqd)} (بسعر صرف ${safeRate.toInt()})", "Equivalent: ${formatIqd(calculation.zakatDueIqd)} (at rate ${safeRate.toInt()})"),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = tr("تجب الزكاة عندما يبلغ صافي الديون المرجو سدادها نصاب ${formatUsd(nisabUsd)} ويحول عليها الحول.", "Zakat becomes due when net receivable debts reach ${formatUsd(nisabUsd)} and a full lunar year has passed."),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tr("يتم احتساب الديون المتبقية فقط بعد خصم الدفعات المسددة.", "Only remaining debts count, after deducting payments made."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
