package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Debt
import com.example.data.Party
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatFullArabicTimestamp
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr

private enum class TrashTab { DEBTS, PARTIES }

@Composable
fun TrashScreen(
    deletedDebts: List<Debt>,
    deletedParties: List<Party>,
    allPartiesIncludingDeleted: List<Party>,
    onRestoreDebt: (Debt) -> Unit,
    onPermanentDeleteDebt: (Debt) -> Unit,
    onRestoreParty: (Party) -> Unit,
    onPermanentDeleteParty: (Party) -> Unit,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val isArabic = LocalAppLanguage.current == AppLanguage.AR

    var activeTab by remember { mutableStateOf(TrashTab.DEBTS) }
    var debtToPermanentDelete by remember { mutableStateOf<Debt?>(null) }
    var partyToPermanentDelete by remember { mutableStateOf<Party?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    val partyNameMap = remember(allPartiesIncludingDeleted) {
        allPartiesIncludingDeleted.associate { it.id to it.name }
    }
    val totalCount = deletedDebts.size + deletedParties.size

    Column(modifier = Modifier.fillMaxSize()) {
        // Trash header: error surface with AA-safe onError text (1.097)
        Surface(
            color = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.onError.copy(alpha = 0.12f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.size(DiwaniSizes.avatar)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onError
                                )
                            }
                        }
                        Column {
                            Text(
                                text = tr("سلة المحذوفات", "Trash"),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onError
                            )
                            Text(
                                text = tr("$totalCount عنصر محذوف", "$totalCount deleted items"),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onError.copy(alpha = 0.88f)
                            )
                        }
                    }

                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(DiwaniSizes.touchTarget)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onError.copy(alpha = 0.12f))
                            .testTag("trash_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = tr("إغلاق سلة المحذوفات", "Close trash"),
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.onError.copy(alpha = 0.08f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr("يمكنك استعادة الديون أو الأشخاص المحذوفين، أو حذفهم نهائياً", "You can restore deleted debts or people, or delete them permanently"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onError
                        )
                    }
                }
            }
        }

        // Tabs: Debts (N) | People (M)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TabItemButton(
                    selected = activeTab == TrashTab.DEBTS,
                    title = tr("الديون (${deletedDebts.size})", "Debts (${deletedDebts.size})"),
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    onClick = { activeTab = TrashTab.DEBTS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trash_debts_tab")
                )
                TabItemButton(
                    selected = activeTab == TrashTab.PARTIES,
                    title = tr("الأشخاص (${deletedParties.size})", "People (${deletedParties.size})"),
                    icon = Icons.Default.People,
                    onClick = { activeTab = TrashTab.PARTIES },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trash_parties_tab")
                )
            }
        }

        // Content List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = DiwaniSizes.contentMaxWidth)
                    .fillMaxSize()
                    .testTag("trash_list"),
                contentPadding = PaddingValues(DiwaniSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                if (activeTab == TrashTab.DEBTS) {
                    if (deletedDebts.isEmpty()) {
                        item(key = "empty_debts") {
                            EmptyTrashCard(tr("لا توجد ديون محذوفة", "No deleted debts"))
                        }
                    } else {
                        items(deletedDebts, key = { it.id }) { debt ->
                            val isCredit = debt.type == "credit"
                            val personName = partyNameMap[debt.partyId] ?: tr("غير معروف", "Unknown")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trash_debt_card_${debt.id}"),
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
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.14f),
                                            shape = MaterialTheme.shapes.small,
                                            border = BorderStroke(
                                                DiwaniSizes.borderWidth,
                                                (if (isCredit) DiwaniTeal else DiwaniRed).copy(alpha = 0.35f)
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.xs),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                            ) {
                                                Icon(
                                                    imageVector = if (isCredit) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                    contentDescription = null,
                                                    tint = if (isCredit) DiwaniTeal else DiwaniRed,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = tr(if (isCredit) "إعطاء الدين" else "دين علينا", if (isCredit) "Loan given" else "Debt by us"),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isCredit) DiwaniTeal else DiwaniRed
                                                )
                                            }
                                        }

                                        Surface(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = formatAmount(debt.amount, debt.currency),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.xs)
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = personName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(DiwaniSpacing.md),
                                            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                            ) {
                                                Icon(
                                                    Icons.Default.CalendarMonth,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = tr("التاريخ: ${formatArabicDate(debt.date)}", "Date: ${formatArabicDate(debt.date)}"),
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
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = tr("تاريخ الإضافة: ${formatFullArabicTimestamp(debt.date)}", "Added on: ${formatFullArabicTimestamp(debt.date)}"),
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                            ) {
                                                Icon(
                                                    Icons.Default.AccountCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = tr("سجّله: ${debt.recordedBy ?: "المالك"}", "Recorded by: ${debt.recordedBy ?: "Owner"}"),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }

                                    if (!debt.note.isNullOrBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(DiwaniSpacing.md)) {
                                                Text(
                                                    text = tr("ملاحظة", "Note"),
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = debt.note,
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                                    ) {
                                        Button(
                                            onClick = { onRestoreDebt(debt) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = DiwaniTeal,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = DiwaniSizes.touchTarget)
                                                .testTag("restore_debt_btn_${debt.id}"),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(DiwaniSpacing.sm))
                                            Text(tr("استعادة", "Restore"), fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { debtToPermanentDelete = debt },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = DiwaniRed,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = DiwaniSizes.touchTarget)
                                                .testTag("perm_delete_debt_btn_${debt.id}"),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(DiwaniSpacing.sm))
                                            Text(tr("حذف نهائي", "Delete forever"), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (deletedParties.isEmpty()) {
                        item(key = "empty_parties") {
                            EmptyTrashCard(tr("لا يوجد أشخاص محذوفون", "No deleted people"))
                        }
                    } else {
                        items(deletedParties, key = { it.id }) { party ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trash_party_card_${party.id}"),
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
                                        Box(
                                            modifier = Modifier
                                                .size(DiwaniSizes.avatar)
                                                .clip(CircleShape)
                                                .background(DiwaniRed.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = party.name.trim().firstOrNull()?.toString() ?: "؟",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = DiwaniRed
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = party.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = buildString {
                                                    if (isArabic) {
                                                        append("أضيف: ${formatArabicDate(party.createdAt)}")
                                                        if (party.deletedAt != null) {
                                                            append(" • حُذف: ${formatArabicDate(party.deletedAt)}")
                                                        }
                                                    } else {
                                                        append("Added: ${formatArabicDate(party.createdAt)}")
                                                        if (party.deletedAt != null) {
                                                            append(" • Deleted: ${formatArabicDate(party.deletedAt)}")
                                                        }
                                                    }
                                                },
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                                    ) {
                                        Button(
                                            onClick = { onRestoreParty(party) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = DiwaniTeal,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = DiwaniSizes.touchTarget)
                                                .testTag("restore_party_btn_${party.id}"),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(DiwaniSpacing.sm))
                                            Text(tr("استعادة", "Restore"), fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { partyToPermanentDelete = party },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = DiwaniRed,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = DiwaniSizes.touchTarget)
                                                .testTag("perm_delete_party_btn_${party.id}"),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(DiwaniSpacing.sm))
                                            Text(tr("حذف نهائي", "Delete forever"), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sticky Bar: Restore All & Delete All Permanently
        if (totalCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Button(
                        onClick = onRestoreAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DiwaniTeal,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("restore_all_trash_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("استعادة الكل", "Restore all"), fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { confirmEmptyTrash = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DiwaniRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("empty_trash_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("حذف الكل نهائياً", "Delete all permanently"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    debtToPermanentDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { debtToPermanentDelete = null },
            title = { Text(tr("حذف نهائي للدين", "Permanently delete debt"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("لن تتمكن من استعادة هذا الدين (${formatAmount(target.amount, target.currency)}) بعد حذفه نهائياً. هل أنت متأكد؟", "You won't be able to restore this debt (${formatAmount(target.amount, target.currency)}) after permanent deletion. Are you sure?")) },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDeleteDebt(target)
                        debtToPermanentDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) {
                    Text(tr("حذف نهائي", "Delete forever"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { debtToPermanentDelete = null }) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }

    partyToPermanentDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { partyToPermanentDelete = null },
            title = { Text(tr("تأكيد حذف الشخص", "Confirm person deletion"), fontWeight = FontWeight.Bold) },
            text = {
                Text(tr("هل أنت متأكد أنك تريد حذف (${target.name}) نهائياً؟\nسيتم حذف الشخص وجميع ديونه ودفعاته ولا يمكن التراجع عن هذا الإجراء.", "Are you sure you want to permanently delete (${target.name})?\nThe person, all their debts and payments will be deleted. This cannot be undone."))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDeleteParty(target)
                        partyToPermanentDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed),
                    modifier = Modifier.testTag("confirm_perm_delete_party_btn")
                ) {
                    Text(tr("حذف", "Delete"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { partyToPermanentDelete = null },
                    modifier = Modifier.testTag("keep_party_btn")
                ) {
                    Text(tr("إبقاء الشخص", "Keep person"))
                }
            }
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text(tr("تفريغ سلة المحذوفات", "Empty trash"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("هل أنت متأكد من حذف جميع العناصر ($totalCount) نهائياً؟ لا يمكن التراجع عن هذا الإجراء.", "Are you sure you want to permanently delete all $totalCount items? This cannot be undone.")) },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyTrash()
                        confirmEmptyTrash = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed),
                    modifier = Modifier.testTag("confirm_empty_trash_btn")
                ) {
                    Text(tr("حذف الكل نهائياً", "Delete all permanently"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }
}

@Composable
private fun TabItemButton(
    selected: Boolean,
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                modifier = Modifier.padding(vertical = DiwaniSpacing.md)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (selected) DiwaniRed else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = title,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                    color = if (selected) DiwaniRed else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(if (selected) DiwaniRed else Color.Transparent)
            )
        }
    }
}

@Composable
private fun EmptyTrashCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DiwaniSpacing.xxxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(DiwaniSizes.avatar)
            )
            Text(
                text = message,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = tr("سلة المحذوفات تحمي بياناتك من الحذف بالخطأ", "The trash protects your data from accidental deletion"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
