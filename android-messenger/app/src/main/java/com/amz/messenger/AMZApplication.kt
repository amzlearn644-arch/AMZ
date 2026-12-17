package com.amz.messenger

import android.app.Application
import com.amz.messenger.data.SupabaseProvider
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.gif.GifDecoder
import okio.Path.Companion.toOkioPath

class AMZApplication : Application() {
    lateinit var imageLoader: ImageLoader
        private set
    override fun onCreate() {
        super.onCreate()
        SupabaseProvider.initialize(this)
        imageLoader = ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(this, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("rozhi-image-cache").toOkioPath())
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .components { add(GifDecoder.Factory()) }
            .crossfade(180)
            .build()
    }
}
