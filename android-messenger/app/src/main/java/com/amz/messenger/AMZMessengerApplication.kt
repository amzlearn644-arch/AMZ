package com.amz.messenger

import android.app.Application
import android.util.Log
import me.pushy.sdk.Pushy

/**
 * Starts Pushy's persistent remote-messaging service before the activity lifecycle.
 * This keeps the notification connection alive when Android removes the app task.
 */
class AMZMessengerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            Pushy.toggleForegroundService(true, this)
        }.onFailure {
            Log.e("Pushy", "Could not enable persistent notification service", it)
        }
    }
}
