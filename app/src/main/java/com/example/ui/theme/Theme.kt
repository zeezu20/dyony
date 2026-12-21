package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DiwaniDark.Primary,                 // #EBCB77 gold
    onPrimary = Color(0xFF1B1508),
    primaryContainer = Color(0xFF3A3117),
    onPrimaryContainer = Color(0xFFF7E7BE),

    secondary = DiwaniDark.Secondary,             // #9BE0B0 mint — credit / لنا
    onSecondary = Color(0xFF08211A),
    secondaryContainer = Color(0xFF1E3A2C),
    onSecondaryContainer = Color(0xFFCFF5DE),

    tertiary = DiwaniDark.Warning,                // #D8B26A warning gold — zakat/collateral
    onTertiary = Color(0xFF2A1F08),
    tertiaryContainer = Color(0xFF3A3117),
    onTertiaryContainer = Color(0xFFF7E7BE),

    error = DiwaniDark.Error,                     // #D98B8B rose — debit / علينا
    onError = Color(0xFF2A0F0F),
    errorContainer = Color(0xFF3A2222),
    onErrorContainer = Color(0xFFF6CACA),

    background = DiwaniDark.Background,           // #0F1110
    onBackground = DiwaniDark.TextPrimary,
    surface = DiwaniDark.Surface,                 // #1A1D1B
    onSurface = DiwaniDark.TextPrimary,
    surfaceVariant = DiwaniDark.SurfaceElevated,  // #202421
    onSurfaceVariant = DiwaniDark.TextSecondary,
    outline = Color(0x1FFFFFFF),                  // ~12% white
    outlineVariant = DiwaniDark.Border,           // ~8% white
    surfaceContainerLowest = Color(0xFF141715),
    surfaceContainerLow = Color(0xFF1A1D1B),
    surfaceContainer = Color(0xFF1E221F),
    surfaceContainerHigh = Color(0xFF242925),
    surfaceContainerHighest = Color(0xFF2A2F2B)
)

private val LightColorScheme = lightColorScheme(
    primary = DiwaniLight.Primary,                // #7A5A1E
    onPrimary = Color(0xFFFFFDF6),
    primaryContainer = Color(0xFFEFE3C4),
    onPrimaryContainer = Color(0xFF3A2B08),

    secondary = DiwaniLight.Secondary,            // #2F7D55
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7F0E7),
    onSecondaryContainer = Color(0xFF064A3B),

    tertiary = DiwaniLight.Warning,               // #8A6518
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7E6C6),
    onTertiaryContainer = Color(0xFF4A3000),

    error = DiwaniLight.Error,                    // #9C4646
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5F1414),

    background = DiwaniLight.Background,          // #F5F2E9
    onBackground = DiwaniLight.TextPrimary,
    surface = DiwaniLight.Surface,                // #FFFCF4
    onSurface = DiwaniLight.TextPrimary,
    surfaceVariant = Color(0xFFEFEAE0),
    onSurfaceVariant = DiwaniLight.TextSecondary,
    outline = Color(0x1F000000),                  // ~12% black
    outlineVariant = DiwaniLight.Border,          // ~7% black
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFAF4),
    surfaceContainer = Color(0xFFF5F2E9),
    surfaceContainerHigh = Color(0xFFEDE8DD),
    surfaceContainerHighest = Color(0xFFE6E0D3)
)

/** Radius scale: 12 (buttons/fields), 16 (medium cards), 20 (large cards), 24+ / pill. */
private val DiwaniShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    isRtl: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = DiwaniShapes
    ) {
        // RTL is fixed at the root for Arabic; LTR when English is selected.
        CompositionLocalProvider(
            LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            content()
        }
    }
}
