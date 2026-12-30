package com.amz.messenger.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class DownloadRecord(val id: Long, val fileName: String, val createdAt: Long = System.currentTimeMillis(), val url: String? = null)

data class DownloadStatus(val record: DownloadRecord, val status: String, val downloaded: Long, val total: Long)

class DownloadHistoryStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("amz_download_history", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun enqueue(url: String, fileName: String): Long {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setDescription("دانلود پیوست از AMZ")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, safeName)
        val id = manager.enqueue(request)
        val records = all() + DownloadRecord(id, fileName, url = url)
        prefs.edit().putString("records", json.encodeToString(records.takeLast(100))).apply()
        return id
    }

    fun all(): List<DownloadRecord> =
        runCatching { json.decodeFromString<List<DownloadRecord>>(prefs.getString("records", "[]") ?: "[]") }.getOrDefault(emptyList())

    fun statuses(): List<DownloadStatus> = all().map { record ->
        val query = DownloadManager.Query().setFilterById(record.id)
        val cursor = manager.query(query)
        cursor.use {
            if (it != null && it.moveToFirst()) {
                val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val label = when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> "کامل"
                    DownloadManager.STATUS_FAILED -> "ناموفق"
                    DownloadManager.STATUS_PAUSED -> "متوقف"
                    DownloadManager.STATUS_RUNNING -> "در حال دانلود"
                    DownloadManager.STATUS_PENDING -> "در صف"
                    else -> "نامشخص"
                }
                DownloadStatus(record, label, downloaded, total)
            } else DownloadStatus(record, "پیدا نشد", 0, 0)
        }
    }

    fun cancel(id: Long) { manager.remove(id) }

    /** Retry only while the original signed URL is still valid; otherwise caller must refresh it. */
    fun retry(id: Long): Long? {
        val record = all().firstOrNull { it.id == id } ?: return null
        val source = record.url?.takeIf { it.startsWith("https://") } ?: return null
        return enqueue(source, record.fileName)
    }
}
