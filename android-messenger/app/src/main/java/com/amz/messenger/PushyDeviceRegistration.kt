package com.amz.messenger

import android.app.Activity
import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.pushy.sdk.Pushy
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Registers this installation's Pushy token against the currently signed-in account.
 * The Supabase service-role key remains server-side; this client sends only its user JWT.
 */
object PushyDeviceRegistration {
    private const val PREFS_NAME = "amz_push_registration"
    private const val DEVICE_ID_KEY = "device_id"

    suspend fun register(activity: Activity, accessToken: String) = withContext(Dispatchers.IO) {
        val pushToken = Pushy.register(activity)
        require(pushToken.isNotBlank()) { "Pushy returned an empty device token." }

        val preferences = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deviceId = preferences.getString(DEVICE_ID_KEY, null)
            ?: UUID.randomUUID().toString().also {
                preferences.edit().putString(DEVICE_ID_KEY, it).apply()
            }

        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val deviceName = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .take(120)
            .ifBlank { "Android device" }

        val payload = JSONObject()
            .put("device_id", deviceId)
            .put("device_name", deviceName)
            .put("platform", "android")
            .put("push_token", pushToken)
            .put("app_version", BuildConfig.VERSION_NAME)

        val connection = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/register-device")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $accessToken")
        }

        try {
            connection.outputStream.use {
                it.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val stream = connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("Push registration failed (HTTP $status): ${response.take(240)}")
            }
        } finally {
            connection.disconnect()
        }
    }
}
