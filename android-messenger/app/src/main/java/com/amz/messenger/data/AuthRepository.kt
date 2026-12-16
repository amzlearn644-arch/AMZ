package com.amz.messenger.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.post
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

class AuthRepository {
    private val auth = SupabaseProvider.client.auth
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signIn(username: String, password: String) {
        require(username.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "نام کاربری باید ۳ تا ۲۴ حرف انگلیسی، عدد یا _ باشد."
        }
        auth.signInWith(Email) {
            email = syntheticEmail(username)
            this.password = password
        }
    }

    suspend fun register(username: String, displayName: String, password: String) {
        require(username.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "نام کاربری باید ۳ تا ۲۴ حرف انگلیسی، عدد یا _ باشد."
        }
        require(password.length >= 8) { "رمز عبور باید حداقل ۸ کاراکتر باشد." }

        val connection = withContext(Dispatchers.IO) {
            val url = URL("\${com.amz.messenger.BuildConfig.SUPABASE_URL}/functions/v1/register-username")
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer \${com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY}")
                val payload = json.encodeToString(
                    RegisterRequest.serializer(),
                    RegisterRequest(username.lowercase(), displayName.ifBlank { username }, password)
                )
                outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val status = responseCode
                val stream = if (status in 200..299) inputStream else errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw IllegalStateException(parseError(body, "ثبت‌نام انجام نشد."))
                }
                disconnect()
                body
            }
        }
        // The Edge Function creates a confirmed Auth user. Sign in through the public Auth endpoint.
        connection.length
        signIn(username, password)
    }

    suspend fun signOut() = auth.signOut()

    fun currentUserId(): String? = auth.currentUserOrNull()?.id

    fun accessToken(): String? = auth.currentSessionOrNull()?.accessToken

    private fun syntheticEmail(username: String) = "\${username.lowercase()}@users.amz.chat"

    private fun parseError(body: String, fallback: String): String = try {
        json.parseToJsonElement(body).let { element ->
            element.toString().substringAfter("\\"message\\":\\"").substringBefore("\\"")
                .ifBlank { fallback }
        }
    } catch (_: Exception) { fallback }

    @Serializable
    private data class RegisterRequest(
        val username: String,
        @kotlinx.serialization.SerialName("display_name") val displayName: String,
        val password: String
    )
}
