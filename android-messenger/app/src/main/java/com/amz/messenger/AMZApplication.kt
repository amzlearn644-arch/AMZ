package com.amz.messenger

import android.app.Application
import android.content.Context
import com.amz.messenger.data.SupabaseProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import java.io.File

class AMZApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        // The isolated TGPORT package reuses the already-configured Pushy app identity
        // from the production package. This must run before Pushy.register()/listen().
        if (BuildConfig.APPLICATION_ID == "com.rozhinagram.experimental.tgport") {
            runCatching { me.pushy.sdk.Pushy.setAppId("com.rozhinagram.app", this) }
                .onFailure { android.util.Log.e("Rozhinagram-Push", "Could not select the shared Pushy app identity", it) }
        }
        super.onCreate()
        runCatching { me.pushy.sdk.Pushy.toggleForegroundService(true, this) }
            .onFailure { android.util.Log.e("Rozhinagram-Push", "Could not enable Pushy foreground service", it) }
        SupabaseProvider.initialize(this)
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components { add(GifDecoder.Factory()) }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    // Keep downloaded avatars and chat media across app restarts.
                    .directory(File(context.filesDir, "rozhinagram_media_cache"))
                    .maxSizeBytes(300L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
