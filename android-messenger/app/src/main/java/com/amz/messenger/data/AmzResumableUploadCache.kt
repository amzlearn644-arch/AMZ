package com.amz.messenger.data

import android.content.Context
import io.github.jan.supabase.storage.resumable.CachePair
import io.github.jan.supabase.storage.resumable.Fingerprint
import io.github.jan.supabase.storage.resumable.ResumableCache
import io.github.jan.supabase.storage.resumable.ResumableCacheEntry
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Durable cache for Supabase TUS upload URLs.
 * Keeping this cache on disk lets WorkManager resume an upload after process death.
 */
class AmzResumableUploadCache(context: Context) : ResumableCache {
    private val preferences = context.applicationContext.getSharedPreferences(
        "amz_resumable_upload_cache",
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun set(fingerprint: Fingerprint, entry: ResumableCacheEntry) {
        preferences.edit().putString(fingerprint.value, json.encodeToString(entry)).apply()
    }

    override suspend fun get(fingerprint: Fingerprint): ResumableCacheEntry? =
        preferences.getString(fingerprint.value, null)?.let { encoded ->
            runCatching { json.decodeFromString<ResumableCacheEntry>(encoded) }.getOrNull()
        }

    override suspend fun remove(fingerprint: Fingerprint) {
        preferences.edit().remove(fingerprint.value).apply()
    }

    override suspend fun clear() {
        preferences.edit().clear().apply()
    }

    override suspend fun entries(): List<CachePair> =
        preferences.all.mapNotNull { (key, value) ->
            val fingerprint = Fingerprint(key) ?: return@mapNotNull null
            val encoded = value as? String ?: return@mapNotNull null
            runCatching {
                fingerprint to json.decodeFromString<ResumableCacheEntry>(encoded)
            }.getOrNull()
        }
}
