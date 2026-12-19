package com.amz.messenger

import android.content.Context
import android.util.Log
import com.amz.messenger.data.SupabaseProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonNull
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import java.util.UUID

object PushRegistration {
    fun initialize(context: Context) {
        register(context, null)
        val app = runCatching {
            FirebaseApp.getApps(context).firstOrNull() ?: run {
                val apiKey = BuildConfig.FIREBASE_API_KEY
                val appId = BuildConfig.FIREBASE_APP_ID
                val projectId = BuildConfig.FIREBASE_PROJECT_ID
                val senderId = BuildConfig.FIREBASE_SENDER_ID
                if (listOf(apiKey, appId, projectId, senderId).any { it.isBlank() }) {
                    Log.w("AMZ-Push", "Firebase Messaging is not configured in this build; no FCM token can be registered.")
                    return
                }
                FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                    .setApiKey(apiKey).setApplicationId(appId).setProjectId(projectId)
                    .setGcmSenderId(senderId).build())
            }
        }.getOrNull() ?: return
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> register(context, token) }
            .addOnFailureListener { error -> Log.e("AMZ-Push", "Could not obtain an FCM registration token", error) }
    }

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

    fun register(context: Context, token: String?) {
        val deviceId = currentDeviceId(context)
        val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(100)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                SupabaseProvider.client.postgrest.rpc("register_device", buildJsonObject {
                    put("p_device_id", deviceId)
                    put("p_device_name", deviceName)
                    if (token == null) put("p_push_token", JsonNull) else put("p_push_token", token)
                    put("p_app_version", BuildConfig.VERSION_NAME)
                })
            }
        }
    }

    fun currentDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("amz_device", Context.MODE_PRIVATE)
        return prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }
}
