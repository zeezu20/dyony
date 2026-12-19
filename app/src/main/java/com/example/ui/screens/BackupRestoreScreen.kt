package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import com.example.data.BackupPreview
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.DiwaniTeal
import com.example.utils.BackupFormats
import com.example.utils.BackupStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun BackupRestoreScreen(
    importProgress: Pair<Int, Int>?,
    onSaveCsv: (onResult: (BackupStorage.SavedBackup?) -> Unit) -> Unit,
    onSaveJson: (onResult: (BackupStorage.SavedBackup?) -> Unit) -> Unit,
    onSaveZip: (onResult: (BackupStorage.SavedBackup?) -> Unit) -> Unit,
    onPreviewJsonOrCsv: (String, onReady: (BackupPreview?) -> Unit) -> Unit,
    onPreviewZip: (ByteArray, onReady: (BackupPreview?) -> Unit) -> Unit,
    onExecuteJsonOrCsvImport: (String, mode: String, onFinished: (Boolean) -> Unit) -> Unit,
    onExecuteZipImport: (ByteArray, mode: String, onFinished: (Boolean) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { onBack() }

    var readingFile by remember { mutableStateOf(false) }
    var pendingTextPayload by remember { mutableStateOf<String?>(null) }
    var pendingZipBytes by remember { mutableStateOf<ByteArray?>(null) }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var importMode by remember { mutableStateOf("merge") }
    var lastSaved by remember { mutableStateOf<BackupStorage.SavedBackup?>(null) }
    var exporting by remember { mutableStateOf(false) }

    fun shareSaved(saved: BackupStorage.SavedBackup) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = saved.mimeType
                putExtra(Intent.EXTRA_STREAM, saved.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة النسخة الاحتياطية"))
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر مشاركة الملف: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun handleSaved(saved: BackupStorage.SavedBackup?, label: String) {
        exporting = false
        if (saved == null) {
            Toast.makeText(context, "تعذر حفظ النسخة الاحتياطية ($label) على الجهاز", Toast.LENGTH_LONG).show()
        } else {
            lastSaved = saved
            Toast.makeText(
                context,
                "تم حفظ نسخة $label داخل الجهاز:\n${saved.displayLocation}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || readingFile) return@rememberLauncherForActivityResult
        readingFile = true
        scope.launch {
            try {
                val picked = withContext(Dispatchers.IO) { readPickedBackup(context, uri) }
                when (picked) {
                    PickedBackup.Empty -> {
                        readingFile = false
                        Toast.makeText(context, "الملف المختار فارغ", Toast.LENGTH_SHORT).show()
                    }
                    PickedBackup.TooLarge -> {
                        readingFile = false
                        Toast.makeText(
                            context,
                            "حجم الملف كبير جدًا لاستيراده على هذا الجهاز",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    PickedBackup.Error -> {
                        readingFile = false
                        Toast.makeText(context, "حدث خطأ أثناء فتح الملف", Toast.LENGTH_SHORT).show()
                    }
                    is PickedBackup.Bytes -> {
                        val bytes = picked.bytes
                        if (BackupFormats.isZip(bytes)) {
                            onPreviewZip(bytes) { parsed ->
                                readingFile = false
                                if (parsed == null) {
                                    Toast.makeText(
                                        context,
                                        "تعذر قراءة أرشيف ZIP. تأكد أنه نسخة احتياطية من ديوني أو أن حجمه مناسب",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    pendingZipBytes = bytes
                                    pendingTextPayload = null
                                    preview = parsed
                                }
                            }
                        } else if (bytes.size > MAX_TEXT_BACKUP_BYTES) {
                            readingFile = false
                            Toast.makeText(
                                context,
                                "الملف النصي كبير جدًا. اختر ملف نسخة احتياطية أصغر",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val content = withContext(Dispatchers.IO) {
                                try {
                                    BackupFormats.decodeText(bytes)
                                } catch (_: OutOfMemoryError) {
                                    ""
                                } catch (_: Exception) {
                                    ""
                                }
                            }
                            if (content.isBlank()) {
                                readingFile = false
                                Toast.makeText(context, "الملف المختار فارغ", Toast.LENGTH_SHORT).show()
                            } else {
                                onPreviewJsonOrCsv(content) { parsed ->
                                    readingFile = false
                                    if (parsed == null) {
                                        Toast.makeText(
                                            context,
                                            "تعذر قراءة الملف. تأكد أنه ملف JSON أو CSV/Excel من تطبيق ديوني",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        pendingTextPayload = content
                                        pendingZipBytes = null
                                        preview = parsed
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                readingFile = false
                Toast.makeText(context, "حدث خطأ أثناء فتح الملف", Toast.LENGTH_SHORT).show()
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

            // Export Section — saves directly inside the device (Downloads/ديوني)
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
                        text = "تُحفظ النسخة مباشرة داخل الجهاز في مجلد «التنزيلات/ديوني» — بدون الحاجة لإرسالها لأي شخص. يمكنك مشاركتها لاحقاً إن أردت.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            if (!exporting) {
                                exporting = true
                                onSaveCsv { saved -> handleSaved(saved, "Excel CSV") }
                            }
                        },
                        enabled = !exporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_csv_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("حفظ نسخة Excel (.csv) على الجهاز")
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!exporting) {
                                exporting = true
                                onSaveJson { saved -> handleSaved(saved, "JSON") }
                            }
                        },
                        enabled = !exporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_backup_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.DataObject, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("حفظ نسخة JSON الشاملة (.json) على الجهاز")
                    }

                    OutlinedButton(
                        onClick = {
                            if (!exporting) {
                                exporting = true
                                onSaveZip { saved -> handleSaved(saved, "كاملة مع الصور") }
                            }
                        },
                        enabled = !exporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("export_zip_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null)
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text("حفظ نسخة كاملة مع صور المرفقات (.zip)")
                    }

                    lastSaved?.let { saved ->
                        Surface(
                            color = DiwaniTeal.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth().testTag("last_saved_backup_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(DiwaniSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)
                            ) {
                                Text(
                                    text = "تم الحفظ داخل الجهاز ✓",
                                    fontWeight = FontWeight.Bold,
                                    color = DiwaniTeal,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = saved.displayLocation,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = { shareSaved(saved) },
                                    modifier = Modifier
                                        .heightIn(min = DiwaniSizes.touchTarget)
                                        .testTag("share_saved_backup_btn")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(DiwaniSpacing.sm))
                                    Text("مشاركة الملف")
                                }
                            }
                        }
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
                        text = "يدعم الاستيراد ملفات CSV / Excel (.csv) وملفات JSON والنسخة الكاملة (.zip)، سواء من داخل الجهاز أو من ملف مشترك.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.ms-excel",
                                    "application/json",
                                    "text/json",
                                    "text/plain",
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "*/*"
                                )
                            )
                        },
                        enabled = !readingFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("select_backup_file_btn"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(
                            if (readingFile) "جاري قراءة الملف..." else "اختيار ملف النسخة الاحتياطية (CSV / JSON / ZIP)",
                            maxLines = 2
                        )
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
                        if (info.attachmentsCount > 0) {
                            Text(
                                text = "صور المرفقات: ${info.attachmentsCount}",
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
                                    pendingZipBytes = null
                                },
                                modifier = Modifier.weight(1f).heightIn(min = DiwaniSizes.touchTarget)
                            ) {
                                Text("إلغاء")
                            }
                            Button(
                                onClick = {
                                    val zipBytes = pendingZipBytes
                                    val textPayload = pendingTextPayload
                                    if (zipBytes != null) {
                                        onExecuteZipImport(zipBytes, importMode) { success ->
                                            Toast.makeText(
                                                context,
                                                if (success) "تم استيراد النسخة الكاملة بنجاح ✓" else "فشل استيراد النسخة",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            if (success) {
                                                preview = null
                                                pendingZipBytes = null
                                            }
                                        }
                                    } else if (textPayload != null) {
                                        onExecuteJsonOrCsvImport(textPayload, importMode) { success ->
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


private const val MAX_BACKUP_FILE_BYTES = 48L * 1024 * 1024
private const val MAX_TEXT_BACKUP_BYTES = 16L * 1024 * 1024

private sealed interface PickedBackup {
    data class Bytes(val bytes: ByteArray) : PickedBackup
    data object Empty : PickedBackup
    data object TooLarge : PickedBackup
    data object Error : PickedBackup
}

private fun readPickedBackup(context: Context, uri: Uri): PickedBackup {
    return try {
        val input = context.contentResolver.openInputStream(uri) ?: return PickedBackup.Error
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > MAX_BACKUP_FILE_BYTES) return PickedBackup.TooLarge
                out.write(buffer, 0, read)
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) PickedBackup.Empty else PickedBackup.Bytes(bytes)
        }
    } catch (_: OutOfMemoryError) {
        PickedBackup.TooLarge
    } catch (_: Exception) {
        PickedBackup.Error
    }
}
