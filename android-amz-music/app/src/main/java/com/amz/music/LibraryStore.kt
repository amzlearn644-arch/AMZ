package com.amz.music

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LibraryStore(context: Context) {
    private val prefs = context.getSharedPreferences("amz_music_library", Context.MODE_PRIVATE)

    var isPersian: Boolean
        get() = prefs.getBoolean("language_fa", false)
        set(value) { prefs.edit().putBoolean("language_fa", value).apply() }

    var isDarkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) { prefs.edit().putBoolean("dark_theme", value).apply() }

    fun favorites(): Set<Long> = readLongSet("favorites")
    fun toggleFavorite(trackId: Long): Set<Long> {
        val values = favorites().toMutableSet()
        if (!values.add(trackId)) values.remove(trackId)
        writeLongSet("favorites", values)
        return values
    }

    fun playlists(): List<UserPlaylist> {
        val raw = prefs.getString("playlists", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val ids = item.optJSONArray("trackIds") ?: JSONArray()
                UserPlaylist(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    trackIds = (0 until ids.length()).map { ids.getLong(it) },
                    createdAt = item.optLong("createdAt")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun createPlaylist(name: String): List<UserPlaylist> {
        val clean = name.trim()
        if (clean.isEmpty()) return playlists()
        val list = playlists().toMutableList()
        list.add(UserPlaylist(UUID.randomUUID().toString(), clean, emptyList(), System.currentTimeMillis()))
        savePlaylists(list)
        return list
    }

    fun deletePlaylist(id: String): List<UserPlaylist> {
        val list = playlists().filterNot { it.id == id }
        savePlaylists(list)
        return list
    }

    fun addToPlaylist(playlistId: String, trackId: Long): List<UserPlaylist> {
        val list = playlists().map { playlist ->
            if (playlist.id == playlistId && trackId !in playlist.trackIds) {
                playlist.copy(trackIds = playlist.trackIds + trackId)
            } else playlist
        }
        savePlaylists(list)
        return list
    }

    fun removeFromPlaylist(playlistId: String, trackId: Long): List<UserPlaylist> {
        val list = playlists().map { playlist ->
            if (playlist.id == playlistId) playlist.copy(trackIds = playlist.trackIds - trackId) else playlist
        }
        savePlaylists(list)
        return list
    }

    fun recentIds(): List<Long> = readLongList("recent")
    fun addRecent(trackId: Long) {
        val updated = (listOf(trackId) + recentIds().filterNot { it == trackId }).take(100)
        writeLongList("recent", updated)
    }

    fun saveLyrics(trackId: Long, text: String) {
        prefs.edit().putString("lyrics_$trackId", text).apply()
    }
    fun lyrics(trackId: Long): String? = prefs.getString("lyrics_$trackId", null)

    private fun savePlaylists(list: List<UserPlaylist>) {
        val array = JSONArray()
        list.forEach { playlist ->
            val ids = JSONArray()
            playlist.trackIds.forEach(ids::put)
            array.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("name", playlist.name)
                    .put("trackIds", ids)
                    .put("createdAt", playlist.createdAt)
            )
        }
        prefs.edit().putString("playlists", array.toString()).apply()
    }

    private fun readLongSet(key: String): Set<Long> = readLongList(key).toSet()
    private fun writeLongSet(key: String, value: Set<Long>) = writeLongList(key, value.toList())

    private fun readLongList(key: String): List<Long> {
        val raw = prefs.getString(key, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getLong(it) }
        }.getOrDefault(emptyList())
    }

    private fun writeLongList(key: String, value: List<Long>) {
        val array = JSONArray()
        value.forEach(array::put)
        prefs.edit().putString(key, array.toString()).apply()
    }
}
