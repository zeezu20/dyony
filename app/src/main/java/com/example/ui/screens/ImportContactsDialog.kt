package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.ContactImporter
import com.example.utils.DeviceContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local-only contact picker. Requests READ_CONTACTS at runtime (only when opened),
 * lists contacts with checkboxes and imports the selected ones into Parties.
 */
@Composable
fun ImportContactsDialog(
    onDismiss: () -> Unit,
    onImport: (List<DeviceContact>, onDone: (Int) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(ContactImporter.hasPermission(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<DeviceContact>?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importing by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            permissionDenied = false
            contacts = withContext(Dispatchers.IO) { ContactImporter.readContacts(context) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!importing) onDismiss() },
        modifier = Modifier.testTag("import_contacts_dialog"),
        icon = { Icon(Icons.Default.Contacts, contentDescription = null, tint = DiwaniTeal) },
        title = { Text("استيراد من جهات الاتصال", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                Text(
                    text = "تُقرأ جهات الاتصال محلياً على جهازك فقط ولا تُرسل لأي خادم. سيتم تجاهل الأرقام الموجودة مسبقاً.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (permissionDenied) {
                    Text(
                        text = "لم يُسمح بالوصول إلى جهات الاتصال. يمكنك إدخال الأشخاص يدوياً من نافذة الإضافة.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("import_contacts_denied_text")
                    )
                    OutlinedButton(
                        onClick = {
                            permissionDenied = false
                            permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = DiwaniSizes.touchTarget)
                    ) {
                        Text("إعادة طلب الإذن")
                    }
                } else if (!hasPermission) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("بانتظار إذن جهات الاتصال...", fontSize = 13.sp)
                    }
                } else {
                    val list = contacts
                    if (list == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text("جاري قراءة جهات الاتصال...", fontSize = 13.sp)
                        }
                    } else if (list.isEmpty()) {
                        Text(
                            text = "لا توجد جهات اتصال بأرقام هواتف على هذا الجهاز.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    selected = if (selected.size == list.size) emptySet() else list.map { it.phoneKey }.toSet()
                                },
                                modifier = Modifier.testTag("import_contacts_select_all_btn")
                            ) {
                                Text(if (selected.size == list.size) "إلغاء تحديد الكل" else "تحديد الكل")
                            }
                            Text(
                                text = "المحدد: ${selected.size} من ${list.size}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .testTag("import_contacts_list")
                        ) {
                            items(list, key = { it.phoneKey }) { contact ->
                                val checked = contact.phoneKey in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("contact_row_${contact.phoneKey}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selected = if (isChecked) selected + contact.phoneKey else selected - contact.phoneKey
                                        },
                                        modifier = Modifier.testTag("contact_checkbox_${contact.phoneKey}")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = contact.phone,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val list = contacts.orEmpty()
                    val chosen = list.filter { it.phoneKey in selected }
                    if (chosen.isEmpty() || importing) return@Button
                    importing = true
                    onImport(chosen) { addedCount ->
                        importing = false
                        android.widget.Toast.makeText(
                            context,
                            if (addedCount > 0) "تم استيراد $addedCount شخصاً من جهات الاتصال"
                            else "كل جهات الاتصال المختارة موجودة مسبقاً",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        onDismiss()
                    }
                },
                enabled = selected.isNotEmpty() && !importing,
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("import_selected_contacts_btn")
            ) {
                Text(if (importing) "جاري الاستيراد..." else "استيراد المحدد (${selected.size})")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !importing,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text("إلغاء")
            }
        }
    )
}
