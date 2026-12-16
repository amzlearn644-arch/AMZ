package com.amz.messenger.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.gotrue.gotrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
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

        withContext(Dispatchers.IO) {
            val url = URL("${com.amz.messenger.BuildConfig.SUPABASE_URL}/functions/v1/register-username")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer ${com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY}")
                val payload = json.encodeToString(
                    RegisterRequest.serializer(),
                    RegisterRequest(username.lowercase(), displayName.ifBlank { username }, password)
                )
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                    throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "ثبت‌نام انجام نشد.")
                }
            } finally {
                connection.disconnect()
            }
        }
        signIn(username, password)
    }

    suspend fun awaitSessionInitialization() = auth.awaitInitialization()

    suspend fun signOut() = auth.signOut()

    fun currentUserId(): String? = auth.currentUserOrNull()?.id

    fun accessToken(): String? = auth.currentSessionOrNull()?.accessToken

    suspend fun requiresMfaChallenge(): Boolean {
        val (current, next) = SupabaseProvider.client.gotrue.mfa.getAuthenticatorAssuranceLevel()
        return current != next && next == "aal2"
    }

    suspend fun verifyMfaChallenge(code: String) {
        require(code.matches(Regex("^[0-9]{6}$"))) { "کد باید ۶ رقم باشد." }
        val factors = SupabaseProvider.client.gotrue.mfa.retrieveFactorsForCurrentUser()
        val factor = factors.firstOrNull() ?: error("عامل تأیید دومرحله‌ای پیدا نشد.")
        val challenge = SupabaseProvider.client.gotrue.mfa.createChallenge(factorId = factor.id)
        SupabaseProvider.client.gotrue.mfa.verifyChallenge(
            factorId = factor.id,
            challengeId = challenge.id,
            code = code
        )
    }

    private fun syntheticEmail(username: String) = "${username.lowercase()}@users.amz.chat"

    @Serializable
    private data class RegisterRequest(
        val username: String,
        @kotlinx.serialization.SerialName("display_name") val displayName: String,
        val password: String
    )
}
