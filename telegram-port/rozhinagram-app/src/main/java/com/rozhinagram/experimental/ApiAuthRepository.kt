package com.rozhinagram.experimental

import android.content.Context
import com.rozhinagram.port.domain.AuthRepository
import com.rozhinagram.port.domain.AuthUser
import com.rozhinagram.port.domain.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HTTP adapter for the isolated Rozhinagram auth API. Never points at production by default. */
internal class ApiAuthRepository(
    context: Context,
    baseUrl: String
) : AuthRepository {
    private val tokenStore = AuthTokenStore(context)
    private val base = baseUrl.trim().trimEnd('/')

    init {
        require(base.startsWith("https://") || base.startsWith("http://10.0.2.2") || base.startsWith("http://localhost")) {
            "آدرس سرور باید HTTPS باشد (به‌جز محیط توسعه محلی)."
        }
    }

    override suspend fun register(phone: String, username: String, password: String) =
        authenticate("/v1/auth/register", JSONObject().put("phone", phone).put("username", username).put("password", password))

    override suspend fun login(identifier: String, password: String) =
        authenticate("/v1/auth/login", JSONObject().put("identifier", identifier).put("password", password))

    private suspend fun authenticate(path: String, body: JSONObject): RepositoryResult<AuthUser> = withContext(Dispatchers.IO) {
        try {
            val response = request(path, body)
            val userJson = response.getJSONObject("user")
            val user = AuthUser(userJson.getString("id"), userJson.getString("phone"), userJson.getString("username"))
            tokenStore.put("access_token", response.getString("accessToken"))
            tokenStore.put("refresh_token", response.getString("refreshToken"))
            tokenStore.put("user_id", user.id)
            RepositoryResult.Success(user)
        } catch (error: ApiException) {
            RepositoryResult.Failure(error.message ?: "ارتباط با سرور ناموفق بود")
        } catch (_: Exception) {
            RepositoryResult.Failure("سرور در دسترس نیست؛ اتصال اینترنت و آدرس سرور را بررسی کن.")
        }
    }

    suspend fun restoreSession(): RepositoryResult<AuthUser> = withContext(Dispatchers.IO) {
        val access = tokenStore.get("access_token")
        if (access.isNullOrBlank()) return@withContext RepositoryResult.Failure("نشستی ذخیره نشده است.")
        try {
            val connection = (URL(base + "/v1/auth/me").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer $access")
                setRequestProperty("Accept", "application/json")
            }
            val responseText: String
            val status: Int
            try {
                status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } finally { connection.disconnect() }
            if (status !in 200..299) {
                tokenStore.clear()
                return@withContext RepositoryResult.Failure("نشست قبلی منقضی شده است؛ دوباره وارد شو.")
            }
            val userJson = JSONObject(responseText).getJSONObject("user")
            val user = AuthUser(userJson.getString("id"), userJson.getString("phone"), userJson.getString("username"))
            tokenStore.put("user_id", user.id)
            RepositoryResult.Success(user)
        } catch (_: Exception) {
            RepositoryResult.Failure("بررسی نشست ذخیره‌شده ممکن نشد.")
        }
    }

    override suspend fun currentUserId(): String? = tokenStore.get("user_id")

    override suspend fun signOut() {
        withContext(Dispatchers.IO) {
            val refresh = tokenStore.get("refresh_token")
            try {
                if (refresh != null) request("/v1/auth/logout", JSONObject().put("refreshToken", refresh))
            } catch (_: Exception) { /* Local credentials are cleared even if the server is unreachable. */ }
            tokenStore.clear()
        }
    }

    private fun request(path: String, body: JSONObject): JSONObject {
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = try { JSONObject(text).optString("message", "درخواست ناموفق بود") }
                    catch (_: Exception) { "درخواست ناموفق بود (HTTP $code)" }
                throw ApiException(message)
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private class ApiException(message: String) : Exception(message)
}
