package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.fragment.app.FragmentActivity
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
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
        UpdateWorker.schedule(this)
        setContent {
            val settingsMap by viewModel.settingsMap.collectAsStateWithLifecycle()
            // 1.097: new installs open dark unless the user chose light explicitly.
            val isDarkMode = settingsMap["dark_mode"] != "false"
            MyApplicationTheme(darkTheme = isDarkMode) {
                MainScreen(viewModel = viewModel)
            }
        }
    }
}
