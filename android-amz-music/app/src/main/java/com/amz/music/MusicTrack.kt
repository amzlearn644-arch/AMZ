package com.amz.music

import android.net.Uri

data class MusicTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val albumId: Long,
    val contentUri: Uri,
    val folder: String,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val mimeType: String
) {
    val artworkUri: Uri?
        get() = if (albumId > 0L) {
            Uri.parse("content://media/external/audio/albumart/$albumId")
        } else null
}

data class UserPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<Long>,
    val createdAt: Long
)

data class LyricLine(val timeMs: Long, val text: String)
