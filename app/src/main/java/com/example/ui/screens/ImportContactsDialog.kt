package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.ContactImporter
import com.example.utils.DeviceContact
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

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
    val isArabic = LocalAppLanguage.current == AppLanguage.AR
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember { mutableStateOf(ContactImporter.hasPermission(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<DeviceContact>?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
        val activity = context.findActivity()
        permanentlyDenied = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, android.Manifest.permission.READ_CONTACTS)
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
        }
    }

    // Re-check permission when returning from system settings (ON_RESUME).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = ContactImporter.hasPermission(context)
                if (nowGranted && !hasPermission) {
                    hasPermission = true
                    permissionDenied = false
                    permanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
        title = { Text(tr("استيراد من جهات الاتصال", "Import from contacts"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                Text(
                    text = tr("تُقرأ جهات الاتصال محلياً على جهازك فقط ولا تُرسل لأي خادم. سيتم تجاهل الأرقام الموجودة مسبقاً.", "Contacts are read locally on your device only and never sent to any server. Existing numbers are skipped."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (permissionDenied) {
                    Text(
                        text = if (permanentlyDenied)
                            tr("تم رفض إذن جهات الاتصال بشكل دائم. افتح إعدادات التطبيق وفعّل «جهات الاتصال» ثم عُد إلى هنا، أو أدخل الأشخاص يدوياً.", "Contacts permission was permanently denied. Open app settings, enable Contacts, then come back — or add people manually.")
                        else
                            tr("لم يُسمح بالوصول إلى جهات الاتصال. يمكنك إدخال الأشخاص يدوياً من نافذة الإضافة.", "Access to contacts was not allowed. You can add people manually from the add window."),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("import_contacts_denied_text")
                    )
                    OutlinedButton(
                        onClick = {
                            if (permanentlyDenied) {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } else {
                                permissionDenied = false
                                permanentlyDenied = false
                                permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("import_contacts_retry_btn")
                    ) {
                        Text(if (permanentlyDenied) tr("فتح إعدادات التطبيق", "Open app settings") else tr("إعادة طلب الإذن", "Request permission again"))
                    }
                } else if (!hasPermission) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("بانتظار إذن جهات الاتصال...", "Waiting for contacts permission..."), fontSize = 13.sp)
                    }
                } else {
                    val list = contacts
                    if (list == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text(tr("جاري قراءة جهات الاتصال...", "Reading contacts..."), fontSize = 13.sp)
                        }
                    } else if (list.isEmpty()) {
                        Text(
                            text = tr("لا توجد جهات اتصال بأرقام هواتف على هذا الجهاز.", "No contacts with phone numbers on this device."),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val q = query.trim()
                        val digits = q.filter { it.isDigit() }
                        val filtered = if (q.isEmpty()) list else list.filter { c ->
                            c.name.contains(q, ignoreCase = true) ||
                                c.phone.contains(q) ||
                                c.phone.contains(q.replace(" ", "")) ||
                                (digits.isNotEmpty() && (
                                    c.phoneKey.contains(digits) ||
                                        (digits.startsWith("0") && c.phoneKey.contains(digits.substring(1)))
                                    ))
                        }

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text(tr("بحث بالاسم أو الرقم", "Search by name or number")) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contacts_search_field")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val allFilteredSelected = filtered.isNotEmpty() &&
                                filtered.all { it.phoneKey in selected }
                            TextButton(
                                onClick = {
                                    val filteredKeys = filtered.map { it.phoneKey }.toSet()
                                    selected = if (allFilteredSelected) {
                                        selected - filteredKeys
                                    } else {
                                        selected + filteredKeys
                                    }
                                },
                                enabled = filtered.isNotEmpty(),
                                modifier = Modifier.testTag("import_contacts_select_all_btn")
                            ) {
                                Text(if (allFilteredSelected) tr("إلغاء تحديد المعروض", "Clear shown") else tr("تحديد المعروض", "Select shown"))
                            }
                            Text(
                                text = tr(
                                    "المحدد: ${filtered.count { it.phoneKey in selected }} من ${filtered.size}",
                                    "Selected: ${filtered.count { it.phoneKey in selected }} of ${filtered.size}"
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (filtered.isEmpty()) {
                            Text(
                                text = tr("لا توجد نتائج مطابقة للبحث", "No matching contacts"),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = DiwaniSpacing.md),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .testTag("import_contacts_list")
                        ) {
                            items(filtered, key = { it.phoneKey }) { contact ->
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
                            if (addedCount > 0) {
                                if (isArabic) "تم استيراد $addedCount شخصاً من جهات الاتصال" else "Imported $addedCount people from contacts"
                            } else {
                                if (isArabic) "كل جهات الاتصال المختارة موجودة مسبقاً" else "All selected contacts already exist"
                            },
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
                Text(if (importing) tr("جاري الاستيراد...", "Importing...") else tr("استيراد المحدد (${selected.size})", "Import selected (${selected.size})"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !importing,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text(tr("إلغاء", "Cancel"))
            }
        }
    )
}
