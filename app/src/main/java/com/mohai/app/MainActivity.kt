package com.mohai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.mohai.app.presentation.home.HomeScreen
import com.mohai.app.presentation.theme.MohAITheme

private const val SETTINGS_PREFS_NAME = "mohai_user_settings"
private const val KEY_DARK_THEME = "dark_theme"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val initialDarkTheme = getSharedPreferences(SETTINGS_PREFS_NAME, MODE_PRIVATE)
            .getBoolean(KEY_DARK_THEME, true)

        setContent {
            var darkTheme by remember { mutableStateOf(initialDarkTheme) }
            MohAITheme(darkTheme = darkTheme) {
                HomeScreen(onDarkThemeChanged = { darkTheme = it })
            }
        }
    }
}
