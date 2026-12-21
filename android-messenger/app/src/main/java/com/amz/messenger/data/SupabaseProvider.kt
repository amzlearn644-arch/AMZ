package com.amz.messenger.data

import android.content.Context
import com.amz.messenger.BuildConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage

object SupabaseProvider {
    @Volatile private var applicationContext: Context? = null

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
    }

    fun applicationContext(): Context = applicationContext
        ?: error("AMZApplication must initialize SupabaseProvider before accessing application context.")

    val client by lazy {
        val appContext = applicationContext
            ?: error("AMZApplication must initialize SupabaseProvider before the client is accessed.")
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {
            install(Auth) {
                alwaysAutoRefresh = true
                autoLoadFromStorage = true
            }
            install(Postgrest)
            install(Realtime)
            install(Storage) {
                resumable {
                    cache = AmzResumableUploadCache(appContext)
                }
            }
        }
    }
}
