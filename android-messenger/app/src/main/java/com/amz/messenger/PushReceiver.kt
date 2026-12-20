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
            ?: intent.getStringExtra("message")?.takeIf { it.isNotBlank() } ?: return
        val title = intent.getStringExtra("title")?.takeIf { it.isNotBlank() }
            ?: context.packageManager.getApplicationLabel(context.applicationInfo).toString()
        val conversationId = intent.getStringExtra("conversation_id")
        if (AMZAppState.activityVisible && !conversationId.isNullOrBlank() && AMZAppState.activeConversationId == conversationId) return
        val openApp = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val id = intent.getStringExtra("message_id")?.hashCode() ?: System.currentTimeMillis().toInt()
        val pending = PendingIntent.getActivity(context, id, openApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context).setAutoCancel(true)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setVibrate(longArrayOf(0, 250, 150, 250))
        runCatching {
            Pushy.setNotificationChannel(builder, context)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, builder.build())
        }
    }
}
