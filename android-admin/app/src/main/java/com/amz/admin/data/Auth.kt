package com.amz.admin.data

import com.amz.admin.BuildConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth as AuthPlugin
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email

object Auth {
    private val client by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
            install(AuthPlugin) { alwaysAutoRefresh = true; autoLoadFromStorage = true }
        }
    }
    suspend fun signIn(identifier: String, password: String) {
        val normalized = identifier.trim()
        val email = if (normalized.matches(Regex("^09[0-9]{9}$"))) "${normalized}@phone.rozhinagram.app" else "${normalized.lowercase()}@users.amz.chat"
        try { client.auth.signInWith(Email) { this.email = email; this.password = password } }
        catch (first: Exception) {
            if (email.endsWith("@users.amz.chat")) {
                client.auth.signInWith(Email) { this.email = "${normalized.lowercase()}@amz.local"; this.password = password }
            } else throw IllegalArgumentException("شماره تلفن/نام کاربری یا رمز عبور اشتباه است.")
        }
    }
    fun currentUserId(): String? = client.auth.currentUserOrNull()?.id
    fun token(): String? = client.auth.currentSessionOrNull()?.accessToken
    suspend fun signOut() = client.auth.signOut()
}
