package com.amz.messenger

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import me.pushy.sdk.Pushy

/**
 * Displays data-only Pushy messages as normal Android notifications.
 * Runs independently of the Compose activity, including when its task is dismissed.
 */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: context.packageManager.getApplicationLabel(context.applicationInfo).toString()

        val body = intent.getStringExtra("body")
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("message")
                ?.takeIf { it.isNotBlank() }
            ?: return

        val conversationId = intent.getStringExtra("conversation_id")
        if (
            AMZAppState.activityVisible &&
            !conversationId.isNullOrBlank() &&
            AMZAppState.activeConversationId == conversationId
        ) {
            return
        }

        val messageId = intent.getStringExtra("message_id")

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!conversationId.isNullOrBlank()) putExtra("conversation_id", conversationId)
            if (!messageId.isNullOrBlank()) putExtra("message_id", messageId)
        }

        val notificationId = messageId?.hashCode() ?: System.currentTimeMillis().toInt()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context)
            .setAutoCancel(true)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setVibrate(longArrayOf(0, 250, 150, 250))

        if (!conversationId.isNullOrBlank()) {
            val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_REPLY
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val replyPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId xor 0x51A7,
                replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_TEXT_REPLY)
                .setLabel("پاسخ…")
                .build()
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    "پاسخ",
                    replyPendingIntent
                ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()
            )

            val readIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_READ
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val readPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId xor 0x2B19,
                readIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_view,
                    "خوانده شد",
                    readPendingIntent
                ).build()
            )
        }

        runCatching {
            Pushy.setNotificationChannel(builder, context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(notificationId, builder.build())
        }
    }
}
