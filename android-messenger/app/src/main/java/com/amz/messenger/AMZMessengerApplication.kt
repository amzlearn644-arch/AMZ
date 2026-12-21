package com.amz.messenger

import android.app.Application
import android.util.Log
import me.pushy.sdk.Pushy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Configures Pushy before MainActivity calls Pushy.listen().
 * Its normal background/job delivery remains enabled without a permanent foreground notice.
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
