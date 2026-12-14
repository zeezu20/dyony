package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.BackupPreview
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import java.io.File

private enum class PendingImportKind {
    TEXT_OR_JSON_CSV,
    SQLITE_DB3
}

@Composable
fun BackupRestoreScreen(
    importProgress: Pair<Int, Int>?,
    onExportCsvFile: (onReady: (File?) -> Unit) -> Unit,
    onExportDb3File: (onReady: (File?) -> Unit) -> Unit,
    onExportJsonFile: (onReady: (File?) -> Unit) -> Unit,
    onPreviewJsonOrCsv: (String, onReady: (BackupPreview?) -> Unit) -> Unit,
    onPreviewDb3: (Uri, onReady: (BackupPreview?) -> Unit) -> Unit,
    onExecuteJsonOrCsvImport: (String, mode: String, onFinished: (Boolean) -> Unit) -> Unit,
    onExecuteDb3Import: (Uri, mode: String, onFinished: (Boolean) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    var pendingKind by remember { mutableStateOf<PendingImportKind?>(null) }
    var pendingTextPayload by remember { mutableStateOf<String?>(null) }
    var pendingDb3Uri by remember { mutableStateOf<Uri?>(null) }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var importMode by remember { mutableStateOf("merge") }

    fun shareBackupFile(file: File?, mimeType: String, chooserTitle: String) {
        if (file == null || !file.exists()) {
            Toast.makeText(context, "تعذر إنشاء ملف النسخة الاحتياطية", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر مشاركة الملف: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val textFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            }
            if (content.isNullOrBlank()) {
                Toast.makeText(context, "الملف المختار فارغ", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            onPreviewJsonOrCsv(content) { parsed ->
                if (parsed == null) {
                    Toast.makeText(
                        context,
                        "تعذر قراءة الملف. تأكد أنه ملف JSON أو CSV من تطبيق ديوني",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    pendingKind = PendingImportKind.TEXT_OR_JSON_CSV
                    pendingTextPayload = content
                    pendingDb3Uri = null
                    preview = parsed
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "حدث خطأ أثناء فتح الملف", Toast.LENGTH_SHORT).show()
        }
    }

    val db3FilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        onPreviewDb3(uri) { parsed ->
            if (parsed == null) {
                Toast.makeText(
                    context,
                    "تعذر قراءة ملف قاعدة البيانات (.db3 / .db). تأكد من صلاحية الملف",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                pendingKind = PendingImportKind.SQLITE_DB3
                pendingDb3Uri = uri
                pendingTextPayload = null
                preview = parsed
            }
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
                text = "النسخ الاحتياطي والاستعادة",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Export Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Text(
                        text = "تصدير البيانات",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "اختر الصيغة المناسبة لحفظ نسخة احتياطية أو فتحها في Excel:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            onExportCsvFile { file ->
                                shareBackupFile(file, "text/csv", "مشاركة ملف Excel (CSV)")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_csv_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("تصدير كملف Excel (.csv)")
                    }

                    FilledTonalButton(
                        onClick = {
                            onExportDb3File { file ->
                                shareBackupFile(file, "application/octet-stream", "مشاركة قاعدة بيانات SQLite (.db3)")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_db3_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.Storage, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("تصدير كقاعدة بيانات (.db3)")
                    }

                    OutlinedButton(
                        onClick = {
                            onExportJsonFile { file ->
                                shareBackupFile(file, "application/json", "مشاركة نسخة احتياطية JSON")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_backup_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.DataObject, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("تصدير كملف JSON الشامل (.json)")
                    }
                }
            }

            // Import Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Text(
                        text = "استيراد واسترجاع البيانات",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "يدعم الاستيراد من ملفات قاعدة البيانات (.db3 / .db) أو ملفات JSON و Excel CSV.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = { db3FilePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("select_db3_file_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(DiwaniSpacing.xs))
                            Text("اختيار .db3")
                        }

                        OutlinedButton(
                            onClick = { textFilePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("select_backup_file_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(DiwaniSpacing.xs))
                            Text("اختيار JSON/CSV")
                        }
                    }
                }
            }

            if (importProgress != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(DiwaniSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        val (done, total) = importProgress
                        val pct = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        Text(
                            text = "جاري استيراد البيانات... (${(pct * 100).toInt()}%)",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Preview Card before confirming import
            preview?.let { info ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = DiwaniTeal.copy(alpha = 0.1f))
                ) {
                    Column(
                        modifier = Modifier.padding(DiwaniSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                    ) {
                        Text(
                            text = "معاينة النسخة الاحتياطية",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = DiwaniTeal
                        )
                        Text(
                            text = "المصدر / التاريخ: ${info.exportedAt}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "الأشخاص: ${info.partiesCount}  •  الديون: ${info.debtsCount}  •  الدفعات: ${info.paymentsCount}",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (info.expensesCount > 0 || info.categoriesCount > 0 || info.settingsCount > 0) {
                            Text(
                                text = "المصاريف: ${info.expensesCount}  •  التصنيفات: ${info.categoriesCount}  •  الإعدادات: ${info.settingsCount}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            FilterChip(
                                selected = importMode == "merge",
                                onClick = { importMode = "merge" },
                                label = { Text("دمج مع الحالية") },
                                modifier = Modifier.weight(1f).heightIn(min = DiwaniSizes.touchTarget)
                            )
                            FilterChip(
                                selected = importMode == "replace",
                                onClick = { importMode = "replace" },
                                label = { Text("استبدال كامل") },
                                modifier = Modifier.weight(1f).heightIn(min = DiwaniSizes.touchTarget)
                            )
                        }

                        if (importMode == "replace") {
                            Surface(
                                color = DiwaniGold.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "تحذير: وضع الاستبدال الكامل سيحذف البيانات الحالية قبل استيراد النسخة.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(DiwaniSpacing.md)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    preview = null
                                    pendingTextPayload = null
                                    pendingDb3Uri = null
                                    pendingKind = null
                                },
                                modifier = Modifier.weight(1f).heightIn(min = DiwaniSizes.touchTarget)
                            ) {
                                Text("إلغاء")
                            }
                            Button(
                                onClick = {
                                    when (pendingKind) {
                                        PendingImportKind.TEXT_OR_JSON_CSV -> {
                                            val text = pendingTextPayload ?: return@Button
                                            onExecuteJsonOrCsvImport(text, importMode) { success ->
                                                Toast.makeText(
                                                    context,
                                                    if (success) "تم استيراد البيانات بنجاح ✓" else "فشل استيراد البيانات",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                if (success) {
                                                    preview = null
                                                    pendingTextPayload = null
                                                }
                                            }
                                        }
                                        PendingImportKind.SQLITE_DB3 -> {
                                            val uri = pendingDb3Uri ?: return@Button
                                            onExecuteDb3Import(uri, importMode) { success ->
                                                Toast.makeText(
                                                    context,
                                                    if (success) "تم استيراد قاعدة البيانات بنجاح ✓" else "فشل استيراد قاعدة البيانات",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                if (success) {
                                                    preview = null
                                                    pendingDb3Uri = null
                                                }
                                            }
                                        }
                                        null -> Unit
                                    }
                                },
                                enabled = importProgress == null,
                                colors = if (importMode == "replace") {
                                    ButtonDefaults.buttonColors(containerColor = DiwaniRed, contentColor = Color.White)
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DiwaniSizes.touchTarget)
                                    .testTag("confirm_import_btn")
                            ) {
                                Text("تأكيد الاستيراد")
                            }
                        }
                    }
                }
            }
        }
    }
}
