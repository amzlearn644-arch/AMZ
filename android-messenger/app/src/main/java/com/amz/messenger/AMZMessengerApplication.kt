package com.amz.messenger

import android.app.Application
import android.util.Log
import me.pushy.sdk.Pushy

class AMZMessengerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { Pushy.toggleForegroundService(true, this) }
            .onFailure { Log.e("Pushy", "Could not enable persistent notification service", it) }
    }
}
