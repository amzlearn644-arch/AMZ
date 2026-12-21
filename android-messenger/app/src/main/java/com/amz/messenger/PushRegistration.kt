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
        return runCatching {
            SupabaseProvider.client.postgrest.rpc("register_device", buildJsonObject {
                put("p_device_id", deviceId)
                put("p_device_name", deviceName)
                put("p_push_token", JsonNull)
                put("p_app_version", BuildConfig.VERSION_NAME)
            })
            SupabaseProvider.client.postgrest.rpc("check_current_device", buildJsonObject {
                put("p_device_id", deviceId)
            }).decodeAs<Boolean>()
        }.getOrDefault(false)
    }

    fun currentDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("amz_device", Context.MODE_PRIVATE)
        return prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }
}
