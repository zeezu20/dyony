package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Real Cairo Arabic weights. The previous single `cairo.ttf` file was a
 * Latin-only subset, so Arabic text fell back to the system font. These files
 * include the full Arabic glyph set and shaped presentation forms.
 * Weights are limited to 400 / 600 / 700 / 800 (guide §4.3).
 */
val CairoFontFamily = FontFamily(
    Font(resId = R.font.cairo_regular, weight = FontWeight.Normal),
    Font(resId = R.font.cairo_semibold, weight = FontWeight.Medium),
    Font(resId = R.font.cairo_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.cairo_bold, weight = FontWeight.Bold),
    Font(resId = R.font.cairo_extrabold, weight = FontWeight.ExtraBold)
)

private fun cairo(
    size: Int,
    lineHeight: Int,
    weight: FontWeight
): TextStyle = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
    // Tabular numerals everywhere so amounts/balances/dates/counters align.
    fontFeatureSettings = "tnum"
)

/**
 * Diwani 1.097 scale (guide §4.3):
 * Display 32/38, Headline 22/28, Title 18/24, Body 16/24, BodySmall 14/20,
 * Label 13/18, Caption 12/16. Cairo only, letterSpacing 0, tnum on every style.
 */
val Typography = Typography(
    displayLarge = cairo(32, 38, FontWeight.ExtraBold),
    displayMedium = cairo(32, 38, FontWeight.Bold),
    headlineLarge = cairo(22, 28, FontWeight.Bold),
    headlineMedium = cairo(22, 28, FontWeight.Bold),
    headlineSmall = cairo(18, 24, FontWeight.SemiBold),
    titleLarge = cairo(18, 24, FontWeight.SemiBold),
    titleMedium = cairo(16, 24, FontWeight.SemiBold),
    titleSmall = cairo(14, 20, FontWeight.SemiBold),
    bodyLarge = cairo(16, 24, FontWeight.Normal),
    bodyMedium = cairo(14, 20, FontWeight.Normal),
    bodySmall = cairo(12, 16, FontWeight.Normal),
    labelLarge = cairo(16, 24, FontWeight.SemiBold),
    labelMedium = cairo(13, 18, FontWeight.SemiBold),
    labelSmall = cairo(12, 16, FontWeight.SemiBold)
)
