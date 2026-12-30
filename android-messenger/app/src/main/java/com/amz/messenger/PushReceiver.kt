package com.amz.messenger

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import me.pushy.sdk.Pushy

/**
 * Handles data-only Pushy messages outside the Activity lifecycle.
 * It remains capable of displaying a notification after the app task is dismissed.
 */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pushState = context.getSharedPreferences("amz_push_preferences", Context.MODE_PRIVATE)
        if (pushState.getBoolean(PushRegistration.ACCOUNT_SIGNED_OUT_KEY, false)) return
        val notificationPrefs = context.getSharedPreferences(
            "amz_notification_preferences",
            Context.MODE_PRIVATE
        )
        if (!notificationPrefs.getBoolean("enabled", true)) return

        val runtimePrefs = context.getSharedPreferences(
            "rozhinagram_notification_runtime",
            Context.MODE_PRIVATE
        )
        val conversationId = intent.getStringExtra("conversation_id")
        val appIsForeground = runtimePrefs.getBoolean("app_in_foreground", false)
        val activeConversationId = runtimePrefs.getString("active_conversation_id", null)

        // Do not alert only when the user is already viewing this exact conversation.
        if (NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = appIsForeground,
                activeConversationId = activeConversationId,
                incomingConversationId = conversationId
            )
        ) return

        val isEnglish = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getString("app_language", "fa") == "en"
        val genericBody = if (isEnglish) "New message" else "پیام جدید"
        // The app name is always the notification title. Keep sender identity
        // in the message line, including for older payloads that used title=sender.
        val senderName = intent.getStringExtra("sender")?.trim()?.takeIf { it.isNotEmpty() }
            ?: intent.getStringExtra("title")?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals(NotificationContentFormatter.APP_TITLE, ignoreCase = true) }
        val rawBody = intent.getStringExtra("body")
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("message")?.takeIf { it.isNotBlank() }
            ?: genericBody
        val body = NotificationContentFormatter.body(
            senderName = senderName,
            rawBody = rawBody,
            previewEnabled = notificationPrefs.getBoolean("preview", true),
            genericBody = genericBody
        )

        val messageId = intent.getStringExtra("message_id")
        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!conversationId.isNullOrBlank()) putExtra("conversation_id", conversationId)
            if (!messageId.isNullOrBlank()) putExtra("message_id", messageId)
        }

        val notificationId = messageId?.hashCode()
            ?: conversationId?.hashCode()
            ?: System.currentTimeMillis().toInt()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
            putExtra(NotificationActionReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context, notificationId xor 0x5245504C, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val replyInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY)
            .setLabel(if (isEnglish) "Reply…" else "پاسخ…")
            .build()

        val readIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val readPendingIntent = PendingIntent.getBroadcast(
            context, notificationId xor 0x52454144, readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context)
            .setSmallIcon(R.drawable.ic_notification_rozhinagram)
            .setContentTitle(NotificationContentFormatter.APP_TITLE)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setVibrate(longArrayOf(0, 250, 150, 250))
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_launcher_foreground,
                    if (isEnglish) "Reply" else "پاسخ",
                    replyPendingIntent
                ).addRemoteInput(replyInput).setAllowGeneratedReplies(true).build()
            )
            .addAction(
                R.drawable.ic_launcher_foreground,
                if (isEnglish) "Mark as read" else "خوانده شد",
                readPendingIntent
            )

        runCatching {
            Pushy.setNotificationChannel(builder, context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(conversationId, notificationId, builder.build())
        }.onFailure {
            Log.e("Rozhinagram-Push", "Could not display incoming Pushy notification", it)
        }
    }
}
