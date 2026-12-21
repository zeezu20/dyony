package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.ui.theme.*
import com.example.utils.AppLanguage
import com.example.utils.BiometricLock
import com.example.utils.LocalAppLanguage
import com.example.utils.tr

@Composable
fun PinLockScreen(
    correctPin: String,
    onUnlocked: () -> Unit,
    biometricEnabled: Boolean = false
) {
    val effectivePin = remember(correctPin) {
        correctPin.filter { it.isDigit() }.take(4).ifEmpty { "1234" }
    }
    var pinText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var biometricError by remember { mutableStateOf("") }
    var biometricAttempt by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val isArabic = LocalAppLanguage.current == AppLanguage.AR
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is FragmentActivity) c = c.baseContext
        c as? FragmentActivity
    }

    // 1.098: try fingerprint/face first, PIN keypad remains the fallback.
    LaunchedEffect(biometricEnabled, biometricAttempt) {
        if (biometricEnabled && activity != null) {
            BiometricLock.authenticate(
                activity = activity,
                onSuccess = {
                    biometricError = ""
                    onUnlocked()
                },
                onFailure = { msg -> biometricError = msg },
                onInvalidated = {
                    biometricError = if (isArabic) "تغيرت البصمات المسجلة — أعد تفعيل القفل من الإعدادات" else "Registered fingerprints changed — re-enable the lock from Settings"
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(DiwaniSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(80.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = tr("قفل التطبيق", "App locked"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = tr("التطبيق مقفل", "App locked"),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = DiwaniSpacing.sm)
        )
        Text(
            text = if (biometricEnabled) tr("تحقق بالبصمة أو أدخل رمز PIN (${effectivePin.length} أرقام)", "Verify with fingerprint or enter the PIN (${effectivePin.length} digits)")
            else tr("الرجاء إدخال رمز PIN (${effectivePin.length} أرقام) للمتابعة", "Please enter the PIN (${effectivePin.length} digits) to continue"),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = DiwaniSpacing.lg)
        )

        if (biometricEnabled && activity != null) {
            TextButton(
                onClick = { biometricAttempt++ },
                modifier = Modifier
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("pin_biometric_retry_btn")
            ) {
                Text(tr("فتح بالبصمة / الوجه", "Unlock with fingerprint / face"))
            }
            if (biometricError.isNotEmpty()) {
                Text(
                    text = biometricError,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .padding(bottom = DiwaniSpacing.sm)
                        .testTag("pin_biometric_error")
                )
            }
        }
        Spacer(Modifier.height(DiwaniSpacing.md))

        Row(
            modifier = Modifier.padding(bottom = DiwaniSpacing.xxxl),
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.lg)
        ) {
            repeat(effectivePin.length) { idx ->
                val filled = idx < pinText.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
            }
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = DiwaniRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = DiwaniSpacing.lg)
            )
        }

        Column(
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
        ) {
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "Del")
            )

            keys.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                ) {
                    row.forEach { key ->
                        FilledTonalButton(
                            onClick = {
                                when (key) {
                                    "C" -> {
                                        pinText = ""
                                        errorMessage = ""
                                    }
                                    "Del" -> {
                                        if (pinText.isNotEmpty()) {
                                            pinText = pinText.dropLast(1)
                                            errorMessage = ""
                                        }
                                    }
                                    else -> {
                                        if (pinText.length < effectivePin.length) {
                                            pinText += key
                                            errorMessage = ""
                                            if (pinText.length == effectivePin.length) {
                                                if (pinText == effectivePin) {
                                                    onUnlocked()
                                                } else {
                                                    errorMessage = if (isArabic) "الرمز خاطئ، حاول مجدداً" else "Wrong code, try again"
                                                    pinText = ""
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .testTag("pin_btn_$key"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            if (key == "Del") {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = tr("حذف", "Delete"),
                                    modifier = Modifier.size(DiwaniSizes.iconSm)
                                )
                            } else {
                                Text(text = key, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
