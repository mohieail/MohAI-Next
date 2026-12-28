package com.mohai.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.mohai.app.domain.chat.ChatRepository
import com.mohai.app.domain.chat.ChatThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoredChatMessage(
    val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val createdAtEpochMillis: Long
)

/**
 * Private, on-device chat storage. No network access and no account required.
 * Call repository methods from a background dispatcher when used by the UI.
 */
class LocalChatRepository(context: Context) : ChatRepository {
    private val helper = ChatDatabase(context.applicationContext)

    override suspend fun getThreads(): List<ChatThread> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ChatThread>()
        helper.readableDatabase.query(
            ChatDatabase.TABLE_THREADS,
            arrayOf("id", "title", "updated_at"),
            null, null, null, null, "updated_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ChatThread(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    updatedAtEpochMillis = cursor.getLong(2)
                )
            }
        }
        result
    }

    override suspend fun saveThread(thread: ChatThread) = withContext(Dispatchers.IO) {
        require(thread.id.isNotBlank()) { "Thread id must not be blank" }
        require(thread.title.length <= MAX_TITLE_LENGTH) { "Thread title is too long" }
        val values = ContentValues().apply {
            put("id", thread.id)
            put("title", thread.title)
            put("updated_at", thread.updatedAtEpochMillis)
        }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val updated = db.update(
                ChatDatabase.TABLE_THREADS,
                values,
                "id = ?",
                arrayOf(thread.id)
            )
            if (updated == 0) {
                val rowId = db.insertOrThrow(ChatDatabase.TABLE_THREADS, null, values)
                check(rowId != -1L) { "Unable to save chat thread" }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun deleteThread(threadId: String) = withContext(Dispatchers.IO) {
        if (threadId.isBlank()) return@withContext
        helper.writableDatabase.delete(
            ChatDatabase.TABLE_THREADS,
            "id = ?",
            arrayOf(threadId)
        )
    }

    suspend fun addMessage(message: StoredChatMessage) = withContext(Dispatchers.IO) {
        require(message.id.isNotBlank()) { "Message id must not be blank" }
        require(message.threadId.isNotBlank()) { "Thread id must not be blank" }
        require(message.role == "user" || message.role == "assistant") { "Unsupported message role" }
        require(message.content.isNotBlank()) { "Message content must not be blank" }
        require(message.content.length <= MAX_MESSAGE_LENGTH) { "Message is too long" }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", message.id)
                put("thread_id", message.threadId)
                put("role", message.role)
                put("content", message.content)
                put("created_at", message.createdAtEpochMillis)
            }
            val rowId = db.insertWithOnConflict(
                ChatDatabase.TABLE_MESSAGES,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            check(rowId != -1L) { "Unable to save chat message" }
            db.execSQL(
                "UPDATE ${ChatDatabase.TABLE_THREADS} SET updated_at = ? WHERE id = ?",
                arrayOf<Any>(message.createdAtEpochMillis, message.threadId)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun getMessages(threadId: String): List<StoredChatMessage> = withContext(Dispatchers.IO) {
        if (threadId.isBlank()) return@withContext emptyList()
        val result = mutableListOf<StoredChatMessage>()
        helper.readableDatabase.query(
            ChatDatabase.TABLE_MESSAGES,
            arrayOf("id", "thread_id", "role", "content", "created_at"),
            "thread_id = ?",
            arrayOf(threadId),
            null,
            null,
            "created_at ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += StoredChatMessage(
                    id = cursor.getString(0),
                    threadId = cursor.getString(1),
                    role = cursor.getString(2),
                    content = cursor.getString(3),
                    createdAtEpochMillis = cursor.getLong(4)
                )
            }
        }
        result
    }

    fun close() = helper.close()

    private companion object {
        const val MAX_TITLE_LENGTH = 120
        const val MAX_MESSAGE_LENGTH = 20_000
    }

    private class ChatDatabase(context: Context) :
        SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE_THREADS (" +
                    "id TEXT PRIMARY KEY NOT NULL, " +
                    "title TEXT NOT NULL, " +
                    "updated_at INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE $TABLE_MESSAGES (" +
                    "id TEXT PRIMARY KEY NOT NULL, " +
                    "thread_id TEXT NOT NULL, " +
                    "role TEXT NOT NULL, " +
                    "content TEXT NOT NULL, " +
                    "created_at INTEGER NOT NULL, " +
                    "FOREIGN KEY(thread_id) REFERENCES $TABLE_THREADS(id) ON DELETE CASCADE)"
            )
            db.execSQL("CREATE INDEX idx_messages_thread_time ON $TABLE_MESSAGES(thread_id, created_at)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Future schema changes must use explicit, data-preserving migrations.
        }

        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            db.setForeignKeyConstraintsEnabled(true)
        }

        companion object {
            private const val DATABASE_NAME = "mohai_local.db"
            private const val DATABASE_VERSION = 1
            const val TABLE_THREADS = "chat_threads"
            const val TABLE_MESSAGES = "chat_messages"
        }
    }
}