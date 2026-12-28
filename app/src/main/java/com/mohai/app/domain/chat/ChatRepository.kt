package com.mohai.app.domain.chat

/**
 * Stable domain boundary for chat persistence.
 * Implementations may be local-only today and gain optional remote sync later.
 */
interface ChatRepository {
    suspend fun getThreads(): List<ChatThread>
    suspend fun saveThread(thread: ChatThread)
    suspend fun deleteThread(threadId: String)
}

data class ChatThread(
    val id: String,
    val title: String,
    val updatedAtEpochMillis: Long
)
