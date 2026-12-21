package com.amz.messenger.data

import android.content.Context
import android.util.Log
import com.amz.messenger.PushRegistration
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import io.github.jan.supabase.auth.auth
import android.util.Base64
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AuthRepository {
    private val auth = SupabaseProvider.client.auth
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signIn(identifier: String, password: String) {
        val normalized = identifier.trim().map { ch -> if (ch in '۰'..'۹') ('0'.code + (ch.code - '۰'.code)).toChar() else ch }.joinToString("")
        if (normalized.matches(Regex("^09[0-9]{9}$"))) {
            try {
                auth.signInWith(Email) {
                    email = syntheticPhoneEmail(normalized)
                    this.password = password
                }
            } catch (_: Exception) {
                throw IllegalArgumentException("شماره تلفن یا رمز عبور اشتباه است.")
            }
            return
        }

        // One-time compatibility path for existing accounts that still need to add a phone number.
        require(normalized.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "شماره تلفن باید ۱۱ رقم و با 09 شروع شود."
        }
        try {
            auth.signInWith(Email) {
                email = syntheticEmail(normalized.lowercase())
                this.password = password
            }
        } catch (_: Exception) {
            try {
                auth.signInWith(Email) {
                    email = legacySyntheticEmail(normalized.lowercase())
                    this.password = password
                }
            } catch (_: Exception) {
                throw IllegalArgumentException("شماره تلفن/نام کاربری یا رمز عبور اشتباه است.")
            }
        }
    }

    suspend fun checkUsernameAvailability(username: String): Boolean {
        val clean = username.trim().removePrefix("@").lowercase()
        require(clean.matches(Regex("^[a-z0-9_]{3,24}$"))) { "نام کاربری باید ۳ تا ۲۴ حرف انگلیسی، عدد یا _ باشد." }
        return withContext(Dispatchers.IO) {
            val connection = (URL(com.amz.messenger.BuildConfig.SUPABASE_URL + "/functions/v1/check-username").openConnection() as HttpURLConnection)
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 12_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer " + com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.outputStream.use { it.write(JSONObject().put("username", clean).toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw IllegalStateException("بررسی نام کاربری فعلاً در دسترس نیست.")
                JSONObject(body).optBoolean("available", false)
            } finally { connection.disconnect() }
        }
    }

    suspend fun register(username: String, displayName: String, phoneNumber: String, password: String) {
        require(username.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "نام کاربری باید ۳ تا ۲۴ حرف انگلیسی، عدد یا _ باشد."
        }
        val normalizedPhone = phoneNumber.map { ch -> if (ch in '۰'..'۹') ('0'.code + (ch.code - '۰'.code)).toChar() else ch }.joinToString("")
        require(normalizedPhone.matches(Regex("^09[0-9]{9}$"))) {
            "شماره تلفن باید دقیقاً ۱۱ رقم و با 09 شروع شود."
        }
        require(password.length >= 8) { "رمز عبور باید حداقل ۸ کاراکتر باشد." }

        withContext(Dispatchers.IO) {
            val url = URL(com.amz.messenger.BuildConfig.SUPABASE_URL + "/functions/v1/register-username")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer " + com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                val payload = json.encodeToString(
                    RegisterRequest.serializer(),
                    RegisterRequest(username.lowercase(), displayName.ifBlank { username }, normalizedPhone, password)
                )
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                    throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "ثبت‌نام انجام نشد. دوباره تلاش کن.")
                }
            } finally {
                connection.disconnect()
            }
        }
        signIn(normalizedPhone, password)
    }

    suspend fun setPhoneNumber(phoneNumber: String) {
        val normalizedPhone = phoneNumber.map { ch -> if (ch in '۰'..'۹') ('0'.code + (ch.code - '۰'.code)).toChar() else ch }.joinToString("")
        require(normalizedPhone.matches(Regex("^09[0-9]{9}$"))) {
            "شماره تلفن باید دقیقاً ۱۱ رقم و با 09 شروع شود."
        }
        val token = auth.currentSessionOrNull()?.accessToken
            ?: throw IllegalStateException("نشست کاربری معتبر نیست. دوباره وارد شو.")
        withContext(Dispatchers.IO) {
            val url = URL(com.amz.messenger.BuildConfig.SUPABASE_URL + "/functions/v1/set-phone-number")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 25_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer " + token)
                val payload = JSONObject().put("phone_number", normalizedPhone).toString()
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                    throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "ثبت شماره تلفن ناموفق بود.")
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun awaitSessionInitialization() = auth.awaitInitialization()

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        require(currentPassword.isNotBlank()) { "رمز فعلی را وارد کن." }
        require(newPassword.length >= 8) { "رمز جدید باید حداقل ۸ کاراکتر باشد." }
        require(newPassword != currentPassword) { "رمز جدید باید با رمز فعلی متفاوت باشد." }
        check(auth.currentUserOrNull() != null) { "نشست کاربری معتبر نیست؛ دوباره وارد شو." }
        // Supabase Auth validates currentPassword on the server before accepting the new password.
        auth.updateUser {
            password = newPassword
            this.currentPassword = currentPassword
        }
    }

    suspend fun deleteAccount(context: Context) {
        val token = auth.currentSessionOrNull()?.accessToken
            ?: throw IllegalStateException("نشست کاربری معتبر نیست؛ دوباره وارد شو.")
        withContext(Dispatchers.IO) {
            val url = URL(com.amz.messenger.BuildConfig.SUPABASE_URL + "/functions/v1/delete-account")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer " + token)
                connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                    throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "حذف حساب ناموفق بود. دوباره تلاش کن.")
                }
            } finally {
                connection.disconnect()
            }
        }
        // Suppress any already queued notification before ending the session.
        PushRegistration.markSignedOut(context)
        // Revoke the local session immediately after the server confirms deletion.
        auth.signOut()
    }

    suspend fun signOut(context: Context) {
        // Hide queued/stale notifications immediately, even if the device is offline.
        PushRegistration.markSignedOut(context)
        // Account deletion may already have cleared the local session.
        if (auth.currentSessionOrNull() != null) {
            // Clear this installation's server token before ending the authenticated session.
            runCatching {
                SupabaseProvider.client.postgrest.rpc("unregister_my_device_push_token", buildJsonObject {
                    put("p_device_id", PushRegistration.currentDeviceId(context))
                })
            }.onFailure {
                Log.w("AMZ-Push", "Could not clear this device's push token during sign out.", it)
            }
            auth.signOut()
        }
    }

    fun currentUserId(): String? = auth.currentUserOrNull()?.id

    fun accessToken(): String? = auth.currentSessionOrNull()?.accessToken

    suspend fun hasVerifiedMfaFactor(): Boolean =
        runCatching { getVerifiedMfaFactors().isNotEmpty() }.getOrDefault(false)

    suspend fun getVerifiedMfaFactors(): List<MfaFactorOption> =
        SupabaseProvider.client.auth.mfa.retrieveFactorsForCurrentUser()
            .filter { it.factorType == "totp" && it.isVerified }
            .map { MfaFactorOption(it.id, it.friendlyName?.takeIf(String::isNotBlank) ?: "Authenticator") }

    suspend fun requiresMfaChallenge(): Boolean {
        val token = SupabaseProvider.client.auth.currentSessionOrNull()?.accessToken ?: return false
        if (!hasVerifiedMfaFactor()) return false
        val payload = token.split(".").getOrNull(1) ?: return false
        val decoded = runCatching { String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)) }.getOrDefault("")
        return runCatching { JSONObject(decoded).optString("aal") != "aal2" }.getOrDefault(false)
    }

    suspend fun verifyMfaChallenge(code: String, factorId: String? = null): Boolean {
        val factors = SupabaseProvider.client.auth.mfa.retrieveFactorsForCurrentUser()
        val factor = factors.firstOrNull {
            it.factorType == "totp" && it.isVerified && (factorId == null || it.id == factorId)
        } ?: return false
        val challenge = SupabaseProvider.client.auth.mfa.createChallenge(factorId = factor.id)
        SupabaseProvider.client.auth.mfa.verifyChallenge(
            factorId = factor.id,
            challengeId = challenge.id,
            code = code
        )
        return true
    }

    suspend fun disableMfaFactors() {
        val factors = SupabaseProvider.client.auth.mfa.retrieveFactorsForCurrentUser()
        factors.forEach { SupabaseProvider.client.auth.mfa.unenroll(factorId = it.id) }
    }

}

data class MfaFactorOption(val id: String, val name: String)

internal fun syntheticEmail(username: String): String = username.lowercase() + "@users.amz.chat"

internal fun syntheticPhoneEmail(phoneNumber: String): String = phoneNumber + "@phone.rozhinagram.app"

private fun legacySyntheticEmail(username: String): String = username.lowercase() + "@amz.local"

@Serializable
private data class RegisterRequest(
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("phone_number") val phoneNumber: String,
    val password: String
)
