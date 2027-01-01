package com.mohai.app.data.ai

import com.mohai.app.domain.chat.AiConversationMessage
import com.mohai.app.domain.settings.UserSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiGatewayChatServiceTest {
    @Test
    fun openAiConsentDefaultsToDisabled() {
        val settings = UserSettings()
        assertFalse(settings.openAiConnectionEnabled)
        assertFalse(settings.openAiPaidUsageConsent)
    }

    @Test
    fun requestWithoutPerRequestConsentFailsBeforeNetworkAccess() = runBlocking {
        val service = OpenAiGatewayChatService("http://127.0.0.1:1")
        val result = service.reply(
            messages = listOf(AiConversationMessage("user", "test")),
            deviceToken = null,
            paidRequestConsent = false
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun requestWithoutPairedDeviceFailsBeforeNetworkAccess() = runBlocking {
        val service = OpenAiGatewayChatService("http://127.0.0.1:1")
        val result = service.reply(
            messages = listOf(AiConversationMessage("user", "test")),
            deviceToken = null,
            paidRequestConsent = true
        )
        assertTrue(result.isFailure)
    }
}
