package com.mohai.app.data.local

import android.content.Context
import com.mohai.app.domain.settings.SettingsRepository
import com.mohai.app.domain.settings.UserSettings

/** Device-only preferences. API keys are deliberately excluded from this store. */
class LocalSettingsRepository(context: Context) : SettingsRepository {
    private val preferences = context.applicationContext
        .getSharedPreferences("mohai_user_settings", Context.MODE_PRIVATE)

    override suspend fun getSettings(): UserSettings = UserSettings(
        languageTag = preferences.getString(KEY_LANGUAGE, "ar") ?: "ar",
        darkThemeEnabled = preferences.getBoolean(KEY_DARK_THEME, true),
        floatingCompanionEnabled = preferences.getBoolean(KEY_FLOATING_COMPANION, false),
        wakePhraseEnabled = preferences.getBoolean(KEY_WAKE_PHRASE, false),
        geminiConnectionEnabled = preferences.getBoolean(KEY_GEMINI_ENABLED, false),
        freeTierOnlyConsent = preferences.getBoolean(KEY_FREE_TIER_CONSENT, false),
        externalApiCostConsent = preferences.getBoolean(KEY_EXTERNAL_API_COST_CONSENT, false),
        openAiConnectionEnabled = preferences.getBoolean(KEY_OPENAI_ENABLED, false),
        openAiPaidUsageConsent = preferences.getBoolean(KEY_OPENAI_PAID_CONSENT, false)
    )

    override suspend fun updateSettings(settings: UserSettings) {
        preferences.edit()
            .putString(KEY_LANGUAGE, settings.languageTag)
            .putBoolean(KEY_DARK_THEME, settings.darkThemeEnabled)
            .putBoolean(KEY_FLOATING_COMPANION, settings.floatingCompanionEnabled)
            .putBoolean(KEY_WAKE_PHRASE, settings.wakePhraseEnabled)
            .putBoolean(KEY_GEMINI_ENABLED, settings.geminiConnectionEnabled)
            .putBoolean(KEY_FREE_TIER_CONSENT, settings.freeTierOnlyConsent)
            .putBoolean(KEY_EXTERNAL_API_COST_CONSENT, settings.externalApiCostConsent)
            .putBoolean(KEY_OPENAI_ENABLED, settings.openAiConnectionEnabled)
            .putBoolean(KEY_OPENAI_PAID_CONSENT, settings.openAiPaidUsageConsent)
            .apply()
    }

    private companion object {
        const val KEY_LANGUAGE = "language_tag"
        const val KEY_DARK_THEME = "dark_theme"
        const val KEY_FLOATING_COMPANION = "floating_companion"
        const val KEY_WAKE_PHRASE = "wake_phrase"
        const val KEY_GEMINI_ENABLED = "gemini_connection_enabled"
        const val KEY_FREE_TIER_CONSENT = "gemini_free_tier_consent"
        const val KEY_EXTERNAL_API_COST_CONSENT = "gemini_external_api_cost_consent"
        const val KEY_OPENAI_ENABLED = "openai_connection_enabled"
        const val KEY_OPENAI_PAID_CONSENT = "openai_paid_usage_consent"
    }
}
