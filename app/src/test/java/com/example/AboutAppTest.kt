package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class AboutAppTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun `settings shows the about section with the real version number`() {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                SettingsScreen(
                    settingsMap = mapOf("dark_mode" to "true"),
                    onSaveSetting = { _, _ -> },
                    onLockAppNow = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("about_app_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_version_text")
            .assertTextEquals("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }
}
