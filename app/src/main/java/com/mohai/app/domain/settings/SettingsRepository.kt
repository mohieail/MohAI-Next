package com.mohai.app.domain.settings

/**
 * User preferences are stored locally first. A future sync adapter can implement
 * the same contract without coupling UI code to a database or cloud provider.
 */
interface SettingsRepository {
    suspend fun getSettings(): UserSettings
    suspend fun updateSettings(settings: UserSettings)
}

data class UserSettings(
    val languageTag: String = "ar",
    val darkThemeEnabled: Boolean = true,
    val floatingCompanionEnabled: Boolean = false,
    val wakePhraseEnabled: Boolean = false
)
