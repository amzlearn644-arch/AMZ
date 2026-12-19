package com.amz.messenger.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceRecorder(context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean
        get() = recorder != null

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
            recorder = mediaRecorder
            outputFile = file
            return file
        } catch (error: Exception) {
            runCatching { mediaRecorder.release() }
            file.delete()
            throw IllegalStateException("شروع ضبط صدا ناموفق بود.", error)
        }
    }

    fun stop(): File? {
        val active = recorder ?: return null
        val file = outputFile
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
        runCatching { active.stop() }
        runCatching { active.reset() }
        runCatching { active.release() }
        file?.delete()
        recorder = null
        outputFile = null
    }
}
