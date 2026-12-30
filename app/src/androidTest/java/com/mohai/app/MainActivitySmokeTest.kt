package com.mohai.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.mohai.app.data.local.LocalChatRepository
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.data.local.StoredChatMessage
import com.mohai.app.domain.chat.ChatThread
import com.mohai.app.domain.settings.UserSettings
import kotlinx.coroutines.runBlocking
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeAndSettingsScreensAreReachable() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("home_brand").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_brand").assertExists()
        composeRule.onNodeWithText("ابدأ محادثة").assertExists()

        composeRule.onNodeWithText("الإعدادات").performClick()
        composeRule.onNodeWithText("المظهر الداكن").assertExists()
        val settingsRepository = LocalSettingsRepository(
            InstrumentationRegistry.getInstrumentation().targetContext
        )
        val previousDarkTheme = runBlocking { settingsRepository.getSettings().darkThemeEnabled }
        try {
            composeRule.onNodeWithText("المظهر الداكن").performClick()
            composeRule.waitForIdle()
            assertEquals(
                "Tapping the dark-theme row should persist the new value",
                !previousDarkTheme,
                runBlocking { settingsRepository.getSettings().darkThemeEnabled }
            )
        } finally {
            runBlocking {
                settingsRepository.updateSettings(
                    settingsRepository.getSettings().copy(darkThemeEnabled = previousDarkTheme)
                )
            }
        }
        composeRule.onNodeWithText("كلمة التنبيه الصوتية", substring = true).assertExists()
        composeRule.onNodeWithText("الحساب").assertExists()
        composeRule.onNodeWithText("الاستخدام والحدود").assertExists()
        composeRule.onNodeWithText("استوديو الفيديو").assertExists()
        composeRule.onNodeWithText("التخزين والمزامنة").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("تشغيل الروبوت العائم فوق التطبيقات").assertExists()

        composeRule.onNodeWithText("رجوع")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        // Assert the destination root and a primary action independently from
        // the decorative brand label. This distinguishes navigation failure
        // from a semantics/tagging issue on a single Text node.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home_screen_root").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("home_brand").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_screen_root").assertIsDisplayed()
        composeRule.onNodeWithTag("home_brand").assertIsDisplayed()
        composeRule.onNodeWithText("ابدأ محادثة").assertIsDisplayed()

        composeRule.onNodeWithText("الإعدادات").performClick()
        composeRule.onNodeWithText("المظهر الداكن").assertExists()
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("home_screen_root").assertIsDisplayed()
        composeRule.onNodeWithText("ابدأ محادثة").assertIsDisplayed()
    }

    @Test
    fun localChatMessagesPersistAndThreadDeletionCascades() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = LocalChatRepository(context)
        val threadId = "instrumented-${UUID.randomUUID()}"
        val message = StoredChatMessage(
            id = UUID.randomUUID().toString(),
            threadId = threadId,
            role = "user",
            content = "MohAI local persistence smoke test",
            createdAtEpochMillis = System.currentTimeMillis()
        )

        try {
            repository.saveThread(
                ChatThread(
                    id = threadId,
                    title = "Instrumentation test",
                    updatedAtEpochMillis = message.createdAtEpochMillis
                )
            )
            repository.addMessage(message)
            assertEquals(listOf(message), repository.getMessages(threadId))

            repository.deleteThread(threadId)
            assertTrue(repository.getMessages(threadId).isEmpty())
        } finally {
            repository.close()
        }
    }

    @Test
    fun localSettingsRoundTrip() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = LocalSettingsRepository(context)
        val expected = UserSettings(
            languageTag = "en",
            darkThemeEnabled = false,
            floatingCompanionEnabled = true,
            wakePhraseEnabled = false
        )

        val previous = repository.getSettings()
        try {
            repository.updateSettings(expected)
            assertEquals(expected, repository.getSettings())
        } finally {
            repository.updateSettings(previous)
        }
    }
}
