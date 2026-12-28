package com.mohai.app

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntil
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
        composeRule.onNodeWithText("MohAI").assertExists()
        composeRule.onNodeWithText("ابدأ محادثة").assertExists()

        composeRule.onNodeWithText("إعدادات").performClick()
        composeRule.onNodeWithText("المظهر الداكن").assertExists()
        composeRule.onNodeWithText("كلمة التنبيه الصوتية").assertExists()

        composeRule.onNodeWithText("رجوع").performClick()
        composeRule.onNodeWithText("MohAI").assertExists()
    }

    @Test
    fun companionPreviewOpensAndExposesAnimationChoices() {
        composeRule.onNodeWithText("معاينة الشخصية ثلاثية الأبعاد").performClick()

        composeRule.onNodeWithText("شخصية موهاي ثلاثية الأبعاد").assertExists()
        composeRule.onNodeWithText("هدوء").assertExists()
        composeRule.onNodeWithText("ترحيب").performClick()
        composeRule.onNodeWithText("مشي").performClick()
        composeRule.onNodeWithText("رقص").assertExists()
        composeRule.onNodeWithText("تحدث").assertExists()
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

        repository.updateSettings(expected)
        assertEquals(expected, repository.getSettings())
    }
}
