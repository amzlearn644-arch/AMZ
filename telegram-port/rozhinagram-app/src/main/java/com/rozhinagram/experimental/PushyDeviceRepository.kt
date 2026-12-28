package com.rozhinagram.experimental

import android.app.Activity
import com.rozhinagram.port.domain.PushRegistrationRepository
import com.rozhinagram.port.domain.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.pushy.sdk.Pushy

/** Registers a Pushy token on-device and associates it with the authenticated API account. */
internal class PushyDeviceRepository(
    private val activity: Activity,
    private val messaging: ApiMessagingRepository
) : PushRegistrationRepository {
    private val tokenStore = AuthTokenStore(activity)

    suspend fun isPushEnabled(): RepositoryResult<Boolean> = messaging.isPushEnabled()

    override suspend fun registerCurrentDevice(): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        try {
            when (val status = messaging.isPushEnabled()) {
                is RepositoryResult.Failure -> return@withContext status
                is RepositoryResult.Success -> if (!status.value) {
                    return@withContext RepositoryResult.Failure("کلید Pushy روی سرور تنظیم نشده؛ دستگاه ثبت نشد.")
                }
            }
            val token = Pushy.register(activity)
            tokenStore.put(TOKEN_KEY, token)
            messaging.registerPushDevice(token)
        } catch (error: Exception) {
            RepositoryResult.Failure(error.message ?: "ثبت دستگاه در Pushy ناموفق بود.")
        }
    }

    override suspend fun unregisterCurrentDevice(): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        val token = tokenStore.get(TOKEN_KEY)?.takeIf { it.isNotBlank() }
            ?: return@withContext RepositoryResult.Success(Unit)
        when (val result = messaging.unregisterPushDevice(token)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> {
                try {
                    Pushy.unregister(activity)
                    tokenStore.put(TOKEN_KEY, "")
                    RepositoryResult.Success(Unit)
                } catch (error: Exception) {
                    RepositoryResult.Failure(error.message ?: "لغو ثبت دستگاه در Pushy ناموفق بود.")
                }
            }
        }
    }

    suspend fun updateActiveChat(chatId: String?): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        val token = tokenStore.get(TOKEN_KEY)?.takeIf { it.isNotBlank() }
            ?: return@withContext RepositoryResult.Success(Unit)
        messaging.updatePushPresence(token, chatId)
    }

    companion object {
        private const val TOKEN_KEY = "pushy_device_token"
    }
}
