package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.utils.tr

private data class OnboardingSlide(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val titleEn: String,
    val descriptionEn: String
)

private val onboardingSlides = listOf(
    OnboardingSlide(
        title = "أضف شخصاً",
        description = "سجّل العملاء والموردين مع أرقام هواتفهم، أو استوردهم مباشرة من جهات الاتصال على جهازك.",
        icon = Icons.Default.PersonAdd,
        titleEn = "Add a person",
        descriptionEn = "Save customers and suppliers with their phone numbers, or import them straight from your device contacts."
    ),
    OnboardingSlide(
        title = "سجّل ديناً أو دفعة",
        description = "أضف الديون بالدولار أو الدينار العراقي، وسجّل الدفعات وتابع المتبقي والتقادم بسهولة.",
        icon = Icons.AutoMirrored.Filled.ReceiptLong,
        titleEn = "Record a debt or payment",
        descriptionEn = "Add debts in USD or Iraqi Dinar, record payments, and track balances and overdue amounts easily."
    ),
    OnboardingSlide(
        title = "امسح فاتورة بدون إنترنت",
        description = "صوّر الفاتورة أو اخترها من المعرض لقراءة بياناتها محلياً على الجهاز، مع إمكانية إرفاق صور الإيصالات.",
        icon = Icons.Default.DocumentScanner,
        titleEn = "Scan an invoice offline",
        descriptionEn = "Photograph an invoice or pick it from your gallery to read its data locally on the device, with receipt image attachments."
    ),
    OnboardingSlide(
        title = "تذكير عبر واتساب",
        description = "أرسل تذكيرات جاهزة عبر واتساب لشخص واحد أو لعدة أشخاص دفعة واحدة، بقالب رسالة قابل للتخصيص.",
        icon = Icons.AutoMirrored.Filled.Message,
        titleEn = "WhatsApp reminders",
        descriptionEn = "Send ready-made WhatsApp reminders to one person or several at once, with a customizable message template."
    )
)

/**
 * First-launch onboarding (4 slides). Can be reopened later from Settings.
 * Respects RTL and light/dark themes automatically via MaterialTheme.
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val slide = onboardingSlides[page]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("onboarding_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(DiwaniSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("onboarding_skip_btn")
                ) {
                    Text(tr("تخطي", "Skip"))
                }
            }

            Spacer(Modifier.weight(0.5f))

            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = slide.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
            }

            Spacer(Modifier.height(DiwaniSpacing.xl))

            Text(
                text = tr(slide.title, slide.titleEn),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("onboarding_title")
            )

            Spacer(Modifier.height(DiwaniSpacing.md))

            Text(
                text = tr(slide.description, slide.descriptionEn),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 24.sp,
                modifier = Modifier.padding(horizontal = DiwaniSpacing.md)
            )

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                onboardingSlides.indices.forEach { idx ->
                    Box(
                        modifier = Modifier
                            .size(if (idx == page) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx == page) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }

            Spacer(Modifier.height(DiwaniSpacing.lg))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                if (page > 0) {
                    OutlinedButton(
                        onClick = { page-- },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("onboarding_prev_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Text(tr("السابق", "Back"))
                    }
                }
                if (page < onboardingSlides.lastIndex) {
                    Button(
                        onClick = { page++ },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("onboarding_next_btn")
                    ) {
                        Text(tr("التالي", "Next"))
                        Spacer(Modifier.width(DiwaniSpacing.sm))
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        onClick = onFinish,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DiwaniSizes.touchTarget)
                            .testTag("onboarding_start_btn")
                    ) {
                        Text(tr("ابدأ الآن", "Get started"))
                    }
                }
            }
        }
    }
}
