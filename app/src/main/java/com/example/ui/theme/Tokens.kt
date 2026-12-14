package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.dp

/**
 * Diwani 1.097 design tokens — unified spacing, sizes and motion.
 * Every screen should reference these instead of raw dp/ms literals.
 */

/** Spacing scale (dp): 4, 8, 12, 16, 20, 24, 32. */
object DiwaniSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

/** Component sizes unified across screens. */
object DiwaniSizes {
    val borderWidth = 1.dp
    val touchTarget = 48.dp
    val avatar = 44.dp
    val contentMaxWidth = 760.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
}

/**
 * Motion tokens for the transitions that already exist in the app.
 * No new animations; durations only: exit=120ms, enter=180ms, positional=240ms,
 * easing cubic-bezier(0.23, 1, 0.32, 1) (ease-out).
 */
object DiwaniMotion {
    const val fast = 120
    const val normal = 180
    const val slow = 240
    val easeOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
}
