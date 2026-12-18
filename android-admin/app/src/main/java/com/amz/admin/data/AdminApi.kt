package com.amz.admin.data

import com.amz.admin.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AdminUser(val id: String, val phone: String, val displayName: String, val username: String)

object AdminApi {
    suspend fun listUsers(): List<AdminUser> = request("list", null)
    suspend fun deleteUser(id: String) { request("delete", JSONObject().put("user_id", id)) }
    private suspend fun request(action: String, payload: JSONObject?): List<AdminUser> = withContext(Dispatchers.IO) {
        val token = Auth.token() ?: error("نشست منقضی شده است؛ دوباره وارد شو.")
        val connection = (URL(BuildConfig.SUPABASE_URL + "/functions/v1/admin-users").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer " + token)
            val body = (payload ?: JSONObject()).put("action", action).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(response.ifBlank { "{}" })
            if (status !in 200..299) throw IllegalStateException(json.optString("message", "درخواست ناموفق بود (HTTP $status)"))
            if (action == "delete") return@withContext emptyList()
            val arr = json.optJSONArray("users") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    add(AdminUser(item.optString("id"), item.optString("phone_number"), item.optString("display_name"), item.optString("username")))
                }
            }
        } finally { connection.disconnect() }
    }
}
