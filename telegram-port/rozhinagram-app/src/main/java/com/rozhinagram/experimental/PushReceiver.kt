package com.rozhinagram.experimental

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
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
        Pushy.setNotificationChannel(builder, context)
        manager.notify(intent.getStringExtra("messageId")?.hashCode() ?: chatId.hashCode(), builder.build())
    }

    companion object {
        const val PUSH_STATE = "rozhinagram_push_state"
        const val NOTIFICATION_CHANNEL = "rozhinagram_messages"
    }
}
