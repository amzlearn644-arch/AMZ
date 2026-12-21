package com.amz.messenger

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.amz.messenger.data.AuthRepository
import com.amz.messenger.data.ChatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles notification actions without opening the chat activity.
 * Work is moved off the receiver's main thread and bounded by goAsync().
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID)
                    ?.takeIf { it.isNotBlank() } ?: return@launch
                val userId = AuthRepository().currentUserId() ?: return@launch
                val repository = ChatRepository(appContext)
                when (intent.action) {
                    ACTION_REPLY -> {
                        val reply = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?: return@launch
                        val sent = repository.sendText(conversationId, userId, reply)
                        repository.notifyMessage(sent.id, AuthRepository().accessToken())
                    }
                    ACTION_MARK_READ -> repository.markRead(conversationId, userId)
                    else -> return@launch
                }
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.cancel(notificationId)
            } catch (_: Exception) {
                // Leave the original notification visible if the action could not be completed.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.amz.messenger.action.REPLY"
        const val ACTION_MARK_READ = "com.amz.messenger.action.MARK_READ"
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_TEXT_REPLY = "notification_reply_text"
    }
}
