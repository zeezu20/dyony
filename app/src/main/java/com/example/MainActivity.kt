package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.fragment.app.FragmentActivity
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.UpdateWorker

class MainActivity : FragmentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        // Existing installs upgrading to 1.098 should not see the first-launch tour again.
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (info.firstInstallTime != info.lastUpdateTime) {
                getSharedPreferences("diwani_prefs", MODE_PRIVATE)
                    .edit().putBoolean("onboarding_seen", true).apply()
            }
        } catch (_: Exception) {
        }
        // WorkManager auto-initializes via androidx.startup on real devices, but some
        // builds/ROMs (and Robolectric) may not have it ready yet. Initialize it
        // defensively so a missing initializer can never crash the app on launch.
        try {
            WorkManager.initialize(application, Configuration.Builder().build())
        } catch (_: IllegalStateException) {
            // Already initialized by androidx.startup — safe to ignore.
        } catch (_: Exception) {
            // Never let WorkManager setup take the app down on launch.
        }
        try {
            UpdateWorker.schedule(this)
        } catch (_: Exception) {
            // Update checks are non-essential; do not crash the app if scheduling fails.
        }
        setContent {
            val settingsMap by viewModel.settingsMap.collectAsStateWithLifecycle()
            // 1.097: new installs open dark unless the user chose light explicitly.
            val isDarkMode = settingsMap["dark_mode"] != "false"
            val language = com.example.utils.AppLanguage.normalize(settingsMap[com.example.utils.AppLanguage.KEY_LANGUAGE])
            androidx.compose.runtime.CompositionLocalProvider(
                com.example.utils.LocalAppLanguage provides language
            ) {
                MyApplicationTheme(
                    darkTheme = isDarkMode,
                    isRtl = com.example.utils.AppLanguage.isRtl(language)
                ) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
    }
}
