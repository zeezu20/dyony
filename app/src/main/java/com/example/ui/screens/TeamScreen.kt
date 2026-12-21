package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TeamMember
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.tr

@Composable
fun TeamScreen(
    teamMembers: List<TeamMember>,
    activeTeamMember: TeamMember?,
    onAddMember: (name: String, email: String, role: String) -> Unit,
    onUpdateMember: (TeamMember) -> Unit,
    onDeleteMember: (TeamMember) -> Unit,
    onSetActiveMember: (Int?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var showMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<TeamMember?>(null) }
    var memberToDelete by remember { mutableStateOf<TeamMember?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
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
                    .testTag("team_list"),
                contentPadding = PaddingValues(DiwaniSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                item(key = "team_header") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(DiwaniSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("إدارة فريق العمل", "Team management"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = tr("حدّد المسجّل النشط الآن ليظهر اسمه (سجّله: فلان) تلقائياً بجانب كل دين أو دفعة جديدة.", "Set the active recorder so their name (recorded by: X) appears automatically next to every new debt or payment."),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Owner (Default Account) card
                item(key = "owner_card") {
                    val isOwnerActive = activeTeamMember == null
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            if (isOwnerActive) 1.5.dp else 1.dp,
                            if (isOwnerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DiwaniSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                ) {
                                    Text(
                                        text = tr("المالك (الافتراضي)", "Owner (default)"),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = tr("مدير", "Admin"),
                                        tint = DiwaniGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = tr("مدير النظام الرئيسي", "Main system admin"),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isOwnerActive) {
                                Surface(
                                    color = DiwaniTeal.copy(alpha = 0.14f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = tr("نشط حالياً", "Active now"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DiwaniTeal,
                                        modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.sm)
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSetActiveMember(null) },
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(tr("تفعيل", "Activate"))
                                }
                            }
                        }
                    }
                }

                // Team members list
                items(teamMembers, key = { it.id }) { member ->
                    val isAdmin = member.role == "admin"
                    val isActive = member.isActive
                    val accent = if (isAdmin) MaterialTheme.colorScheme.primary else DiwaniTeal

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("team_member_card_${member.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            if (isActive) 1.5.dp else 1.dp,
                            if (isActive) accent else MaterialTheme.colorScheme.outlineVariant
                        )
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
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = member.name.trim().firstOrNull()?.toString() ?: "؟",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                                    ) {
                                        Text(
                                            text = member.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isAdmin) {
                                            Surface(
                                                color = DiwaniGold.copy(alpha = 0.16f),
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = tr("مدير", "Admin"),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DiwaniGold,
                                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                                )
                                            }
                                        } else {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = tr("عضو", "Member"),
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = DiwaniSpacing.sm, vertical = DiwaniSpacing.xs)
                                                )
                                            }
                                        }
                                    }

                                    if (member.email.isNotBlank()) {
                                        Text(
                                            text = member.email,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        editingMember = member
                                        showMemberDialog = true
                                    },
                                    modifier = Modifier.size(DiwaniSizes.touchTarget)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = tr("تعديل العضو", "Edit member"),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                IconButton(
                                    onClick = { memberToDelete = member },
                                    modifier = Modifier.size(DiwaniSizes.touchTarget)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = tr("حذف العضو", "Delete member"),
                                        tint = DiwaniRed
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (isActive) {
                                    Surface(
                                        color = DiwaniTeal.copy(alpha = 0.14f),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.sm),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                                        ) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = DiwaniTeal,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tr("المسجّل النشط حالياً", "Currently active recorder"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = DiwaniTeal
                                            )
                                        }
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onSetActiveMember(member.id) },
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .testTag("activate_member_btn_${member.id}"),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Icon(Icons.Default.PersonPin, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(DiwaniSpacing.sm))
                                        Text(tr("تعيين كمسجّل نشط", "Set as active recorder"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Add Member CTA
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DiwaniSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = {
                        editingMember = null
                        showMemberDialog = true
                    },
                    modifier = Modifier
                        .widthIn(max = DiwaniSizes.contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("add_team_member_btn"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(DiwaniSpacing.sm))
                    Text(tr("إضافة عضو جديد", "Add new member"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }

    if (showMemberDialog) {
        AddEditTeamMemberDialog(
            initialMember = editingMember,
            onDismiss = {
                showMemberDialog = false
                editingMember = null
            },
            onConfirm = { name, email, role ->
                val target = editingMember
                if (target == null) {
                    onAddMember(name, email, role)
                } else {
                    onUpdateMember(target.copy(name = name, email = email, role = role))
                }
                showMemberDialog = false
                editingMember = null
            }
        )
    }

    memberToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { memberToDelete = null },
            title = { Text(tr("حذف عضو من الفريق", "Remove team member"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("هل تريد حذف (${target.name}) من قائمة الفريق؟ ستبقى الديون المسجلة باسمه محفوظة في السجل.", "Delete (${target.name}) from the team list? Debts recorded under their name will remain in the records.")) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMember(target)
                        memberToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiwaniRed)
                ) {
                    Text(tr("حذف", "Delete"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToDelete = null }) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }
}

@Composable
private fun AddEditTeamMemberDialog(
    initialMember: TeamMember?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, email: String, role: String) -> Unit
) {
    var name by remember(initialMember) { mutableStateOf(initialMember?.name ?: "") }
    var email by remember(initialMember) { mutableStateOf(initialMember?.email ?: "") }
    var role by remember(initialMember) { mutableStateOf(initialMember?.role ?: "member") }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (initialMember == null) tr("إضافة عضو جديد", "Add new member") else tr("تعديل بيانات العضو", "Edit member details"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(tr("الاسم الكامل *", "Full name *")) },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(tr("يرجى إدخال اسم العضو", "Please enter the member name")) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("team_member_name_input"),
                    shape = MaterialTheme.shapes.small
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(tr("البريد الإلكتروني (اختياري)", "Email (optional)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("team_member_email_input"),
                    shape = MaterialTheme.shapes.small
                )

                Text(
                    text = tr("الدور", "Role"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    FilterChip(
                        selected = role == "member",
                        onClick = { role = "member" },
                        label = { Text(tr("عضو", "Member")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                    )
                    FilterChip(
                        selected = role == "admin",
                        onClick = { role = "admin" },
                        label = { Text(tr("مدير", "Admin")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr("العضو يمكنه تسجيل الديون وسيظهر اسمه بجانب كل دين يقوم بإضافته.", "A member can record debts, and their name appears next to every debt they add."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(DiwaniSpacing.md)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = true
                    } else {
                        onConfirm(trimmed, email.trim(), role)
                    }
                },
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("save_team_member_btn")
            ) {
                Text(if (initialMember == null) tr("إضافة العضو", "Add member") else tr("حفظ", "Save"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text(tr("إلغاء", "Cancel"))
            }
        }
    )
}
