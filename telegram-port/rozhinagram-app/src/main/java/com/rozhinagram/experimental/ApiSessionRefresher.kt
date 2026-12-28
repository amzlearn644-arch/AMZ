package com.rozhinagram.experimental

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Rotates the stored refresh token after an expired access token. Call on Dispatchers.IO. */
internal object ApiSessionRefresher {
    fun refresh(baseUrl: String, tokens: AuthTokenStore): Boolean {
        val refreshToken = tokens.get("refresh_token") ?: return false
        val connection = (URL(baseUrl.trimEnd('/') + "/v1/auth/refresh").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            connection.outputStream.use {
                it.write(JSONObject().put("refreshToken", refreshToken).toString().toByteArray(Charsets.UTF_8))
            }
            if (connection.responseCode !in 200..299) {
                if (connection.responseCode == 401) tokens.clear()
                false
            } else {
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                tokens.put("access_token", json.getString("accessToken"))
                tokens.put("refresh_token", json.getString("refreshToken"))
                tokens.put("user_id", json.getJSONObject("user").getString("id"))
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }
}
