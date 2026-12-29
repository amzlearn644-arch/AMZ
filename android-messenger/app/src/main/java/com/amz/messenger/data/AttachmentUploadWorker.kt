package com.amz.messenger.data

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AttachmentUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ID) ?: return Result.failure()
        val uri = inputData.getString(URI)?.let(Uri::parse) ?: return Result.failure()
        val conversation = inputData.getString(CONVERSATION) ?: return Result.failure()
        val user = inputData.getString(USER) ?: return Result.failure()
        val ttl = inputData.getLong(TTL, 0L).takeIf { it > 0L }
        val name = inputData.getString(NAME)
        val topicId = inputData.getString(TOPIC_ID)?.takeIf { it.isNotBlank() }
        val caption = inputData.getString(CAPTION).orEmpty()
        val mimeType = inputData.getString(MIME_TYPE)
        val audioWaveform = inputData.getString(WAVEFORM)?.takeIf { it.isNotBlank() }?.let { encoded ->
            runCatching { Json.decodeFromString<List<Int>>(encoded) }.getOrNull()
        }
        val store = AttachmentTransferStore(applicationContext)
        return try {
            store.update(id, "uploading", 0)
            ChatRepository().uploadAttachment(
                context = applicationContext,
                uri = uri,
                conversationId = conversation,
                userId = user,
                ttlSeconds = ttl,
                clientMessageId = id,
                displayName = name,
                topicId = topicId,
                caption = caption,
                overrideMimeType = mimeType,
                audioWaveform = audioWaveform
            ) { uploadedBytes, totalBytes ->
                store.updateProgress(id, uploadedBytes, totalBytes)
            }
            store.update(id, "completed", 100)
            if (uri.scheme == "file") runCatching { uri.path?.let { java.io.File(it).delete() } }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            store.update(id, if (runAttemptCount >= 3) "failed" else "retrying", 0, e.message)
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    companion object {
        const val ID = "transfer_id"
        const val URI = "uri"
        const val CONVERSATION = "conversation_id"
        const val USER = "user_id"
        const val TTL = "ttl_seconds"
        const val NAME = "file_name"
        const val TOPIC_ID = "topic_id"
        const val CAPTION = "caption"
        const val MIME_TYPE = "mime_type"
        const val WAVEFORM = "audio_waveform"
    }
}
