package com.amz.music

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.database.Cursor

class MediaCatalog(private val context: Context) {
    fun scan(): List<MusicTrack> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.IS_MUSIC
        )
        val result = ArrayList<MusicTrack>()
        val cursor: Cursor? = context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC"
        )
        cursor?.use { c ->
            val idIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val sizeIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val dateIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val dataIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val mimeIndex = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

            while (c.moveToNext()) {
                val id = c.getLong(idIndex)
                val path = c.getString(dataIndex).orEmpty()
                val duration = c.getLong(durationIndex)
                if (duration <= 0L) continue
                result += MusicTrack(
                    id = id,
                    title = c.getString(titleIndex)?.takeIf { it.isNotBlank() } ?: "Unknown title",
                    artist = c.getString(artistIndex)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                    album = c.getString(albumIndex)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown album",
                    durationMs = duration,
                    albumId = c.getLong(albumIdIndex),
                    contentUri = ContentUris.withAppendedId(collection, id),
                    folder = path.substringBeforeLast('/', "Music").ifBlank { "Music" },
                    sizeBytes = c.getLong(sizeIndex).coerceAtLeast(0L),
                    dateAddedSeconds = c.getLong(dateIndex),
                    mimeType = c.getString(mimeIndex).orEmpty()
                )
            }
        }
        return result
    }
}
