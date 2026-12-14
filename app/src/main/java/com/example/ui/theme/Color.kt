package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// --- Light mode: warm ledger paper with deep pine ink ---
val HighDensityBg = Color(0xFFF6F3EA)          // aged ledger paper
val HighDensitySurface = Color(0xFFFFFDF8)     // crisp sheet
val HighDensitySurfaceVariant = Color(0xFFEFEAE0)
val HighDensityContainer = Color(0xFFE4DED2)
val HighDensityOutline = Color(0xFFC7BFB0)

// Brand — deep pine / emerald ink
val HighDensityPrimary = Color(0xFF14524B)
val HighDensityOnPrimaryContainer = Color(0xFF0A2B27)

// --- Domain accents (light scheme values) ---
val DiwaniTealLight = Color(0xFF0E7C66)  // credit / لنا
val DiwaniGoldLight = Color(0xFFA9761D)  // zakat & collateral
val DiwaniRedLight = Color(0xFFB23A3A)   // debit / overdue

/**
 * Domain accents adapted for both light and dark modes.
 * In dark mode, these use Apple-style vibrant accent colors.
 * In light mode, the original deep ledger ink values are used.
 */
val DiwaniTeal: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        // Dark mode: Apple-style vibrant blue for credit / لنا
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.95f)
    } else DiwaniTealLight

val DiwaniGold: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        // Dark mode: Apple-style vibrant purple for zakat & collateral
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.95f)
    } else DiwaniGoldLight

val DiwaniRed: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        // Dark mode: Apple-style vibrant red for debit / overdue
        MaterialTheme.colorScheme.error.copy(alpha = 0.95f)
    } else DiwaniRedLight

// --- Theme-aware semantic aliases ---
val DarkBg: Color
    @Composable get() = MaterialTheme.colorScheme.background

val DarkSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val DarkSurfaceVariant: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant

val DarkOutline: Color
    @Composable get() = MaterialTheme.colorScheme.outline

val DiwaniBlue: Color
    @Composable get() = MaterialTheme.colorScheme.primary

val TextPrimary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface

val TextSecondary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

val TextMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
