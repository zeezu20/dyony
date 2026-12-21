package com.example.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * App language stored in the existing `settings` table under the key `language`.
 * Arabic is the default; English is opt-in. No database migration is needed.
 */
object AppLanguage {
    const val KEY_LANGUAGE = "language"
    const val AR = "ar"
    const val EN = "en"

    fun normalize(value: String?): String = if (value == EN) EN else AR

    fun isRtl(language: String): Boolean = normalize(language) != EN
}

/** Current UI language; provided at the root composable so it recomposes on change. */
val LocalAppLanguage = compositionLocalOf { AppLanguage.AR }

/** Returns [arabic] for the default Arabic UI, or [english] when English is selected. */
@Composable
fun tr(arabic: String, english: String): String =
    if (LocalAppLanguage.current == AppLanguage.EN) english else arabic
