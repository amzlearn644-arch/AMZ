package com.amz.messenger.data

import io.github.jan.supabase.storage.resumable.ResumableUpload
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates the live TUS upload objects so the transfer screen can pause/resume
 * the same upload without cancelling its WorkManager worker or losing its cache.
 */
object ActiveAttachmentUploads {
    private val uploads = ConcurrentHashMap<String, ResumableUpload>()

    fun register(id: String, upload: ResumableUpload) {
        uploads[id] = upload
    }

    fun unregister(id: String, upload: ResumableUpload) {
        uploads.remove(id, upload)
    }

    suspend fun pause(id: String): Boolean {
        val upload = uploads[id] ?: return false
        upload.pause()
        return true
    }

    suspend fun resume(id: String): Boolean {
        val upload = uploads[id] ?: return false
        upload.startOrResumeUploading()
        return true
    }

    suspend fun cancel(id: String): Boolean {
        val upload = uploads.remove(id) ?: return false
        upload.cancel()
        return true
    }
}
