package com.amz.messenger.telegramport

import android.net.Uri

enum class TelegramPortMediaKind { PHOTO, VIDEO, ANIMATION, VOICE, AUDIO, DOCUMENT }

enum class TelegramPortTransferState {
    QUEUED, UPLOADING, RETRYING, PAUSED, COMPLETED, FAILED, CANCELLED, UNKNOWN
}

data class TelegramPortMediaTransfer(
    val id: String,
    val conversationId: String,
    val userId: String,
    val uri: String,
    val fileName: String,
    val caption: String,
    val topicId: String?,
    val rawState: String,
    val mimeType: String?,
    val kind: TelegramPortMediaKind,
    val state: TelegramPortTransferState,
    val progress: Int,
    val uploadedBytes: Long,
    val totalBytes: Long,
    val createdAt: Long,
    val error: String?,
    val waveform: List<Int>,
)

data class TelegramPortMediaRequest(
    val uri: Uri,
    val conversationId: String,
    val userId: String,
    val fileName: String,
    val ttlSeconds: Long? = null,
    val topicId: String? = null,
    val caption: String = "",
    val mimeType: String? = null,
    val waveform: List<Int>? = null,
)

/**
 * Media-only boundary for Telegram-derived attachment/viewer controls.
 * Implementations must delegate storage, upload and playback to Rozhinagram services.
 */
interface TelegramMediaPortGateway {
    fun transfers(conversationId: String? = null, userId: String? = null): List<TelegramPortMediaTransfer>
    fun enqueue(request: TelegramPortMediaRequest): String
    suspend fun pause(transferId: String): Boolean
    suspend fun resume(transferId: String): Boolean
    suspend fun cancel(transferId: String)
    fun retry(transferId: String)
    fun download(url: String, fileName: String): Long
    fun playVoice(url: String)
    fun pauseVoice(url: String)
    fun seekVoice(url: String, positionMs: Long)
    fun voicePosition(url: String): Long
    fun voiceDuration(url: String): Long
}
