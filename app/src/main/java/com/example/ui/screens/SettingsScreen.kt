package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.UpdateDialog
import com.example.utils.ApkDownloader
import com.example.utils.ChangelogRepository
import com.example.utils.UpdateChecker
import com.example.utils.UpdateInfo
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settingsMap: Map<String, String>,
    onSaveSetting: (key: String, value: String) -> Unit,
    onLockAppNow: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    // 1.097: default dark — only an explicit "false" keeps light.
    val isDarkMode = settingsMap["dark_mode"] != "false"
    val isPinEnabled = settingsMap["pin_enabled"] == "true"
    val noFridayReminders = settingsMap["no_friday_reminders"] == "true"

    var pinCodeInput by remember { mutableStateOf(settingsMap["pin_code"] ?: "") }
    var goldPriceInput by remember { mutableStateOf(settingsMap["default_gold_price"] ?: "85") }
    var exchangeRateInput by remember { mutableStateOf(settingsMap["default_exchange_rate"] ?: "1500") }
    var showChangelog by remember { mutableStateOf(false) }
    var manualUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }
    val updateScope = rememberCoroutineScope()

    // Keep text fields synchronized with settingsMap (e.g., after backup restore)
    LaunchedEffect(settingsMap["pin_code"], settingsMap["default_gold_price"], settingsMap["default_exchange_rate"]) {
        pinCodeInput = settingsMap["pin_code"] ?: ""
        goldPriceInput = settingsMap["default_gold_price"] ?: "85"
        exchangeRateInput = settingsMap["default_exchange_rate"] ?: "1500"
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
                text = "الإعدادات العامة",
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
                            text = "الوضع الليلي (الداكن)",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "تغيير مظهر التطبيق إلى الألوان الداكنة",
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
                                text = "قفل التطبيق برمز PIN",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "طلب رمز مكوّن من 4 أرقام عند فتح التطبيق",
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
                        label = { Text("رمز القفل (4 أرقام)") },
                        supportingText = {
                            Text(
                                if (pinCodeInput.length == 4) "الرمز جاهز ومحفوظ"
                                else "أدخل 4 أرقام لحفظ الرمز"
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
                            Text("قفل التطبيق الآن")
                        }
                    }
                }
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
                        text = "القيم المالية الافتراضية",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = exchangeRateInput,
                        onValueChange = { raw ->
                            exchangeRateInput = raw
                            val v = raw.trim().toDoubleOrNull()
                            if (v != null && v > 0) {
                                onSaveSetting("default_exchange_rate", raw.trim())
                            }
                        },
                        label = { Text("سعر صرف الدولار الافتراضي (د.ع)") },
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
                            val v = raw.trim().toDoubleOrNull()
                            if (v != null && v > 0) {
                                onSaveSetting("default_gold_price", raw.trim())
                            }
                        },
                        label = { Text("سعر غرام الذهب الافتراضي (دولار)") },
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
                            text = "احترام يوم الجمعة",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "تأجيل التنبيهات وتنبيه المرسل عند حلول يوم الجمعة",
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
                            Text("التحقق من وجود تحديث", fontWeight = FontWeight.Bold)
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
                        text = "سجلّ ديونك الشخصي — يعمل دون إنترنت",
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
                text = "تطبيق لإدارة الأشخاص والديون والمصاريف والزكاة. تُحفظ كل البيانات على جهازك فقط، وقراءة الفواتير تتم محلياً دون إرسال أي شيء إلى الإنترنت.",
                fontSize = 12.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)) {
                AboutInfoRow(
                    icon = Icons.Default.Info,
                    label = "رقم الإصدار",
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    valueTag = "app_version_text"
                )
                AboutInfoRow(
                    icon = Icons.Default.DocumentScanner,
                    label = "قراءة الفواتير",
                    value = "على الجهاز • بدون إنترنت"
                )
                AboutInfoRow(
                    icon = Icons.Default.Storage,
                    label = "التخزين",
                    value = "محلي على هذا الجهاز"
                )
            }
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
