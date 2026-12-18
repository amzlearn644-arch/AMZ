package com.amz.admin.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Uses Supabase Auth's documented HTTPS REST endpoints directly.
 * This avoids initializing the Supabase Kotlin/Ktor client during app startup.
 */
object Auth {
    private const val PREFS = "amz_admin_auth"
    private const val ACCESS = "access_token"
    private const val REFRESH = "refresh_token"
    private const val USER_ID = "user_id"
    private const val EXPIRES_AT = "expires_at"

    private lateinit var prefs: SharedPreferences

    fun initialize(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    private fun requireInitialized() {
        check(::prefs.isInitialized) { "Auth has not been initialized" }
    }

    suspend fun signIn(identifier: String, password: String) = withContext(Dispatchers.IO) {
        requireInitialized()
        val normalized = identifier.trim()
        val emails = if (normalized.matches(Regex("^09[0-9]{9}$"))) {
            listOf("${normalized}@phone.rozhinagram.app")
        } else {
            listOf("${normalized.lowercase()}@users.amz.chat", "${normalized.lowercase()}@amz.local")
        }

        var lastError: Exception? = null
        for (email in emails) {
            try {
                val response = authRequest("token?grant_type=password", JSONObject()
                    .put("email", email)
                    .put("password", password))
                saveSession(response)
                return@withContext
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IllegalArgumentException(
            if (normalized.matches(Regex("^09[0-9]{9}$"))) "شماره تلفن یا رمز عبور اشتباه است."
            else "نام کاربری یا رمز عبور اشتباه است.",
            lastError
        )
    }

    fun currentUserId(): String? {
        requireInitialized()
        return prefs.getString(USER_ID, null)
    }

    suspend fun token(): String? = withContext(Dispatchers.IO) {
        requireInitialized()
        val access = prefs.getString(ACCESS, null) ?: return@withContext null
        val expiresAt = prefs.getLong(EXPIRES_AT, 0L)
        if (expiresAt > System.currentTimeMillis() / 1000L + 60L) return@withContext access

        val refresh = prefs.getString(REFRESH, null) ?: run {
            clearSession()
            return@withContext null
        }
        try {
            val response = authRequest("token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh))
            saveSession(response)
            response.optString("access_token").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            clearSession()
            null
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        requireInitialized()
        val access = prefs.getString(ACCESS, null)
        if (!access.isNullOrBlank()) {
            try {
                val connection = openConnection("logout")
                connection.setRequestProperty("Authorization", "Bearer $access")
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.outputStream.use { }
                connection.responseCode
                connection.disconnect()
            } catch (_: Exception) { }
        }
        clearSession()
    }

    private fun saveSession(json: JSONObject) {
        val user = json.optJSONObject("user")
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        val userId = user?.optString("id").orEmpty()
        check(access.isNotBlank() && refresh.isNotBlank() && userId.isNotBlank()) {
            "پاسخ ورود سرور کامل نیست."
        }
        val expiresIn = json.optLong("expires_in", 3600L)
        prefs.edit()
            .putString(ACCESS, access)
            .putString(REFRESH, refresh)
            .putString(USER_ID, userId)
            .putLong(EXPIRES_AT, System.currentTimeMillis() / 1000L + expiresIn)
            .apply()
    }

    private fun clearSession() {
        prefs.edit().clear().apply()
    }

    private fun authRequest(path: String, body: JSONObject): JSONObject {
        val connection = openConnection(path)
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(raw).optString("msg").ifBlank { JSONObject(raw).optString("message") } }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "ورود ناموفق بود (HTTP $status)")
            }
            return JSONObject(raw)
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(path: String): HttpURLConnection {
        val url = URL("${com.amz.admin.BuildConfig.SUPABASE_URL}/auth/v1/$path")
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("apikey", com.amz.admin.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Accept", "application/json")
        }
    }
}
