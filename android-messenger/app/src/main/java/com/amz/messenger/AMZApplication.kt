package com.amz.messenger

import android.app.Application
import coil3.ImageLoader
import coil3.ImageLoaderFactory
import coil3.gif.GifDecoder

class AMZApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(GifDecoder.Factory()) }
            .build()
}
