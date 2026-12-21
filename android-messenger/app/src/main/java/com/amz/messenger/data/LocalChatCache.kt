package com.amz.messenger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Small, account-scoped cache for the most recent conversations and messages.
 * The cache is deliberately bounded so offline access does not grow without limit.
 */
class LocalChatCache(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "rozhinagram_local_cache.db",
    null,
    1
) {
    private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE cached_conversations (
                user_id TEXT NOT NULL,
                conversation_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                payload TEXT NOT NULL,
                PRIMARY KEY (user_id, conversation_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE cached_messages (
                user_id TEXT NOT NULL,
                conversation_id TEXT NOT NULL,
                message_id TEXT NOT NULL,
                created_at TEXT NOT NULL,
                payload TEXT NOT NULL,
                PRIMARY KEY (user_id, conversation_id, message_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX cached_messages_order ON cached_messages(user_id, conversation_id, created_at)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial cache schema. Future upgrades must preserve cached rows.
    }

    suspend fun saveConversations(userId: String, items: List<ConversationItem>) =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete("cached_conversations", "user_id = ?", arrayOf(userId))
                items.take(150).forEachIndexed { index, item ->
                    val values = ContentValues().apply {
                        put("user_id", userId)
                        put("conversation_id", item.conversation.id)
                        put("position", index)
                        put("payload", codec.encodeToString(item))
                    }
                    db.insertWithOnConflict(
                        "cached_conversations",
                        null,
                        values,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    suspend fun loadConversations(
        userId: String,
        includeArchived: Boolean = false
    ): List<ConversationItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ConversationItem>()
        readableDatabase.query(
            "cached_conversations",
            arrayOf("payload"),
            "user_id = ?",
            arrayOf(userId),
            null,
            null,
            "position ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching {
                    codec.decodeFromString<ConversationItem>(cursor.getString(0))
                }.getOrNull()?.let { item ->
                    if (includeArchived || !item.archived) result += item
                }
            }
        }
        result
    }

    suspend fun saveMessages(
        userId: String,
        conversationId: String,
        messages: List<ChatMessage>,
        maxMessages: Int = 100
    ) = withContext(Dispatchers.IO) {
        val bounded = messages.takeLast(maxMessages.coerceIn(1, 200))
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                "cached_messages",
                "user_id = ? AND conversation_id = ?",
                arrayOf(userId, conversationId)
            )
            bounded.forEach { message ->
                val values = ContentValues().apply {
                    put("user_id", userId)
                    put("conversation_id", conversationId)
                    put("message_id", message.id)
                    put("created_at", message.createdAt)
                    put("payload", codec.encodeToString(message))
                }
                db.insertWithOnConflict(
                    "cached_messages",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun loadMessages(userId: String, conversationId: String): List<ChatMessage> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<ChatMessage>()
            readableDatabase.query(
                "cached_messages",
                arrayOf("payload"),
                "user_id = ? AND conversation_id = ?",
                arrayOf(userId, conversationId),
                null,
                null,
                "created_at ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    runCatching {
                        codec.decodeFromString<ChatMessage>(cursor.getString(0))
                    }.getOrNull()?.let(result::add)
                }
            }
            result
        }
    suspend fun clearMessages(userId: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("cached_messages", "user_id = ?", arrayOf(userId))
    }

    suspend fun messageCacheSize(userId: String): Long = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(LENGTH(payload)), 0) FROM cached_messages WHERE user_id = ?",
            arrayOf(userId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
    }
}
