package com.amz.messenger

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import me.pushy.sdk.Pushy

class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val body = intent.getStringExtra("body")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("message")?.takeIf { it.isNotBlank() }
            ?: return
        val title = intent.getStringExtra("title")?.takeIf { it.isNotBlank() }
            ?: context.packageManager.getApplicationLabel(context.applicationInfo).toString()
        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            intent.getStringExtra("conversation_id")?.let { putExtra("conversation_id", it) }
            intent.getStringExtra("message_id")?.let { putExtra("message_id", it) }
        }
        val id = intent.getStringExtra("message_id")?.hashCode() ?: System.currentTimeMillis().toInt()
        val pending = PendingIntent.getActivity(context, id, openApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, Pushy.getNotificationChannelId(context))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .build()
        runCatching {
            Pushy.setNotificationChannel(notification, context)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, notification)
        }
    }
}
