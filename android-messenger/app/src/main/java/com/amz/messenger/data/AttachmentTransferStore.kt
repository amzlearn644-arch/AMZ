package com.amz.messenger.data

import android.content.Context
import android.net.Uri
import androidx.work.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class AttachmentTransfer(
    val id: String,
    val conversationId: String,
    val userId: String,
    val uri: String,
    val fileName: String,
    val ttlSeconds: Long = 0L,
    val topicId: String? = null,
    val caption: String = "",
    val mimeType: String? = null,
    val audioWaveform: List<Int>? = null,
    val status: String = "queued",
    val progress: Int = 0,
    val uploadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val error: String? = null
)

class AttachmentTransferStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("amz_attachment_transfers", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized fun all(): List<AttachmentTransfer> =
        runCatching { json.decodeFromString<List<AttachmentTransfer>>(prefs.getString("records", "[]") ?: "[]") }.getOrDefault(emptyList())

    @Synchronized fun save(record: AttachmentTransfer) {
        val records = all().filterNot { it.id == record.id } + record
        prefs.edit().putString("records", json.encodeToString(records.takeLast(100))).apply()
    }

    @Synchronized fun update(id: String, status: String, progress: Int, error: String? = null) {
        all().firstOrNull { it.id == id }?.let { save(it.copy(status = status, progress = progress.coerceIn(0,100), error = error)) }
    }

    fun enqueue(
        uri: Uri,
        conversationId: String,
        userId: String,
        fileName: String,
        ttlSeconds: Long?,
        topicId: String? = null,
        caption: String = "",
        mimeType: String? = null,
        audioWaveform: List<Int>? = null
    ): String {
        val id = UUID.randomUUID().toString()
        val resolvedMime = mimeType ?: app.contentResolver.getType(uri) ?: "application/octet-stream"
        val record = AttachmentTransfer(
            id = id,
            conversationId = conversationId,
            userId = userId,
            uri = uri.toString(),
            fileName = fileName,
            ttlSeconds = ttlSeconds ?: 0L,
            topicId = topicId,
            caption = caption,
            mimeType = resolvedMime,
            audioWaveform = audioWaveform?.take(64)?.map { it.coerceIn(0, 31) }
        )
        save(record)
        val request = OneTimeWorkRequestBuilder<AttachmentUploadWorker>()
            .setInputData(workDataOf(
                AttachmentUploadWorker.ID to id,
                AttachmentUploadWorker.URI to uri.toString(),
                AttachmentUploadWorker.CONVERSATION to conversationId,
                AttachmentUploadWorker.USER to userId,
                AttachmentUploadWorker.TTL to (ttlSeconds ?: 0L),
                AttachmentUploadWorker.NAME to fileName,
                AttachmentUploadWorker.TOPIC_ID to (topicId ?: ""),
                AttachmentUploadWorker.CAPTION to caption,
                AttachmentUploadWorker.MIME_TYPE to resolvedMime,
                AttachmentUploadWorker.WAVEFORM to (record.audioWaveform?.let { json.encodeToString(it) } ?: "")
            ))
            .addTag("amz-attachment-upload")
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork("amz-attachment-" + id, ExistingWorkPolicy.KEEP, request)
        return id
    }

    suspend fun pause(id: String): Boolean {
        val paused = ActiveAttachmentUploads.pause(id)
        if (paused) {
            val current = all().firstOrNull { it.id == id }
            update(id, "paused", current?.progress ?: 0)
        }
        return paused
    }

    suspend fun resume(id: String): Boolean {
        val resumed = ActiveAttachmentUploads.resume(id)
        if (resumed) {
            val current = all().firstOrNull { it.id == id }
            update(id, "uploading", current?.progress ?: 0)
        } else {
            retry(id)
        }
        return resumed
    }

    suspend fun cancel(id: String) {
        ActiveAttachmentUploads.cancel(id)
        WorkManager.getInstance(app).cancelUniqueWork("amz-attachment-" + id)
        update(id, "cancelled", 0)
    }

    @Synchronized fun updateProgress(id: String, uploadedBytes: Long, totalBytes: Long) {
        val current = all().firstOrNull { it.id == id } ?: return
        val safeTotal = totalBytes.coerceAtLeast(0L)
        val safeUploaded = uploadedBytes.coerceIn(0L, safeTotal)
        val percent = if (safeTotal == 0L) 0 else ((safeUploaded * 100L) / safeTotal).toInt()
        save(current.copy(
            status = "uploading",
            progress = percent.coerceIn(0, 100),
            uploadedBytes = safeUploaded,
            totalBytes = safeTotal,
            error = null
        ))
    }

    fun retry(id: String) {
        val record = all().firstOrNull { it.id == id } ?: return
        val request = OneTimeWorkRequestBuilder<AttachmentUploadWorker>()
            .setInputData(workDataOf(
                AttachmentUploadWorker.ID to id,
                AttachmentUploadWorker.URI to record.uri,
                AttachmentUploadWorker.CONVERSATION to record.conversationId,
                AttachmentUploadWorker.USER to record.userId,
                AttachmentUploadWorker.TTL to record.ttlSeconds,
                AttachmentUploadWorker.NAME to record.fileName,
                AttachmentUploadWorker.TOPIC_ID to (record.topicId ?: ""),
                AttachmentUploadWorker.CAPTION to record.caption,
                AttachmentUploadWorker.MIME_TYPE to (record.mimeType ?: "application/octet-stream"),
                AttachmentUploadWorker.WAVEFORM to (record.audioWaveform?.let { json.encodeToString(it) } ?: "")
            )).addTag("amz-attachment-upload").build()
        save(record.copy(status = "queued", progress = 0, uploadedBytes = 0L, totalBytes = 0L, error = null))
        WorkManager.getInstance(app).enqueueUniqueWork("amz-attachment-" + id, ExistingWorkPolicy.REPLACE, request)
    }
}
