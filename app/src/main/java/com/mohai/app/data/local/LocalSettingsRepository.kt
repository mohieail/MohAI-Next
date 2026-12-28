package com.mohai.app.data.local

import android.content.Context
import com.mohai.app.domain.settings.SettingsRepository
import com.mohai.app.domain.settings.UserSettings

/**
 * Lightweight local settings store. Preferences remain on this device.
 * No identifiers, credentials, or provider API keys are stored here.
 */
class LocalSettingsRepository(context: Context) : SettingsRepository {
    private val preferences = context.applicationContext
        .getSharedPreferences("mohai_user_settings", Context.MODE_PRIVATE)

    override suspend fun getSettings(): UserSettings = UserSettings(
        languageTag = preferences.getString(KEY_LANGUAGE, "ar") ?: "ar",
        darkThemeEnabled = preferences.getBoolean(KEY_DARK_THEME, true),
        floatingCompanionEnabled = preferences.getBoolean(KEY_FLOATING_COMPANION, false),
        wakePhraseEnabled = preferences.getBoolean(KEY_WAKE_PHRASE, false)
    )

    override suspend fun updateSettings(settings: UserSettings) {
        preferences.edit()
            .putString(KEY_LANGUAGE, settings.languageTag)
            .putBoolean(KEY_DARK_THEME, settings.darkThemeEnabled)
            .putBoolean(KEY_FLOATING_COMPANION, settings.floatingCompanionEnabled)
            .putBoolean(KEY_WAKE_PHRASE, settings.wakePhraseEnabled)
            .apply()
    }

    private companion object {
        const val KEY_LANGUAGE = "language_tag"
        const val KEY_DARK_THEME = "dark_theme"
        const val KEY_FLOATING_COMPANION = "floating_companion"
        const val KEY_WAKE_PHRASE = "wake_phrase"
    }
}