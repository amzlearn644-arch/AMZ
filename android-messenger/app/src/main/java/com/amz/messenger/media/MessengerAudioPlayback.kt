/*
 * Rozhinagram shared voice playback coordinator.
 *
 * Telegram's client routes voice messages through a shared media controller so
 * two message cells cannot start independent voice streams simultaneously.
 * This keeps that interaction model while retaining AndroidX Media3 and the
 * Rozhinagram/Supabase media URLs.
 */
package com.amz.messenger.media

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

object MessengerAudioPlayback {
    @Volatile
    private var sharedPlayer: ExoPlayer? = null

    private var activeUrl: String? = null

    @Synchronized
    fun player(context: Context): ExoPlayer {
        return sharedPlayer ?: ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(MessengerMediaCache.mediaSourceFactory(context.applicationContext))
            .build()
            .also { player ->
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    true
                )
                player.setHandleAudioBecomingNoisy(true)
                sharedPlayer = player
            }
    }

    @Synchronized
    fun isCurrent(url: String): Boolean = activeUrl == url

    @Synchronized
    fun play(context: Context, url: String): ExoPlayer {
        val player = player(context)
        if (activeUrl != url || player.mediaItemCount == 0) {
            activeUrl = url
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
        }
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
        }
        player.play()
        return player
    }

    @Synchronized
    fun pause(url: String) {
        if (activeUrl == url) sharedPlayer?.pause()
    }

    @Synchronized
    fun seekTo(url: String, positionMs: Long) {
        if (activeUrl == url) sharedPlayer?.seekTo(positionMs.coerceAtLeast(0L))
    }

    @Synchronized
    fun currentPosition(url: String): Long =
        if (activeUrl == url) sharedPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L else 0L

    @Synchronized
    fun currentDuration(url: String): Long =
        if (activeUrl == url) sharedPlayer?.duration?.takeIf { it > 0L } ?: 0L else 0L
}
