package com.amz.music

import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaSession
    private val handler = Handler(Looper.getMainLooper())
    private val audioEffects = AudioEffectsController()
    private var audioEffectSessionId = 0
    private var sleepTimer: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
        }
        mediaSession = MediaSession.Builder(this, player).build()
        instance = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = mediaSession

    fun audioSessionId(): Int = if (this::player.isInitialized) player.audioSessionId else 0

    fun audioEffectPresets(): List<Pair<Short, String>> {
        val sessionId = audioSessionId()
        if (sessionId > 0 && sessionId != audioEffectSessionId) {
            audioEffects.attach(sessionId)
            audioEffectSessionId = sessionId
        }
        return audioEffects.presetNames()
    }

    fun useAudioEffectPreset(preset: Short): Boolean = audioEffects.usePreset(preset)

    fun setBassBoostEnabled(enabled: Boolean) = audioEffects.setBassBoostEnabled(enabled)

    fun isBassBoostEnabled(): Boolean = audioEffects.isBassBoostEnabled()

    fun setSleepTimer(minutes: Int) {
        sleepTimer?.let(handler::removeCallbacks)
        sleepTimer = Runnable {
            player.pause()
            sleepTimer = null
        }.also { handler.postDelayed(it, minutes.coerceAtLeast(1).toLong() * 60_000L) }
    }

    fun cancelSleepTimer() {
        sleepTimer?.let(handler::removeCallbacks)
        sleepTimer = null
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        if (!player.isPlaying) stopSelf()
    }

    override fun onDestroy() {
        instance = null
        cancelSleepTimer()
        audioEffects.release()
        mediaSession.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: PlaybackService? = null
            private set
    }
}
