package com.example.backup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import com.example.ui.theme.DiwaniGold
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing

/**
 * Backup & restore screen: create `.azm` (encrypted) or `.json` (plain)
 * backups through SAF, and restore from either, with password prompt,
 * summary confirmation and clear Arabic messages for every outcome.
 */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val viewModel: BackupViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isArabic = LocalAppLanguage.current == AppLanguage.AR
    val busy = state.operation != BackupOperation.NONE

    // While an operation is actually running, back navigation is blocked.
    BackHandler(enabled = busy) { /* no-op: execution must not be interrupted */ }

    // ---- local dialog state ------------------------------------------------------
    var showCreatePassword by remember { mutableStateOf(false) }
    var createKind by remember { mutableStateOf(BackupFileIo.BackupKind.AZM) }
    var showJsonWarning by remember { mutableStateOf(false) }
    var createPassword by remember { mutableStateOf("") }
    var createConfirm by remember { mutableStateOf("") }
    var createPasswordVisible by remember { mutableStateOf(false) }
    var createPasswordError by remember { mutableStateOf<String?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restorePasswordVisible by remember { mutableStateOf(false) }

    // ---- SAF launchers ------------------------------------------------------------
    val azmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> viewModel.onCreateUriPicked(uri) }

    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> viewModel.onCreateUriPicked(uri) }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> viewModel.onRestoreUriPicked(uri) }

    // The ViewModel asks us to open the create picker once a request is pending.
    LaunchedEffect(state.safRequest) {
        val kind = state.safRequest ?: return@LaunchedEffect
        val name = BackupFileIo.suggestedFileName(kind)
        try {
            when (kind) {
                BackupFileIo.BackupKind.AZM -> azmLauncher.launch(name)
                BackupFileIo.BackupKind.JSON -> jsonLauncher.launch(name)
            }
        } catch (e: Exception) {
            // No document provider / cancelled: wipe the pending password too.
            viewModel.onCreateUriPicked(null)
        }
        viewModel.safHandled()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // ---- header -----------------------------------------------------------------
        Surface(
            color = DiwaniGold.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DiwaniSpacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Icon(
                        imageVector = Icons.Default.Archive,
                        contentDescription = null,
                        tint = DiwaniGold
                    )
                    Column {
                        Text(
                            text = tr("النسخ الاحتياطي والاستعادة", "Backup & restore"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "حماية بياناتك بنسخة على جهازك",
                                "Keep a copy of your data on your device"
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(DiwaniSizes.touchTarget)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("رجوع", "Back"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            // ---- create card --------------------------------------------------------
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Text(
                        text = tr("إنشاء نسخة جديدة", "Create a backup"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "اختر بين نسخة مشفّرة بكلمة مرور (موصى بها) أو نسخة JSON غير مشفّرة.",
                            "Choose an encrypted backup with a password (recommended) or a plain JSON file."
                        ),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(DiwaniSpacing.sm))
                    Button(
                        onClick = {
                            createPassword = ""
                            createConfirm = ""
                            createPasswordError = null
                            createPasswordVisible = false
                            createKind = BackupFileIo.BackupKind.AZM
                            showCreatePassword = true
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_create_azm_btn")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("نسخة مشفّرة .azm", "Encrypted .azm"))
                    }
                    OutlinedButton(
                        onClick = { showJsonWarning = true },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_create_json_btn")
                    ) {
                        Text(tr("نسخة JSON غير مشفّرة", "Plain JSON backup"))
                    }
                }
            }

            // ---- restore card --------------------------------------------------------
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Text(
                        text = tr("استعادة نسخة", "Restore a backup"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "اختر ملف .azm أو .json — يُحدَّد نوعه من محتواه، ثم تُعرض معاينة قبل أي تغيير.",
                            "Pick an .azm or .json file — its type is detected from the content, and a preview is shown before anything changes."
                        ),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(DiwaniSpacing.sm))
                    OutlinedButton(
                        onClick = { openLauncher.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_btn")
                    ) {
                        Text(tr("اختيار ملف للاستعادة", "Choose file to restore"))
                    }
                }
            }

            // ---- progress ------------------------------------------------------------
            if (busy) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DiwaniSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                        Text(
                            text = when (state.operation) {
                                BackupOperation.PREPARING -> tr(
                                    "جارٍ التجهيز… قد يستغرق اشتقاق المفتاح بضع ثوانٍ",
                                    "Preparing… key derivation may take a few seconds"
                                )
                                BackupOperation.WRITING -> tr(
                                    "جارٍ الكتابة والتحقق من الملف…",
                                    "Writing and verifying the file…"
                                )
                                BackupOperation.RESTORING -> tr(
                                    "جارٍ الاستعادة… لا تُغلق التطبيق",
                                    "Restoring… do not close the app"
                                )
                                BackupOperation.NONE -> ""
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // Cancellation is offered only before the write begins.
                        if (state.operation == BackupOperation.PREPARING) {
                            TextButton(
                                onClick = { viewModel.cancelPending() },
                                modifier = Modifier.testTag("backup_cancel_btn")
                            ) {
                                Text(tr("إلغاء", "Cancel"), color = DiwaniRed)
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- create password dialog -----------------------------------------------------
    val errMinLength = tr("الحد الأدنى 8 أحرف", "Minimum 8 characters")
    val errMismatch = tr("كلمتا المرور غير متطابقتين", "Passwords do not match")
    if (showCreatePassword) {
        AlertDialog(
            onDismissRequest = { if (!busy) showCreatePassword = false },
            title = {
                Text(
                    if (createKind == BackupFileIo.BackupKind.AZM) {
                        tr("إنشاء نسخة مشفّرة", "Create encrypted backup")
                    } else {
                        tr("إنشاء نسخة", "Create backup")
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                    OutlinedTextField(
                        value = createPassword,
                        onValueChange = { createPassword = it; createPasswordError = null },
                        label = { Text(tr("كلمة المرور (8 أحرف على الأقل)", "Password (min 8 characters)")) },
                        singleLine = true,
                        visualTransformation = if (createPasswordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { createPasswordVisible = !createPasswordVisible }) {
                                Icon(
                                    imageVector = if (createPasswordVisible) Icons.Default.VisibilityOff
                                    else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.testTag("backup_password_field")
                    )
                    OutlinedTextField(
                        value = createConfirm,
                        onValueChange = { createConfirm = it; createPasswordError = null },
                        label = { Text(tr("تأكيد كلمة المرور", "Confirm password")) },
                        singleLine = true,
                        visualTransformation = if (createPasswordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        modifier = Modifier.testTag("backup_password_confirm_field")
                    )
                    createPasswordError?.let {
                        Text(it, color = DiwaniRed, fontSize = 12.sp)
                    }
                    Text(
                        text = tr(
                            "⚠️ نسيان كلمة المرور يعني عدم إمكانية استعادة النسخة إطلاقًا.",
                            "⚠️ If you forget the password, the backup can never be restored."
                        ),
                        fontSize = 12.sp,
                        color = DiwaniRed
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            createPassword.length < BackupManager.MIN_PASSWORD_LENGTH -> {
                                createPasswordError = errMinLength
                            }
                            createPassword != createConfirm -> {
                                createPasswordError = errMismatch
                            }
                            else -> {
                                viewModel.requestCreate(createKind, createPassword.toCharArray())
                                createPassword = ""
                                createConfirm = ""
                                showCreatePassword = false
                            }
                        }
                    },
                    enabled = !busy
                ) { Text(tr("إنشاء", "Create")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreatePassword = false },
                    enabled = !busy
                ) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }

    // ---- JSON warning dialog --------------------------------------------------------
    if (showJsonWarning) {
        AlertDialog(
            onDismissRequest = { if (!busy) showJsonWarning = false },
            title = { Text(tr("تحذير: ملف غير مشفّر", "Warning: unencrypted file")) },
            text = {
                Text(
                    tr(
                        "ملف JSON غير مشفّر: أي شخص يحصل عليه يقرأ كل بياناتك. لا كلمة مرور عليه.",
                        "A JSON file is not encrypted: anyone who gets it can read all your data. It has no password."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showJsonWarning = false
                        createKind = BackupFileIo.BackupKind.JSON
                        viewModel.requestCreate(BackupFileIo.BackupKind.JSON, null)
                    }
                ) { Text(tr("متابعة", "Continue")) }
            },
            dismissButton = {
                TextButton(onClick = { showJsonWarning = false }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            }
        )
    }

    // ---- restore password dialog ------------------------------------------------------
    if (state.askRestorePassword) {
        val decrypting = state.operation == BackupOperation.PREPARING
        AlertDialog(
            // The dialog stays open on a wrong password; it can only be
            // dismissed while no decryption is running.
            onDismissRequest = { if (!decrypting) viewModel.cancelRestorePassword() },
            title = { Text(tr("استعادة نسخة مشفّرة", "Restore encrypted backup")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text(tr("كلمة المرور", "Password")) },
                        singleLine = true,
                        isError = state.restorePasswordError,
                        visualTransformation = if (restorePasswordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { restorePasswordVisible = !restorePasswordVisible }) {
                                Icon(
                                    imageVector = if (restorePasswordVisible) Icons.Default.VisibilityOff
                                    else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.testTag("backup_restore_password_field")
                    )
                    if (state.restorePasswordError) {
                        Text(
                            text = tr(
                                "كلمة المرور غير صحيحة أو الملف تالف",
                                "Wrong password or corrupted file"
                            ),
                            color = DiwaniRed,
                            fontSize = 12.sp
                        )
                    }
                    if (decrypting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Text(
                                tr("جارٍ فتح الملف… بضع ثوانٍ", "Opening… a few seconds"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chars = restorePassword.toCharArray()
                        restorePassword = ""
                        viewModel.onRestorePassword(chars)
                    },
                    enabled = !decrypting && restorePassword.isNotEmpty()
                ) { Text(tr("فتح", "Open")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { restorePassword = ""; viewModel.cancelRestorePassword() },
                    enabled = !decrypting
                ) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }

    // ---- restore summary dialog --------------------------------------------------------
    state.restoreSummary?.let { summary ->
        val restoring = state.operation == BackupOperation.RESTORING
        AlertDialog(
            onDismissRequest = { if (!restoring) viewModel.cancelRestoreSummary() },
            title = { Text(tr("معاينة النسخة", "Backup preview")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                    Text(
                        text = tr("تاريخ الإنشاء: ", "Created: ") + summary.createdAtUtc,
                        fontSize = 13.sp
                    )
                    Text(
                        text = tr("إصدار التطبيق: ", "App version: ") + summary.appVersion,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(DiwaniSpacing.xs))
                    summary.counts.forEach { (table, count) ->
                        Text(
                            text = "${tableLabel(table, isArabic)}: $count",
                            fontSize = 13.sp
                        )
                    }
                    if (summary.warnings.contains(BackupWarning.ORPHAN_RELATIONS)) {
                        Spacer(Modifier.height(DiwaniSpacing.xs))
                        Text(
                            text = tr(
                                "⚠️ توجد سجلات بعلاقات غير مكتملة (دين بلا طرف…) وستُستعاد كما هي.",
                                "⚠️ Some records have incomplete relations (debt without a party…) and will be restored as-is."
                            ),
                            fontSize = 12.sp,
                            color = DiwaniRed
                        )
                    }
                    if (summary.warnings.contains(BackupWarning.ATTACHMENT_MISSING)) {
                        Spacer(Modifier.height(DiwaniSpacing.xs))
                        Text(
                            text = tr(
                                "⚠️ بعض صور المرفقات غير مضمّنة في هذه النسخة ولن تُستعاد.",
                                "⚠️ Some attachment images are not embedded in this file and will not be restored."
                            ),
                            fontSize = 12.sp,
                            color = DiwaniRed
                        )
                    }
                    if (restoring) {
                        Spacer(Modifier.height(DiwaniSpacing.sm))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Text(
                                tr("جارٍ الاستبدال داخل معاملة واحدة…", "Replacing in a single transaction…"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmRestore() },
                    enabled = !restoring,
                    modifier = Modifier.testTag("backup_confirm_restore_btn")
                ) { Text(tr("استعادة", "Restore")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.cancelRestoreSummary() },
                    enabled = !restoring
                ) { Text(tr("إلغاء", "Cancel")) }
            }
        )
    }

    // ---- error dialog -------------------------------------------------------------------
    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = { Text(tr("تعذّر إتمام العملية", "Operation failed")) },
            text = { Text(error.userMessage(isArabic)) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text(tr("حسنًا", "OK"))
                }
            }
        )
    }

    // ---- success / notice dialog ---------------------------------------------------------
    state.notice?.let { notice ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissNotice() },
            title = {
                Text(
                    when (notice) {
                        BackupNotice.CREATED -> tr("تم الإنشاء", "Created")
                        BackupNotice.RESTORED -> tr("تمت الاستعادة", "Restored")
                        BackupNotice.CANCELLED -> tr("تم الإلغاء", "Cancelled")
                    }
                )
            },
            text = {
                Text(
                    when (notice) {
                        BackupNotice.CREATED ->
                            tr("تم إنشاء النسخة الاحتياطية بنجاح ✅", "Backup created successfully ✅")
                        BackupNotice.RESTORED ->
                            tr("تمت استعادة البيانات بنجاح — الواجهة محدَّثة الآن.", "Data restored successfully — the UI is up to date.")
                        BackupNotice.CANCELLED ->
                            tr("تم إلغاء العملية — لم يتغيّر أي شيء.", "Cancelled — nothing was changed.")
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissNotice() }) {
                    Text(tr("حسنًا", "OK"))
                }
            }
        )
    }
}

/** Arabic/English label for a table key in the summary dialog. */
private fun tableLabel(table: String, isArabic: Boolean): String {
    if (!isArabic) return table
    return when (table) {
        "parties" -> "الأطراف"
        "debts" -> "الديون"
        "payments" -> "الدفعات"
        "expenses" -> "المصاريف"
        "categories" -> "التصنيفات"
        "settings" -> "الإعدادات"
        "teamMembers" -> "فريق العمل"
        else -> table
    }
}

/** Maps an internal error category to a clear Arabic/English user message. */
private fun BackupError.userMessage(isArabic: Boolean): String {
    if (!isArabic) return when (this) {
        BackupError.UNSUPPORTED_FILE, BackupError.WRONG_MAGIC_JSON ->
            "This file is not a valid backup."
        BackupError.UNSUPPORTED_AZM_VERSION, BackupError.SCHEMA_NEWER ->
            "This backup is from a newer app version — update the app first."
        BackupError.SCHEMA_OLDER ->
            "This backup uses an older, unsupported schema."
        BackupError.UNSUPPORTED_SCHEMA -> "Unsupported backup format."
        BackupError.UNSUPPORTED_KDF, BackupError.UNSUPPORTED_AEAD ->
            "This file uses unsupported encryption parameters."
        BackupError.WRONG_PASSWORD_OR_CORRUPTED ->
            "Wrong password or the file is corrupted."
        BackupError.FILE_TOO_LARGE -> "The file is too large."
        BackupError.IO_ERROR ->
            "Could not read or write the file — check free space and access permission."
        BackupError.SAF_PERMISSION -> "The app was not granted access to the file."
        BackupError.DATABASE_BUSY -> "The database is busy — try again."
        BackupError.RESTORE_FAILED -> "Restore failed — your current data was not changed."
        BackupError.ATTACHMENT_MISSING -> "Some attachments are missing."
        BackupError.INVALID_ATTACHMENT -> "An attachment in the backup file is invalid."
        else -> "The backup file is invalid or was modified."
    }
    return when (this) {
        BackupError.UNSUPPORTED_FILE, BackupError.WRONG_MAGIC_JSON ->
            "هذا الملف ليس نسخة احتياطية صالحة"
        BackupError.UNSUPPORTED_AZM_VERSION, BackupError.SCHEMA_NEWER ->
            "إصدار النسخة أحدث من التطبيق — حدّث التطبيق ثم أعد المحاولة"
        BackupError.SCHEMA_OLDER ->
            "إصدار النسخة أقدم من الإصدار الحالي وغير مدعوم"
        BackupError.UNSUPPORTED_SCHEMA -> "تنسيق النسخة غير مدعوم"
        BackupError.UNSUPPORTED_KDF, BackupError.UNSUPPORTED_AEAD ->
            "معايير التشفير في هذا الملف غير مدعومة"
        BackupError.WRONG_PASSWORD_OR_CORRUPTED ->
            "كلمة المرور غير صحيحة أو الملف تالف"
        BackupError.FILE_TOO_LARGE -> "الملف كبير جدًا"
        BackupError.IO_ERROR ->
            "تعذّر قراءة أو كتابة الملف — تحقق من المساحة المتاحة وصلاحية الوصول"
        BackupError.SAF_PERMISSION -> "لم يُمنح التطبيق صلاحية الوصول إلى الملف"
        BackupError.DATABASE_BUSY -> "قاعدة البيانات مشغولة — حاول مرة أخرى"
        BackupError.RESTORE_FAILED -> "فشلت الاستعادة — بياناتك الحالية لم تتغيّر"
        BackupError.ATTACHMENT_MISSING -> "بعض المرفقات غير موجودة"
        BackupError.INVALID_ATTACHMENT -> "مرفق داخل ملف النسخة الاحتياطية غير صالح"
        else -> "محتوى النسخة غير صالح أو تم تعديله"
    }
}
