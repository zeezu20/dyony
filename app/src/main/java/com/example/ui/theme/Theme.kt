package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    // Apple-style dark mode: deep black background with vibrant accent colors
    // Inspired by iOS dark mode - pure black (#000000) background,
    // secondary gray surfaces, and vibrant teal/gold/red accents
    primary = Color(0xFF34C759),      // Apple green
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF2C3C2E),
    onPrimaryContainer = Color(0xFF86E89B),

    secondary = Color(0xFF0A84FF),    // Apple blue
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1C3A5C),
    onSecondaryContainer = Color(0xFF7CB6FF),

    tertiary = Color(0xFFBF5AF2),     // Apple purple
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF3C2A5C),
    onTertiaryContainer = Color(0xFFD09BFF),

    error = Color(0xFFFF3B30),        // Apple red
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF3A1A1A),
    onErrorContainer = Color(0xFFFF9A9A),

    background = Color(0xFF000000),   // Pure black like Apple dark mode
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),      // Apple dark gray surface
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFEBEBF5),
    outline = Color(0xFF38383A),
    outlineVariant = Color(0xFF2C2C2E),

    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF2C2C2E),
    surfaceContainerHigh = Color(0xFF38383A),
    surfaceContainerHighest = Color(0xFF48484A)
)

private val LightColorScheme = lightColorScheme(
    primary = HighDensityPrimary,
    onPrimary = Color(0xFFFFFDF8),
    primaryContainer = Color(0xFFD9EAE4),
    onPrimaryContainer = HighDensityOnPrimaryContainer,
    secondary = DiwaniTealLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7F0E7),
    onSecondaryContainer = Color(0xFF064A3B),
    tertiary = DiwaniGoldLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF7E6C6),
    onTertiaryContainer = Color(0xFF4A3000),
    error = DiwaniRedLight,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5F1414),
    background = HighDensityBg,
    onBackground = Color(0xFF17201D),
    surface = HighDensitySurface,
    onSurface = Color(0xFF17201D),
    surfaceVariant = HighDensitySurfaceVariant,
    onSurfaceVariant = Color(0xFF5A615C),
    outline = HighDensityOutline,
    outlineVariant = Color(0xFFE2DCCF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFAF4),
    surfaceContainer = Color(0xFFF4F0E7),
    surfaceContainerHigh = Color(0xFFEDE8DD),
    surfaceContainerHighest = Color(0xFFE6E0D3)
)

private val DiwaniShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = DiwaniShapes,
        content = content
    )
}
