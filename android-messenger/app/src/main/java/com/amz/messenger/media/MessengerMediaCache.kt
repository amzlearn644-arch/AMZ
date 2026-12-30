/*
 * Shared bounded Media3 disk cache for Rozhinagram media.
 *
 * Adapts the shared-cache behavior of Telegram's MediaController using
 * AndroidX Media3. Supabase signed URLs are retained for network requests;
 * volatile query signatures are excluded from cache keys.
 */
package com.amz.messenger.media

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File

object MessengerMediaCache {
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    @Synchronized
    private fun cache(context: Context): SimpleCache {
        return cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "rozhinagram-media3"),
            LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { cache = it }
    }

    fun mediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        val app = context.applicationContext
        val upstream = DefaultDataSource.Factory(
            app,
            DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
        )
        val cached = CacheDataSource.Factory()
            .setCache(cache(app))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            // Keep the signed query in the key: stripping it could expose a
            // private cached object after an account switch or URL revocation.
            .setCacheKeyFactory { dataSpec -> dataSpec.uri.toString() }
        return DefaultMediaSourceFactory(cached)
    }
}
