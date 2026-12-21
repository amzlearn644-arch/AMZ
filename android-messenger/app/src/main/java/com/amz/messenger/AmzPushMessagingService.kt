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
        val isEnglish = getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getString("app_language", "fa") == "en"
        val title = message.data["title"] ?: message.notification?.title
            ?: if (isEnglish) "Rozhinagram" else "AMZ"
        // Never translate user-authored message bodies; only localize generic fallback copy.
        val body = message.data["body"] ?: message.notification?.body
            ?: if (isEnglish) "New message" else "پیام جدید"
        val channelId = if (isEnglish) "rozhinagram_messages_en" else "rozhinagram_messages_fa"
        val channelName = if (isEnglish) "Messages" else "پیام‌های Rozhinagram"
        val conversationId = message.data["conversation_id"]
        val runtime = getSharedPreferences("rozhinagram_notification_runtime", Context.MODE_PRIVATE)
        val appIsForeground = runtime.getBoolean("app_in_foreground", false)
        val activeConversationId = runtime.getString("active_conversation_id", null)
        // Suppress only the conversation currently open on screen. The same
        // incoming message must notify while the app is backgrounded or in another tab.
        if (appIsForeground && !conversationId.isNullOrBlank() && activeConversationId == conversationId) return
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("conversation_id", conversationId)
        }
        val pending = PendingIntent.getActivity(this, conversationId?.hashCode() ?: 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH))
        }
        val preview = prefs.getBoolean("preview", true)
        val hiddenPreview = if (isEnglish) "New message" else "پیام جدید"
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(if (preview) body else hiddenPreview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (preview) body else hiddenPreview))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true).setContentIntent(pending).build()
        manager.notify(conversationId?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }
}
