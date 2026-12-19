package com.amz.messenger

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Displays data-only Pushy messages using the same local privacy preferences
 * that were already used by the former FCM notification receiver.
 */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("amz_notification_preferences", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", true)) return

        val isEnglish = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getString("app_language", "fa") == "en"
        val title = intent.getStringExtra("title")
            ?.takeIf { it.isNotBlank() }
            ?: if (isEnglish) "Rozhinagram" else "روزیناگرام"
        val body = intent.getStringExtra("body")
            ?: intent.getStringExtra("message")
            ?: if (isEnglish) "New message" else "پیام جدید"
        val preview = prefs.getBoolean("preview", true)
        val visibleBody = if (preview) body else if (isEnglish) "New message" else "پیام جدید"

        val channelId = if (isEnglish) "rozhinagram_messages_en" else "rozhinagram_messages_fa"
        val channelName = if (isEnglish) "Messages" else "پیام‌های روزیناگرام"
        val conversationId = intent.getStringExtra("conversation_id")
        val openChat = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("conversation_id", conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            conversationId?.hashCode() ?: 0,
            openChat,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(visibleBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(visibleBody))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(conversationId?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }
}
