package com.amz.messenger

import android.app.Application
import com.amz.messenger.data.SupabaseProvider

class AMZApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SupabaseProvider.initialize(this)
    }
}
