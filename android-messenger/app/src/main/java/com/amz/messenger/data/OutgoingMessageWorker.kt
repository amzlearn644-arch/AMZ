package com.amz.messenger.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Retries a durable outgoing message even after AMZ has left the foreground.
 * WorkManager applies persistent scheduling and exponential backoff.
 */
class OutgoingMessageWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val messageId = inputData.getString(INPUT_ID) ?: return Result.failure()
        val outbox = OutgoingOutbox(applicationContext)
        val message = outbox.all().firstOrNull { it.clientMessageId == messageId }
            ?: return Result.success()
        return try {
            ChatRepository().sendText(
                message.conversationId,
                message.senderId,
                message.body,
                message.replyTo,
                ttlSeconds = message.ttlSeconds,
                clientMessageId = message.clientMessageId,
                silent = message.silent,
                topicId = message.topicId
            )
            outbox.remove(message.clientMessageId)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // Respect WorkManager/coroutine cancellation instead of retrying cancelled work.
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val INPUT_ID = "client_message_id"
    }
}
