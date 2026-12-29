package com.amz.messenger.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlin.math.ln
import kotlin.math.roundToInt

class VoiceRecorder(context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val amplitudeSamples = mutableListOf<Int>()

    private val amplitudeSampler = object : Runnable {
        override fun run() {
            val active = recorder ?: return
            captureAmplitude(active)
            mainHandler.postDelayed(this, SAMPLE_INTERVAL_MS)
        }
    }

    val isRecording: Boolean
        get() = recorder != null

    /**
     * A 64-bar, 5-bit envelope sampled from MediaRecorder's real microphone
     * peak amplitudes. Empty means the recording produced no measurable samples.
     */
    val waveform: List<Int>
        get() = synchronized(amplitudeSamples) {
            val samples = amplitudeSamples.toList()
            if (samples.isEmpty()) return@synchronized emptyList()
            List(WAVEFORM_BARS) { index ->
                val start = index * samples.size / WAVEFORM_BARS
                val end = ((index + 1) * samples.size / WAVEFORM_BARS)
                    .coerceAtLeast(start + 1)
                    .coerceAtMost(samples.size)
                val peak = (start until end).maxOfOrNull { samples[it] }
                    ?: samples[(index * samples.size / WAVEFORM_BARS).coerceIn(0, samples.lastIndex)]
                (ln(1.0 + peak.toDouble()) / ln(32768.0) * 31.0)
                    .roundToInt()
                    .coerceIn(0, 31)
            }
        }

    fun start(): File {
        check(recorder == null) { "ضبط صدا از قبل شروع شده است." }
        val file = File(appContext.filesDir, "amz-voice-${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioEncodingBitRate(96000)
            mediaRecorder.setAudioSamplingRate(44100)
            mediaRecorder.setOutputFile(file.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            synchronized(amplitudeSamples) { amplitudeSamples.clear() }
            recorder = mediaRecorder
            outputFile = file
            mainHandler.removeCallbacks(amplitudeSampler)
            mainHandler.postDelayed(amplitudeSampler, SAMPLE_INTERVAL_MS)
            return file
        } catch (error: Exception) {
            mainHandler.removeCallbacks(amplitudeSampler)
            runCatching { mediaRecorder.release() }
            file.delete()
            throw IllegalStateException("شروع ضبط صدا ناموفق بود.", error)
        }
    }

    fun stop(): File? {
        val active = recorder ?: return null
        val file = outputFile
        mainHandler.removeCallbacks(amplitudeSampler)
        captureAmplitude(active)
        return try {
            active.stop()
            file?.takeIf { it.exists() && it.length() > 0L }
        } catch (_: RuntimeException) {
            file?.delete()
            null
        } finally {
            runCatching { active.reset() }
            runCatching { active.release() }
            recorder = null
            outputFile = null
        }
    }

    fun cancel() {
        val active = recorder ?: return
        val file = outputFile
        mainHandler.removeCallbacks(amplitudeSampler)
        runCatching { active.stop() }
        runCatching { active.reset() }
        runCatching { active.release() }
        file?.delete()
        recorder = null
        outputFile = null
        synchronized(amplitudeSamples) { amplitudeSamples.clear() }
    }

    private fun captureAmplitude(active: MediaRecorder) {
        val amplitude = runCatching { active.maxAmplitude }.getOrDefault(0)
        synchronized(amplitudeSamples) {
            if (amplitudeSamples.size < MAX_RAW_SAMPLES) {
                amplitudeSamples += amplitude.coerceIn(0, 32767)
            }
        }
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 80L
        const val MAX_RAW_SAMPLES = 4096
        const val WAVEFORM_BARS = 64
    }
}
