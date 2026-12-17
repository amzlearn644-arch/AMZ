package com.amz.messenger

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AmzPushMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        PushRegistration.register(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val prefs = getSharedPreferences("amz_notification_preferences", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", true)) return
        val kind = message.data["type"] ?: message.data["category"] ?: "messages"
        val preferenceKey = when (kind.lowercase()) {
            "group", "groups" -> "groups"
            "channel", "channels" -> "channels"
            "story", "stories" -> "stories"
            else -> "messages"
        }
        if (!prefs.getBoolean(preferenceKey, true)) return
        val title = message.data["title"] ?: message.notification?.title ?: "Rozhinagram"
        val body = message.data["body"] ?: message.notification?.body ?: "پیام جدید"
        val conversationId = message.data["conversation_id"]
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("conversation_id", conversationId)
        }
        val pending = PendingIntent.getActivity(this, conversationId?.hashCode() ?: 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("amz_messages", "پیام‌های Rozhinagram", NotificationManager.IMPORTANCE_HIGH))
        }
        val preview = prefs.getBoolean("preview", true)
        val notification = NotificationCompat.Builder(this, "amz_messages")
            .setSmallIcon(R.drawable.ic_stat_rozhinagram)
            .setContentTitle(title)
            .setContentText(if (preview) body else "پیام جدید")
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (preview) body else "پیام جدید"))
            .setAutoCancel(true).setContentIntent(pending).build()
        manager.notify(conversationId?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }
}
