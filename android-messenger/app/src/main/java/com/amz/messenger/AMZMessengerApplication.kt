package com.amz.messenger

import android.app.Application
import android.util.Log
import me.pushy.sdk.Pushy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Starts Pushy's persistent remote-messaging service before the activity lifecycle.
 * This keeps the notification connection alive when Android removes the app task.
 */
/**
 * App-lifetime scope for cache writes and push requests. Chat screen disposal must
 * not cancel delivery after the message has already been committed to Supabase.
 */
object AMZBackgroundScope {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

class AMZMessengerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Keep Pushy's background/job delivery, but do not expose its permanent
        // "Connecting to notification service" foreground notification.
        runCatching {
            Pushy.toggleForegroundService(false, this)
        }.onFailure {
            Log.e("Pushy", "Could not enable persistent notification service", it)
        }
    }
}
