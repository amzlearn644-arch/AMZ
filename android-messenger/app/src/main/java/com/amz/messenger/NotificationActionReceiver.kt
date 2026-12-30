package com.amz.messenger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Executes notification actions without opening the chat UI.
 * The receiver uses the persisted Supabase session and the same repository
 * operations as the in-app composer/read cursor.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID)
                    ?.takeIf { it.isNotBlank() } ?: return@launch
                val userId = runCatching {
                    SupabaseProvider.client.auth.currentUserOrNull()?.id
                }.getOrNull() ?: return@launch
                val repository = ChatRepository()

                when (intent.action) {
                    ACTION_REPLY -> {
                        val reply = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_REPLY)?.toString()?.trim()
                            ?.takeIf { it.isNotEmpty() } ?: return@launch
                        if (reply.length > 10_000) return@launch
                        repository.sendText(
                            conversationId = conversationId,
                            senderId = userId,
                            body = reply,
                            replyTo = intent.getStringExtra(EXTRA_MESSAGE_ID)
                        )
                        repository.markRead(conversationId, userId)
                    }
                    ACTION_MARK_READ -> repository.markRead(conversationId, userId)
                    else -> return@launch
                }

                val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE)
                    as? android.app.NotificationManager
                // Mark-as-read and reply both acknowledge the conversation, so clear
                // every visible notification belonging to this chat, not other chats.
                val tagged = runCatching {
                    notificationManager?.activeNotifications
                        ?.filter { it.tag == conversationId }
                        ?.forEach { notificationManager.cancel(it.tag, it.id) }
                }.isSuccess
                if (!tagged) {
                    intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1).takeIf { it >= 0 }?.let {
                        notificationManager?.cancel(it)
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("Rozhinagram-Push", "Notification action could not be completed", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.rozhinagram.app.NOTIFICATION_REPLY"
        const val ACTION_MARK_READ = "com.rozhinagram.app.NOTIFICATION_MARK_READ"
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_REPLY = "notification_reply_text"
    }
}
