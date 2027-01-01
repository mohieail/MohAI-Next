package com.mohai.app.domain.settings

interface SettingsRepository {
    suspend fun getSettings(): UserSettings
    suspend fun updateSettings(settings: UserSettings)
}

data class UserSettings(
    val languageTag: String = "ar",
    val darkThemeEnabled: Boolean = true,
    val floatingCompanionEnabled: Boolean = false,
    val wakePhraseEnabled: Boolean = false,
    val geminiConnectionEnabled: Boolean = false,
    val freeTierOnlyConsent: Boolean = false,
    /** Separate explicit acknowledgement that Google account billing may apply if the project is billable. */
    val externalApiCostConsent: Boolean = false,
    /** OpenAI backend connection is independent from Gemini and disabled by default. */
    val openAiConnectionEnabled: Boolean = false,
    /** Explicit permission for paid OpenAI API usage; never inferred from ChatGPT subscription. */
    val openAiPaidUsageConsent: Boolean = false
)
