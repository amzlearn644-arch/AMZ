package com.amz.messenger

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.amz.messenger.data.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.pushy.sdk.Pushy
import java.util.UUID

/**
 * Registers this installation with Pushy and stores its Pushy token in the
 * existing device_registrations.push_token column. The Pushy API key never
 * ships in the Android application.
 */
object PushRegistration {
    suspend fun initialize(context: Context) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        if (activity == null) {
            Log.w("AMZ-Push", "Pushy registration skipped because no Activity context is available.")
            return
        }
        try {
            // Pushy.register is synchronous and must not run on the main thread.
            // Passing the Activity lets the SDK request Android 13+ notification permission.
            val token = withContext(Dispatchers.IO) {
                Pushy.register(activity)
            }
            activity.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(PUSH_TOKEN_KEY, token)
                .apply()
            registerToken(activity.applicationContext, token)
            Pushy.listen(activity)
            Log.i("AMZ-Push", "Pushy device registration completed.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("AMZ-Push", "Pushy registration failed; chat messaging remains available.", error)
        }
    }

    suspend fun registerCurrentDevice(context: Context): Boolean {
        val deviceId = currentDeviceId(context)
        val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(100)
        val token = context.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
            .getString(PUSH_TOKEN_KEY, null)
        return runCatching {
            SupabaseProvider.client.postgrest.rpc("register_device", buildJsonObject {
                put("p_device_id", deviceId)
                put("p_device_name", deviceName)
                if (token == null) put("p_push_token", JsonNull) else put("p_push_token", token)
                put("p_app_version", BuildConfig.VERSION_NAME)
            })
            val allowed = SupabaseProvider.client.postgrest.rpc("check_current_device", buildJsonObject {
                put("p_device_id", deviceId)
            }).decodeAs<Boolean>()
            if (allowed) markSignedIn(context)
            allowed
        }.onFailure {
            Log.w("AMZ-Push", "Could not sync device registration with Supabase.", it)
        }.getOrDefault(false)
    }

    private suspend fun registerToken(context: Context, token: String) {
        val deviceId = currentDeviceId(context)
        val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(100)
        SupabaseProvider.client.postgrest.rpc("register_device", buildJsonObject {
            put("p_device_id", deviceId)
            put("p_device_name", deviceName)
            put("p_push_token", token)
            put("p_app_version", BuildConfig.VERSION_NAME)
        })
    }

    fun markSignedIn(context: Context) {
        context.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(ACCOUNT_SIGNED_IN_KEY, true).apply()
    }

    fun markSignedOut(context: Context) {
        context.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(ACCOUNT_SIGNED_IN_KEY, false).apply()
        // Remove notifications already posted for the account being signed out.
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager)
            ?.cancelAll()
    }

    fun currentDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("amz_device", Context.MODE_PRIVATE)
        return prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }

    private const val PUSH_PREFERENCES = "amz_push_preferences"
    private const val PUSH_TOKEN_KEY = "pushy_device_token"
    const val ACCOUNT_SIGNED_IN_KEY = "account_signed_in"
}
