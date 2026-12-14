package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Diwani 1.097 design tokens — warm dark ledger identity taken from the app
 * icon. Dark is the primary reference; light is the same identity on warm
 * paper. These objects are the single source of raw hex values; screens must
 * reference the theme roles or the composable aliases below, never hex.
 */

/** Dark palette (primary reference). */
object DiwaniDark {
    val Background = Color(0xFF0F1110)
    val Surface = Color(0xFF1A1D1B)
    val SurfaceElevated = Color(0xFF202421)
    val Border = Color(0x14FFFFFF)          // ~8% white — thin near-transparent border
    val Primary = Color(0xFFEBCB77)         // gold start (buttons/badges)
    val PrimaryEnd = Color(0xFFC9A24A)      // gold end
    val Secondary = Color(0xFF9BE0B0)       // mint — credit / لنا / success
    val AccentAzure = Color(0xFF8FB3CE)     // quiet azure — links / info
    val Warning = Color(0xFFD8B26A)         // warning gold — zakat & collateral
    val Delay = Color(0xFFC98F6B)           // delayed — متأخر
    val Error = Color(0xFFD98B8B)           // rose — debit / علينا
    val TextPrimary = Color(0xFFF2F0E9)
    val TextSecondary = Color(0xFFB9BDB6)
    val TextMuted = Color(0xFF8E948D)
}

/** Light palette — same identity on warm ledger paper. */
object DiwaniLight {
    val Background = Color(0xFFF5F2E9)
    val Surface = Color(0xFFFFFCF4)
    val SurfaceElevated = Color(0xFFEDE8DD)
    val Border = Color(0x12000000)          // ~7% black
    val Primary = Color(0xFF7A5A1E)         // gold darkened for AA on light bg
    val PrimaryEnd = Color(0xFFC9A24A)
    val Secondary = Color(0xFF2F7D55)       // mint darkened
    val AccentAzure = Color(0xFF315C7A)
    val Warning = Color(0xFF8A6518)
    val Delay = Color(0xFF8A542F)
    val Error = Color(0xFF9C4646)
    val TextPrimary = Color(0xFF1B1E1B)
    val TextSecondary = Color(0xFF4A514B)
    val TextMuted = Color(0xFF687068)
}

@Composable
private fun isDarkUi(): Boolean =
    MaterialTheme.colorScheme.background.luminance() < 0.5f

// --- Domain semantic aliases (names kept; semantics per 1.097 mapping) ---

/** Credit / لنا / success / settlement → mint. */
val DiwaniTeal: Color
    @Composable get() = MaterialTheme.colorScheme.secondary

/** Debit / علينا / negative → rose. */
val DiwaniRed: Color
    @Composable get() = MaterialTheme.colorScheme.error

/** Zakat & collateral → warning gold (distinct from button gold). */
val DiwaniGold: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary

/** Links & info → quiet azure. */
val DiwaniBlue: Color
    @Composable get() = if (isDarkUi()) DiwaniDark.AccentAzure else DiwaniLight.AccentAzure

/** Overdue / متأخر → delay tone. */
val DiwaniDelay: Color
    @Composable get() = if (isDarkUi()) DiwaniDark.Delay else DiwaniLight.Delay

// --- Theme-aware surface/text aliases ---

val DarkBg: Color
    @Composable get() = MaterialTheme.colorScheme.background

val DarkSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val DarkSurfaceVariant: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant

val DarkOutline: Color
    @Composable get() = MaterialTheme.colorScheme.outline

val TextPrimary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface

val TextSecondary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

val TextMuted: Color
    @Composable get() = if (isDarkUi()) DiwaniDark.TextMuted else DiwaniLight.TextMuted
