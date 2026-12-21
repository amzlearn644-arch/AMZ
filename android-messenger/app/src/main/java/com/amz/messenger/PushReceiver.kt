package com.amz.messenger

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput

/** Displays Pushy messages with the sender name and Telegram-style quick actions. */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Do not display delayed/queued private messages after the user signs out.
        val pushState = context.getSharedPreferences("amz_push_preferences", Context.MODE_PRIVATE)
        if (!pushState.getBoolean(PushRegistration.ACCOUNT_SIGNED_IN_KEY, false)) return
        val prefs = context.getSharedPreferences("amz_notification_preferences", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", true)) return

        val runtimePrefs = context.getSharedPreferences(
            "rozhinagram_notification_runtime",
            Context.MODE_PRIVATE
        )
        val conversationId = intent.getStringExtra("conversation_id")
        if (NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = runtimePrefs.getBoolean("app_in_foreground", false),
                activeConversationId = runtimePrefs.getString("active_conversation_id", null),
                incomingConversationId = conversationId
            )
        ) return

        val isEnglish = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getString("app_language", "fa") == "en"
        // The notification title is the person who sent the message, never the app name.
        val title = intent.getStringExtra("title")?.takeIf { it.isNotBlank() }
            ?: if (isEnglish) "New message" else "پیام جدید"
        val body = intent.getStringExtra("body") ?: intent.getStringExtra("message")
            ?: if (isEnglish) "New message" else "پیام جدید"
        val visibleBody = if (prefs.getBoolean("preview", true)) body
            else if (isEnglish) "New message" else "پیام جدید"
        val channelId = if (isEnglish) "rozhinagram_messages_en" else "rozhinagram_messages_fa"
        val channelName = if (isEnglish) "Messages" else "پیام‌ها"
        val notificationId = conversationId?.hashCode() ?: System.currentTimeMillis().toInt()

        val openChat = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("conversation_id", conversationId)
        }
        val contentIntent = PendingIntent.getActivity(
            context, notificationId, openChat,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_rozhinagram)
            .setContentTitle(title)
            .setContentText(visibleBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(visibleBody))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)

        if (!conversationId.isNullOrBlank()) {
            val markIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_READ
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val markPending = PendingIntent.getBroadcast(
                context, notificationId + 1, markIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_REPLY
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val replyPending = PendingIntent.getBroadcast(
                context, notificationId + 2, replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_TEXT_REPLY)
                .setLabel(if (isEnglish) "Write a reply…" else "نوشتن پاسخ…")
                .build()
            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                if (isEnglish) "Reply" else "پاسخ",
                replyPending
            ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()
            builder.addAction(replyAction)
            builder.addAction(
                android.R.drawable.ic_menu_view,
                if (isEnglish) "Mark as read" else "خوانده شد",
                markPending
            )
        }
        manager.notify(notificationId, builder.build())
    }
}
