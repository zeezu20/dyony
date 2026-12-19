package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoAuthUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("diwani_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("onboarding_seen", true).apply()
        runBlocking(Dispatchers.IO) { AppDatabase.getDatabase(app).clearAllTables() }
    }

    @After
    fun teardown() {
        runBlocking(Dispatchers.IO) { AppDatabase.getDatabase(app).clearAllTables() }
    }

    @Test
    fun `app opens main screen with no login or account entry points`() {
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            MainScreen(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("menu_drawer_btn").assertIsDisplayed()
        listOf("auth_login_tab", "drawer_login_item", "drawer_logout_item").forEach { tag ->
            composeTestRule.onAllNodesWithTag(tag).assertCountEquals(0)
        }

        viewModel.navigateTo(Screen.SETTINGS)
        composeTestRule.waitForIdle()

        listOf("settings_login_btn", "settings_logout_btn").forEach { tag ->
            composeTestRule.onAllNodesWithTag(tag).assertCountEquals(0)
        }
    }
}
