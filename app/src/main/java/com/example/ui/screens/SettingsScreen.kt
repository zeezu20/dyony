package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.utils.AppRating
import com.example.utils.ScheduledReminderScheduler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.UpdateDialog
import com.example.utils.ApkDownloader
import com.example.utils.ChangelogRepository
import com.example.utils.UpdateChecker
import com.example.utils.UpdateInfo
import com.example.utils.WhatsAppHelper
import com.example.utils.BiometricLock
import com.example.utils.AppLanguage
import com.example.utils.parseDecimalInput
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settingsMap: Map<String, String>,
    onSaveSetting: (key: String, value: String) -> Unit,
    onLockAppNow: () -> Unit,
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val isArabic = LocalAppLanguage.current == AppLanguage.AR
    BackHandler { onBack() }

    // 1.097: default dark — only an explicit "false" keeps light.
    val isDarkMode = settingsMap["dark_mode"] != "false"
    val isPinEnabled = settingsMap["pin_enabled"] == "true"
    val noFridayReminders = settingsMap["no_friday_reminders"] == "true"

    var pinCodeInput by remember { mutableStateOf(settingsMap["pin_code"] ?: "") }
    var goldPriceInput by remember { mutableStateOf(settingsMap["default_gold_price"] ?: "85") }
    var exchangeRateInput by remember { mutableStateOf(settingsMap["default_exchange_rate"] ?: "1500") }
    var storeNameInput by remember { mutableStateOf(settingsMap["store_name"] ?: "") }
    var templateInput by remember { mutableStateOf(settingsMap["whatsapp_template"] ?: WhatsAppHelper.DEFAULT_TEMPLATE) }
    var showChangelog by remember { mutableStateOf(false) }
    val dailyOverdueEnabled = settingsMap[ScheduledReminderScheduler.KEY_DAILY_OVERDUE] == "true"
    val preDueEnabled = settingsMap[ScheduledReminderScheduler.KEY_PRE_DUE] == "true"
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    fun requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    fun updateScheduledSetting(key: String, value: String) {
        onSaveSetting(key, value)
        ScheduledReminderScheduler.refresh(context, settingsMap + (key to value))
        if (value == "true") requestNotificationPermissionIfNeeded()
    }
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is FragmentActivity) c = c.baseContext
        c as? FragmentActivity
    }
    var biometricActive by remember {
        mutableStateOf(settingsMap["biometric_enabled"] == "true" && BiometricLock.hasVault(context))
    }
    var showBiometricPinDialog by remember { mutableStateOf(false) }
    var biometricPinInput by remember { mutableStateOf("") }
    var biometricError by remember { mutableStateOf("") }
    var biometricBusy by remember { mutableStateOf(false) }
    var manualUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }
    val updateScope = rememberCoroutineScope()

    LaunchedEffect(settingsMap["pin_code"], settingsMap["default_gold_price"], settingsMap["default_exchange_rate"]) {
        pinCodeInput = settingsMap["pin_code"] ?: ""
        goldPriceInput = settingsMap["default_gold_price"] ?: "85"
        exchangeRateInput = settingsMap["default_exchange_rate"] ?: "1500"
    }
    LaunchedEffect(settingsMap["store_name"], settingsMap["whatsapp_template"]) {
        storeNameInput = settingsMap["store_name"] ?: ""
        templateInput = settingsMap["whatsapp_template"] ?: WhatsAppHelper.DEFAULT_TEMPLATE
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
                text = tr("الإعدادات العامة", "General Settings"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Appearance Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DiwaniSpacing.lg),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("الوضع الليلي (الداكن)", "Dark mode"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr("تغيير مظهر التطبيق إلى الألوان الداكنة", "Switch the app look to a dark palette"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = { checked ->
                            onSaveSetting("dark_mode", if (checked) "true" else "false")
                        },
                        modifier = Modifier.testTag("dark_mode_switch")
                    )
                }
            }

            // Language Card (1.099): Arabic default, English opt-in — stored in settings table.
            val currentLanguage = AppLanguage.normalize(settingsMap[AppLanguage.KEY_LANGUAGE])
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("language_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                        Text(
                            text = tr("لغة التطبيق", "App language"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr("اختر لغة الواجهة: العربية أو الإنجليزية", "Choose the interface language: Arabic or English"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        val arabicSelected = currentLanguage == AppLanguage.AR
                        val englishSelected = currentLanguage == AppLanguage.EN
                        OutlinedButton(
                            onClick = { onSaveSetting(AppLanguage.KEY_LANGUAGE, AppLanguage.AR) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("language_arabic_btn"),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (arabicSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (arabicSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(if (arabicSelected) "العربية ✓" else "العربية")
                        }
                        OutlinedButton(
                            onClick = { onSaveSetting(AppLanguage.KEY_LANGUAGE, AppLanguage.EN) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("language_english_btn"),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (englishSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (englishSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(if (englishSelected) "English ✓" else "English")
                        }
                    }
                }
            }

            // Security / PIN Card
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("قفل التطبيق برمز PIN", "App PIN lock"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = tr("طلب رمز مكوّن من 4 أرقام عند فتح التطبيق", "Require a 4-digit code when opening the app"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isPinEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    val cleanPin = pinCodeInput.filter { it.isDigit() }.take(4)
                                    val pinToUse = if (cleanPin.length == 4) cleanPin else "1234"
                                    pinCodeInput = pinToUse
                                    onSaveSetting("pin_code", pinToUse)
                                    onSaveSetting("pin_enabled", "true")
                                    if (cleanPin.length != 4) {
                                        Toast.makeText(
                                            context,
                                            "تم تفعيل القفل برمز افتراضي (1234)، يمكنك تغييره أدناه",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    onSaveSetting("pin_enabled", "false")
                                }
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    OutlinedTextField(
                        value = pinCodeInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(4)
                            pinCodeInput = filtered
                            if (filtered.length == 4) {
                                onSaveSetting("pin_code", filtered)
                            }
                        },
                        label = { Text(tr("رمز القفل (4 أرقام)", "PIN code (4 digits)")) },
                        supportingText = {
                            Text(
                                if (pinCodeInput.length == 4) tr("الرمز جاهز ومحفوظ", "PIN is ready and saved")
                                else tr("أدخل 4 أرقام لحفظ الرمز", "Enter 4 digits to save PIN")
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_code_setting_input"),
                        shape = MaterialTheme.shapes.small
                    )

                    if (isPinEnabled) {
                        OutlinedButton(
                            onClick = onLockAppNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("lock_now_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(DiwaniSpacing.sm))
                            Text(tr("قفل التطبيق الآن", "Lock app now"))
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 1.098: biometric lock (fingerprint / face) next to PIN
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("قفل التطبيق بالبصمة / الوجه", "Fingerprint / face lock"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (!isPinEnabled) tr("يتطلب تفعيل قفل PIN أولاً (يبقى PIN بديلاً دائماً)", "Enable PIN lock first (PIN stays the fallback)")
                                else tr("فتح التطبيق ببصمة الإصبع أو الوجه عبر Android Keystore", "Unlock with fingerprint or face via Android Keystore"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = biometricActive,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (!isPinEnabled) {
                                        Toast.makeText(
                                            context,
                                            if (isArabic) "فعّل قفل التطبيق برمز PIN أولاً ثم أضف البصمة" else "Enable PIN lock first, then add biometric",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else if (!BiometricLock.isBiometricAvailable(context)) {
                                        Toast.makeText(
                                            context,
                                            if (isArabic) "البصمة أو الوجه غير متاح على هذا الجهاز" else "Fingerprint or face lock is not available on this device",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        biometricPinInput = ""
                                        biometricError = ""
                                        showBiometricPinDialog = true
                                    }
                                } else {
                                    BiometricLock.disable(context)
                                    biometricActive = false
                                    onSaveSetting("biometric_enabled", "false")
                                    Toast.makeText(context, if (isArabic) "تم تعطيل القفل بالبصمة" else "Biometric lock disabled", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                    }
                }
            }

            if (showBiometricPinDialog) {
                AlertDialog(
                    onDismissRequest = { if (!biometricBusy) showBiometricPinDialog = false },
                    title = { Text(tr("تفعيل القفل بالبصمة", "Enable biometric lock")) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                            Text(
                                tr("أدخل رمز PIN الحالي للتأكيد مرة واحدة. لا يُخزَّن الرمز في خزنة البصمة — الخزنة تحتفظ فقط بقيمة عشوائية مشفرة.", "Enter current PIN to confirm once. PIN is not stored in biometric vault — vault only holds an encrypted random value."),
                                fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = biometricPinInput,
                                onValueChange = { raw ->
                                    biometricPinInput = raw.filter { it.isDigit() }.take(4)
                                    biometricError = ""
                                },
                                label = { Text(tr("رمز PIN الحالي", "Current PIN")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("biometric_pin_confirm_input"),
                                shape = MaterialTheme.shapes.small
                            )
                            if (biometricError.isNotEmpty()) {
                                Text(
                                    text = biometricError,
                                    color = DiwaniRed,
                                    fontSize = 12.sp,
                                    modifier = Modifier.testTag("biometric_pin_error")
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !biometricBusy && biometricPinInput.length == 4,
                            modifier = Modifier.testTag("biometric_enable_confirm_btn"),
                            onClick = {
                                val effectivePin = (settingsMap["pin_code"] ?: "1234")
                                    .filter { it.isDigit() }.take(4).ifEmpty { "1234" }
                                if (biometricPinInput != effectivePin) {
                                    biometricError = if (isArabic) "رمز PIN غير صحيح" else "Incorrect PIN"
                                } else if (activity == null) {
                                    biometricError = if (isArabic) "تعذر الوصول إلى النشاط" else "Activity unavailable"
                                } else {
                                    biometricBusy = true
                                    biometricError = ""
                                    BiometricLock.enable(activity) { ok, msg ->
                                        biometricBusy = false
                                        if (ok) {
                                            biometricActive = true
                                            onSaveSetting("biometric_enabled", "true")
                                            showBiometricPinDialog = false
                                            Toast.makeText(
                                                context,
                                                if (isArabic) "تم تفعيل القفل بالبصمة بنجاح" else "Biometric lock enabled successfully",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            biometricError = msg ?: (if (isArabic) "تعذر تفعيل القفل بالبصمة" else "Failed to enable biometric lock")
                                        }
                                    }
                                }
                            }
                        ) { Text(if (biometricBusy) tr("جارٍ التحقق...", "Verifying...") else tr("تفعيل", "Enable")) }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !biometricBusy,
                            onClick = { showBiometricPinDialog = false }
                        ) { Text(tr("إلغاء", "Cancel")) }
                    }
                )
            }

            // Financial Defaults Card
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
                        text = tr("القيم المالية الافتراضية", "Default financial values"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = exchangeRateInput,
                        onValueChange = { raw ->
                            exchangeRateInput = raw
                            val v = parseDecimalInput(raw)
                            if (v != null && v > 0) {
                                onSaveSetting("default_exchange_rate", raw.trim())
                            }
                        },
                        label = { Text(tr("سعر صرف الدولار الافتراضي (د.ع)", "Default US Dollar exchange rate (IQD)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_exchange_rate_input"),
                        shape = MaterialTheme.shapes.small
                    )

                    OutlinedTextField(
                        value = goldPriceInput,
                        onValueChange = { raw ->
                            goldPriceInput = raw
                            val v = parseDecimalInput(raw)
                            if (v != null && v > 0) {
                                onSaveSetting("default_gold_price", raw.trim())
                            }
                        },
                        label = { Text(tr("سعر غرام الذهب الافتراضي (دولار)", "Default gold gram price (USD)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_gold_price_input"),
                        shape = MaterialTheme.shapes.small
                    )
                }
            }

            // Cultural & Reminders Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DiwaniSpacing.lg),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("احترام يوم الجمعة", "Respect Friday"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr("تأجيل التنبيهات وتنبيه المرسل عند حلول يوم الجمعة", "Delay reminders and notify the sender on Friday"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = noFridayReminders,
                        onCheckedChange = { checked ->
                            onSaveSetting("no_friday_reminders", if (checked) "true" else "false")
                        },
                        modifier = Modifier.testTag("friday_switch")
                    )
                }
            }

            // WhatsApp reminders Card (1.098)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatsapp_settings_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Text(
                        text = tr("تذكيرات واتساب", "WhatsApp reminders"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr("اسم المتجر ورسالة التذكير التي تُرسل للعميل. المتغيرات المتاحة: {name} {balance} {currency} {store} {type} {amount} {date} {phone}", "Store name and reminder message sent to the client. Available variables: {name} {balance} {currency} {store} {type} {amount} {date} {phone}"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = storeNameInput,
                        onValueChange = { raw ->
                            storeNameInput = raw
                            onSaveSetting("store_name", raw.trim())
                        },
                        label = { Text(tr("اسم المتجر", "Store name")) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("whatsapp_store_name_input"),
                        shape = MaterialTheme.shapes.small
                    )
                    OutlinedTextField(
                        value = templateInput,
                        onValueChange = { templateInput = it },
                        label = { Text(tr("قالب رسالة التذكير", "Reminder message template")) },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("whatsapp_template_input"),
                        shape = MaterialTheme.shapes.small
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Button(
                            onClick = {
                                val t = templateInput.trim().ifEmpty { WhatsAppHelper.DEFAULT_TEMPLATE }
                                templateInput = t
                                onSaveSetting("whatsapp_template", t)
                                Toast.makeText(context, if (isArabic) "تم حفظ قالب التذكير" else "Reminder template saved", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("whatsapp_template_save_btn"),
                            shape = MaterialTheme.shapes.small
                        ) { Text(tr("حفظ القالب", "Save template")) }

                        OutlinedButton(
                            onClick = {
                                templateInput = WhatsAppHelper.DEFAULT_TEMPLATE
                                onSaveSetting("whatsapp_template", WhatsAppHelper.DEFAULT_TEMPLATE)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("whatsapp_template_reset_btn"),
                            shape = MaterialTheme.shapes.small
                        ) { Text(tr("القالب الافتراضي", "Default template")) }
                    }
                }
            }

            // 1.098: locally scheduled reminders (daily overdue + pre-due)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scheduled_reminders_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Text(
                        text = tr("الإشعارات المجدولة", "Scheduled notifications"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "تذكيرات محلية تُرسل كل صباح في الساعة 9:00 دون إنترنت، وتُستأنف تلقائياً بعد إعادة تشغيل الجهاز.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تذكير بالديون المتأخرة كل صباح",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "الديون التي مضى عليها أكثر من 90 يوماً وما زالت غير مسددة",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = dailyOverdueEnabled,
                            onCheckedChange = { checked ->
                                updateScheduledSetting(
                                    ScheduledReminderScheduler.KEY_DAILY_OVERDUE,
                                    if (checked) "true" else "false"
                                )
                            },
                            modifier = Modifier.testTag("daily_overdue_reminder_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تذكير قبل موعد الاستحقاق",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "تذكير بالديون التي يحين موعد سدادها خلال 24 ساعة",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preDueEnabled,
                            onCheckedChange = { checked ->
                                updateScheduledSetting(
                                    ScheduledReminderScheduler.KEY_PRE_DUE,
                                    if (checked) "true" else "false"
                                )
                            },
                            modifier = Modifier.testTag("pre_due_reminder_switch")
                        )
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_update_btn"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                            Text(tr("التحقق من وجود تحديث", "Check for updates"), fontWeight = FontWeight.Bold)
                            Text(
                                "يفحص أحدث إصدار على GitHub",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                updateCheckMessage = null
                                updateScope.launch {
                                    val info = UpdateChecker.checkForUpdate()
                                    if (info == null) {
                                        updateCheckMessage = "أنت تستخدم أحدث إصدار أو تعذر الاتصال"
                                    } else {
                                        manualUpdate = info
                                    }
                                }
                            },
                            modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
                        ) { Text("فحص") }
                    }
                    updateCheckMessage?.let { Text(it, fontSize = 12.sp) }
                }
            }

            AboutAppCard()

            DeveloperCard()

            // 1.098: rating + replay onboarding
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("help_and_rating_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(DiwaniSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    Text(
                        text = tr("المساعدة والتقييم", "Help & rating"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        Button(
                            onClick = { AppRating.openStore(context) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("rate_app_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(tr("قيّم التطبيق", "Rate the app"))
                        }
                        OutlinedButton(
                            onClick = onReplayOnboarding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DiwaniSizes.touchTarget)
                                .testTag("replay_onboarding_btn"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(tr("إعادة الجولة التعريفية", "Replay intro tour"))
                        }
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("changelog_btn"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DiwaniSpacing.lg),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                        Text("سجل الإصدارات", fontWeight = FontWeight.Bold)
                        Text(
                            "الإصدار الحالي: ${BuildConfig.VERSION_NAME}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = { showChangelog = true }, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                        Text("عرض")
                    }
                }
            }

            Spacer(Modifier.height(DiwaniSpacing.lg))
        }
    }

    if (showChangelog) {
        ChangelogDialog(onDismiss = { showChangelog = false })
    }
    manualUpdate?.let { info ->
        UpdateDialog(
            info = info,
            onDismiss = { manualUpdate = null },
            onUpdate = {
                ApkDownloader.download(context, info.apkUrl)
                manualUpdate = null
            }
        )
    }
}

/** Full release history bundled in the APK, newest first. */
@Composable
private fun ChangelogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { ChangelogRepository(context) }
    val entries = remember { repository.entries() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("changelog_dialog"),
        title = { Text("سجل الإصدارات", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                entries.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.xs)) {
                        Text(
                            "الإصدار ${entry.version}" + if (entry.date.isNotBlank()) " • ${entry.date}" else "",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (entry.added.isNotEmpty()) {
                            Text("إضافات:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            entry.added.forEach { Text("• $it", fontSize = 12.sp) }
                        }
                        if (entry.fixed.isNotEmpty()) {
                            Text("إصلاحات:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            entry.fixed.forEach { Text("• $it", fontSize = 12.sp) }
                        }
                        if (entry.improved.isNotEmpty()) {
                            Text("تحسينات:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            entry.improved.forEach { Text("• $it", fontSize = 12.sp) }
                        }
                    }
                }
                if (entries.isEmpty()) Text("لا توجد بيانات للإصدارات")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

/**
 * "حول التطبيق" — identity, version number and the offline/privacy promise.
 */
@Composable
private fun AboutAppCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_app_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ),
        border = BorderStroke(
            DiwaniSizes.borderWidth,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        )
    ) {
        Column(
            modifier = Modifier.padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "د",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ديوني",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr(
                            "سجلّ ديونك الشخصي — يعمل دون إنترنت",
                            "Your personal debt ledger — works offline"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    shape = CircleShape
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        modifier = Modifier.padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.xs),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            Text(
                text = tr(
                    "تطبيق لإدارة الأشخاص والديون والمصاريف والزكاة. تُحفظ كل البيانات على جهازك فقط، وقراءة الفواتير تتم محلياً دون إرسال أي شيء إلى الإنترنت.",
                    "An app for managing people, debts, expenses and zakat. All data stays on your device only, and invoice scanning runs locally without sending anything online."
                ),
                fontSize = 12.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                AboutInfoRow(
                    icon = Icons.Default.Info,
                    label = tr("رقم الإصدار", "Version"),
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    valueTag = "app_version_text"
                )
                AboutInfoRow(
                    icon = Icons.Default.DocumentScanner,
                    label = tr("قراءة الفواتير", "Invoice scanning"),
                    value = tr("على الجهاز • بدون إنترنت", "On device • Offline")
                )
                AboutInfoRow(
                    icon = Icons.Default.Storage,
                    label = tr("التخزين", "Storage"),
                    value = tr("محلي على هذا الجهاز", "Local on this device")
                )
            }
        }
    }
}

/**
 * "عن المطور" — the app is completely free, for the sake of Allah,
 * and all rights are reserved to the developer AZMZ.
 */
@Composable
private fun DeveloperCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("developer_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            DiwaniSizes.borderWidth,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        )
    ) {
        Column(
            modifier = Modifier.padding(DiwaniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(DiwaniSizes.iconSm)
                )
                Text(
                    text = tr("عن المطور", "About the developer"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = tr("المطور: AZMZ", "Developer: AZMZ"),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = tr(
                    "هذا التطبيق مجاني بالكامل وهو لوجه الله تعالى؛ لا نطلب منكم سوى الدعاء لنا. جميع الحقوق محفوظة للمطور AZMZ.",
                    "This app is completely free and dedicated for the sake of Allah. We only ask for your prayers. All rights reserved © AZMZ."
                ),
                fontSize = 12.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AboutInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    valueTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End
        )
    }
}
