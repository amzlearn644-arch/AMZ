package com.amz.messenger.data

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import androidx.work.workDataOf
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
    val silent: Boolean = false,
    val topicId: String? = null,
    val queuedAt: Long = System.currentTimeMillis()
)

/** Small durable outbox. The same client ID is reused on every retry. */
class OutgoingOutbox(context: Context) {
    private val prefsContext = context.applicationContext
    private val prefs = prefsContext.getSharedPreferences("amz_outgoing_outbox", Context.MODE_PRIVATE)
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
        val request = OneTimeWorkRequestBuilder<OutgoingMessageWorker>()
            .setInputData(workDataOf(OutgoingMessageWorker.INPUT_ID to message.clientMessageId))
            .build()
        WorkManager.getInstance(prefsContext).enqueueUniqueWork(
            "amz-outbox-" + message.clientMessageId,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun remove(clientMessageId: String) = synchronized(lock) {
        prefs.edit().putString(KEY, json.encodeToString(all().filterNot { it.clientMessageId == clientMessageId })).apply()
        WorkManager.getInstance(prefsContext).cancelUniqueWork("amz-outbox-" + clientMessageId)
    }

    fun pendingFor(conversationId: String): List<PendingOutgoingMessage> =
        all().filter { it.conversationId == conversationId }.sortedBy { it.queuedAt }

    companion object { private const val KEY = "pending_messages_v1" }
}
