package com.amz.messenger.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class PendingOutgoingMessage(
    val clientMessageId: String,
    val conversationId: String,
    val senderId: String,
    val body: String,
    val replyTo: String? = null,
    val ttlSeconds: Long? = null,
    val queuedAt: Long = System.currentTimeMillis()
)

/** Small durable outbox. The same client ID is reused on every retry. */
class OutgoingOutbox(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("amz_outgoing_outbox", Context.MODE_PRIVATE)
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }

    fun all(): List<PendingOutgoingMessage> = synchronized(lock) {
        runCatching {
            json.decodeFromString<List<PendingOutgoingMessage>>(prefs.getString(KEY, "[]") ?: "[]")
        }.getOrDefault(emptyList())
    }

    fun enqueue(message: PendingOutgoingMessage) = synchronized(lock) {
        val updated = all().filterNot { it.clientMessageId == message.clientMessageId } + message
        prefs.edit().putString(KEY, json.encodeToString(updated)).apply()
    }

    fun remove(clientMessageId: String) = synchronized(lock) {
        prefs.edit().putString(KEY, json.encodeToString(all().filterNot { it.clientMessageId == clientMessageId })).apply()
    }

    fun pendingFor(conversationId: String): List<PendingOutgoingMessage> =
        all().filter { it.conversationId == conversationId }.sortedBy { it.queuedAt }

    companion object { private const val KEY = "pending_messages_v1" }
}
