package com.amz.messenger

import android.app.Application
import com.amz.messenger.data.SupabaseProvider
import coil3.ImageLoader
import coil3.ImageLoaderFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.gif.GifDecoder
import java.io.File

class AMZApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        SupabaseProvider.initialize(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components { add(GifDecoder.Factory()) }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    // Keep downloaded avatars and chat media across app restarts.
                    .directory(File(filesDir, "rozhinagram_media_cache"))
                    .maxSizeBytes(300L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
