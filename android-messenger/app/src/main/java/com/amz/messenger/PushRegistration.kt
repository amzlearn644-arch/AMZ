package com.amz.messenger

import android.content.Context
import com.amz.messenger.data.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Device authorization remains separate from Pushy token registration.
 * The null push_token argument deliberately preserves an existing Pushy token
 * through the database RPC's null-safe update behavior.
 */
object PushRegistration {
    suspend fun registerCurrentDevice(context: Context): Boolean {
        val deviceId = currentDeviceId(context)
        val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(100)
        val allowed = try {
            SupabaseProvider.client.postgrest.rpc("register_device", buildJsonObject {
                put("p_device_id", deviceId)
                put("p_device_name", deviceName)
                put("p_push_token", JsonNull)
                put("p_app_version", BuildConfig.VERSION_NAME)
            })
            SupabaseProvider.client.postgrest.rpc("check_current_device", buildJsonObject {
                put("p_device_id", deviceId)
            }).decodeAs<Boolean>()
        } catch (error: Throwable) {
            // A temporary network outage is not proof that this device was revoked.
            // Keep the persisted authenticated session usable for offline cached chats.
            android.util.Log.w("Rozhinagram-Offline", "Could not verify device authorization while offline", error)
            return true
        }
        if (allowed) markSignedIn(context)
        return allowed
    }

    fun markSignedIn(context: Context) {
        context.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(ACCOUNT_SIGNED_OUT_KEY, false).apply()
    }

    fun markSignedOut(context: Context) {
        context.getSharedPreferences(PUSH_PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(ACCOUNT_SIGNED_OUT_KEY, true).apply()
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
    const val ACCOUNT_SIGNED_OUT_KEY = "account_signed_out"
}
