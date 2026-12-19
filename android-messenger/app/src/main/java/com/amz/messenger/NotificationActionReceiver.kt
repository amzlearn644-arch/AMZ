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
import kotlinx.coroutines.withTimeout

/** Executes notification actions without opening the chat screen. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, conversationId.hashCode())
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(25_000) {
                    // A notification action can cold-start the process. Wait until
                    // Supabase has restored the persisted session before issuing RPCs.
                    SupabaseProvider.client.auth.awaitInitialization()
                    val repository = ChatRepository()
                    when (intent.action) {
                        ACTION_MARK_READ -> repository.markRead(conversationId, "")
                        ACTION_REPLY -> {
                            val reply = RemoteInput.getResultsFromIntent(intent)
                                ?.getCharSequence(KEY_TEXT_REPLY)?.toString()?.trim()
                            if (!reply.isNullOrBlank()) {
                                val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id
                                    ?: error("ورود منقضی شده است.")
                                repository.sendText(conversationId, userId, reply)
                                repository.markRead(conversationId, userId)
                            }
                        }
                        else -> return@withTimeout
                    }
                    (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                        .cancel(notificationId)
                }
            } catch (error: Exception) {
                Log.w("AMZ-Notification", "Notification action failed.", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.amz.messenger.NOTIFICATION_REPLY"
        const val ACTION_MARK_READ = "com.amz.messenger.NOTIFICATION_MARK_READ"
        const val EXTRA_CONVERSATION_ID = "notification_conversation_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_TEXT_REPLY = "notification_text_reply"
    }
}
