package com.amz.messenger.telegramport

import android.content.Context
import com.amz.messenger.data.DownloadHistoryStore
import com.amz.messenger.data.AttachmentTransferStore
import com.amz.messenger.media.MessengerAudioPlayback

/**
 * Bridges Telegram-style media controls to Rozhinagram's existing WorkManager,
 * Supabase Storage upload worker and shared Media3 voice playback coordinator.
 * No Telegram FileLoader, CDN, media key or account/session state is used.
 */
class RozhinagramTelegramMediaGateway(context: Context) : TelegramMediaPortGateway {
    private val appContext = context.applicationContext
    private val transferStore = AttachmentTransferStore(appContext)
    private val downloadStore = DownloadHistoryStore(appContext)

    override fun transfers(conversationId: String?, userId: String?): List<TelegramPortMediaTransfer> =
        transferStore.all()
            .asSequence()
            .filter { conversationId == null || it.conversationId == conversationId }
            .filter { userId == null || it.userId == userId }
            .sortedByDescending { it.createdAt }
            .map(TelegramMediaPortMapper::fromTransfer)
            .toList()

    override fun enqueue(request: TelegramPortMediaRequest): String =
        transferStore.enqueue(
            uri = request.uri,
            conversationId = request.conversationId,
            userId = request.userId,
            fileName = request.fileName,
            ttlSeconds = request.ttlSeconds,
            topicId = request.topicId,
            caption = request.caption,
            mimeType = request.mimeType,
            audioWaveform = TelegramMediaPortMapper.normalizeWaveform(request.waveform)
                .takeIf { it.isNotEmpty() }
        )

    override suspend fun pause(transferId: String): Boolean = transferStore.pause(transferId)

    override suspend fun resume(transferId: String): Boolean = transferStore.resume(transferId)

    override suspend fun cancel(transferId: String) = transferStore.cancel(transferId)

    override fun retry(transferId: String) = transferStore.retry(transferId)

    override fun download(url: String, fileName: String): Long = downloadStore.enqueue(url, fileName)

    override fun playVoice(url: String) {
        MessengerAudioPlayback.play(appContext, url)
    }

    override fun pauseVoice(url: String) {
        MessengerAudioPlayback.pause(url)
    }

    override fun seekVoice(url: String, positionMs: Long) {
        MessengerAudioPlayback.seekTo(url, positionMs)
    }

    override fun voicePosition(url: String): Long = MessengerAudioPlayback.currentPosition(url)

    override fun voiceDuration(url: String): Long = MessengerAudioPlayback.currentDuration(url)
}
