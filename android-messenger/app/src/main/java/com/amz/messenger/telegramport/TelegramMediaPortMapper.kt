package com.amz.messenger.telegramport

import com.amz.messenger.data.AttachmentTransfer

/** Pure conversion rules between Rozhinagram upload records and media-cell models. */
object TelegramMediaPortMapper {
    fun mediaKind(mimeType: String?, waveform: List<Int>? = null): TelegramPortMediaKind {
        val mime = mimeType.orEmpty().substringBefore(';').trim().lowercase()
        return when {
            mime == "image/gif" -> TelegramPortMediaKind.ANIMATION
            mime.startsWith("image/") -> TelegramPortMediaKind.PHOTO
            mime.startsWith("video/") -> TelegramPortMediaKind.VIDEO
            mime.startsWith("audio/") && !waveform.isNullOrEmpty() -> TelegramPortMediaKind.VOICE
            mime.startsWith("audio/") -> TelegramPortMediaKind.AUDIO
            else -> TelegramPortMediaKind.DOCUMENT
        }
    }

    fun transferState(raw: String): TelegramPortTransferState = when (raw.lowercase()) {
        "queued" -> TelegramPortTransferState.QUEUED
        "uploading" -> TelegramPortTransferState.UPLOADING
        "retrying" -> TelegramPortTransferState.RETRYING
        "paused" -> TelegramPortTransferState.PAUSED
        "completed" -> TelegramPortTransferState.COMPLETED
        "failed" -> TelegramPortTransferState.FAILED
        "cancelled", "canceled" -> TelegramPortTransferState.CANCELLED
        else -> TelegramPortTransferState.UNKNOWN
    }

    fun normalizeWaveform(samples: List<Int>?): List<Int> =
        samples.orEmpty().take(64).map { it.coerceIn(0, 31) }

    fun fromTransfer(transfer: AttachmentTransfer): TelegramPortMediaTransfer {
        val waveform = normalizeWaveform(transfer.audioWaveform)
        return TelegramPortMediaTransfer(
            id = transfer.id,
            conversationId = transfer.conversationId,
            userId = transfer.userId,
            uri = transfer.uri,
            fileName = transfer.fileName,
            caption = transfer.caption,
            topicId = transfer.topicId,
            rawState = transfer.status,
            mimeType = transfer.mimeType,
            kind = mediaKind(transfer.mimeType, waveform),
            state = transferState(transfer.status),
            progress = transfer.progress.coerceIn(0, 100),
            uploadedBytes = transfer.uploadedBytes.coerceIn(0L, transfer.totalBytes.coerceAtLeast(0L)),
            totalBytes = transfer.totalBytes.coerceAtLeast(0L),
            createdAt = transfer.createdAt,
            error = transfer.error,
            waveform = waveform
        )
    }
}
