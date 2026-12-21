package com.amz.messenger

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.pushy.sdk.Pushy
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Registers the Pushy token for the signed-in user.
 * Pushy.register(Activity) is blocking by design, so the complete flow runs on IO.
 * The same stable device_id is shared with the account/device authorization system.
 */
object PushyDeviceRegistration {
    suspend fun register(activity: Activity, accessToken: String) = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "Missing authenticated session token." }

        val pushToken = Pushy.register(activity).trim()
        require(pushToken.length in 16..512) { "Pushy returned an invalid device token." }

        val deviceId = PushRegistration.currentDeviceId(activity)
        val deviceName = listOf(Build.MANUFACTURER.orEmpty().trim(), Build.MODEL.orEmpty().trim())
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

        var lastError: Exception? = null
        repeat(3) { attempt ->
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/register-device")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }

                connection.outputStream.use {
                    it.write(payload.toString().toByteArray(Charsets.UTF_8))
                }

                val status = connection.responseCode
                if (status in 200..299) {
                    Log.i("Rozhinagram-Push", "Pushy device token registered successfully")
                    return@withContext
                }

                val response = (if (status >= 400) connection.errorStream else connection.inputStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty().take(240)
                val error = IOException("Pushy registration failed (HTTP $status): $response")
                if (status in 400..499 && status != 408 && status != 429) throw error
                lastError = error
            } catch (error: Exception) {
                lastError = error
            } finally {
                connection?.disconnect()
            }

            if (attempt < 2) Thread.sleep(400L * (attempt + 1))
        }

        throw lastError ?: IOException("Pushy device registration failed.")
    }
}
