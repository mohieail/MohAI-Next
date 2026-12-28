package com.mohai.app.domain.chat

/**
 * Boundary for a future AI provider integration.
 *
 * No provider is selected or contacted by default. A concrete adapter must be
 * added only after the user chooses a provider and explicitly accepts its
 * privacy, quota, and pricing terms. API credentials must never be embedded
 * in the APK or committed to source control.
 */
interface AiChatService {
    suspend fun reply(
        messages: List<AiConversationMessage>,
        modelId: String
    ): Result<String>
}

data class AiConversationMessage(
    val role: String,
    val content: String
)

data class AiProviderDescriptor(
    val id: String,
    val displayName: String,
    val isFreeTier: Boolean,
    val requiresUserApiKey: Boolean
)