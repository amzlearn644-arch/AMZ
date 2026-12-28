package com.rozhinagram.experimental

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.rozhinagram.port.domain.RepositoryResult
import com.rozhinagram.port.domain.SendMessageCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Handles inline reply and mark-as-read actions from Pushy notifications. */
class PushActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val chatId = intent.getStringExtra(EXTRA_CHAT_ID).orEmpty()
                if (chatId.isBlank() || BuildConfig.API_BASE_URL.isBlank()) return@launch
                val repository = ApiMessagingRepository(context, BuildConfig.API_BASE_URL)
                when (intent.action) {
                    ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_REPLY_TEXT)?.toString()?.trim().orEmpty()
                        if (text.isNotEmpty()) repository.sendMessage(SendMessageCommand(chatId, text))
                    }
                    ACTION_MARK_READ -> repository.markChatRead(chatId)
                }
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, chatId.hashCode())
                NotificationManagerCompat.from(context).cancel(notificationId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.rozhinagram.experimental.PUSH_REPLY"
        const val ACTION_MARK_READ = "com.rozhinagram.experimental.PUSH_MARK_READ"
        const val EXTRA_CHAT_ID = "chat_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_REPLY_TEXT = "reply_text"
    }
}
