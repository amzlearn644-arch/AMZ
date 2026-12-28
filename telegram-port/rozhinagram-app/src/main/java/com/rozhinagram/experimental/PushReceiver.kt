package com.rozhinagram.experimental

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import me.pushy.sdk.Pushy

/** Displays Pushy data notifications unless the user is already viewing that exact chat. */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getStringExtra("chatId").orEmpty()
        if (chatId.isBlank()) return

        val state = context.getSharedPreferences(PUSH_STATE, Context.MODE_PRIVATE)
        val isForeground = state.getBoolean("foreground", false)
        val activeChatId = state.getString("active_chat_id", null)
        if (isForeground && activeChatId == chatId) return

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val sender = intent.getStringExtra("senderName").orEmpty().ifBlank { "پیام جدید" }
        val message = intent.getStringExtra("message").orEmpty().ifBlank { "پیام جدید دریافت شد" }
        val openChat = Intent(context, MainActivity::class.java)
            .putExtra("open_chat_id", chatId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            chatId.hashCode(),
            openChat,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_rozhinagram)
            .setContentTitle("Rozhinagram")
            .setContentText("$sender: $message")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$sender: $message"))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        val notificationId = intent.getStringExtra("messageId")?.hashCode() ?: chatId.hashCode()
        val replyIntent = Intent(context, PushActionReceiver::class.java)
            .setAction(PushActionReceiver.ACTION_REPLY)
            .putExtra(PushActionReceiver.EXTRA_CHAT_ID, chatId)
            .putExtra(PushActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        val replyPending = PendingIntent.getBroadcast(
            context, notificationId + 1, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val remoteInput = RemoteInput.Builder(PushActionReceiver.KEY_REPLY_TEXT)
            .setLabel("پاسخ خود را بنویس...")
            .build()
        builder.addAction(
            NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "پاسخ", replyPending)
                .addRemoteInput(remoteInput)
                .build()
        )

        val readIntent = Intent(context, PushActionReceiver::class.java)
            .setAction(PushActionReceiver.ACTION_MARK_READ)
            .putExtra(PushActionReceiver.EXTRA_CHAT_ID, chatId)
            .putExtra(PushActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        val readPending = PendingIntent.getBroadcast(
            context, notificationId + 2, readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(
            NotificationCompat.Action.Builder(android.R.drawable.ic_menu_view, "علامت‌گذاری به‌عنوان خوانده‌شده", readPending)
                .build()
        )
        Pushy.setNotificationChannel(builder, context)
        manager.notify(notificationId, builder.build())
    }

    companion object {
        const val PUSH_STATE = "rozhinagram_push_state"
        const val NOTIFICATION_CHANNEL = "rozhinagram_messages"
    }
}
