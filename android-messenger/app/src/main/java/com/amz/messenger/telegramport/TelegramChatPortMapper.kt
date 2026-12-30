package com.amz.messenger.telegramport

import com.amz.messenger.data.MessageDeliveryStatus
import java.time.Instant

/** Stable, side-effect-free conversion rules at the Telegram/Rozhinagram boundary. */
object TelegramChatPortMapper {
    fun messageKind(rawType: String): TelegramPortMessageKind = when (rawType.lowercase()) {
        "image", "photo" -> TelegramPortMessageKind.PHOTO
        "video" -> TelegramPortMessageKind.VIDEO
        "gif" -> TelegramPortMessageKind.GIF
        "voice" -> TelegramPortMessageKind.VOICE
        "audio" -> TelegramPortMessageKind.AUDIO
        "file", "document" -> TelegramPortMessageKind.DOCUMENT
        "contact" -> TelegramPortMessageKind.CONTACT
        "location" -> TelegramPortMessageKind.LOCATION
        "poll" -> TelegramPortMessageKind.POLL
        "system" -> TelegramPortMessageKind.SYSTEM
        "text", "sticker" -> TelegramPortMessageKind.TEXT
        else -> TelegramPortMessageKind.UNKNOWN
    }

    fun deliveryState(status: MessageDeliveryStatus?): TelegramPortDeliveryState? = when (status) {
        MessageDeliveryStatus.SENDING -> TelegramPortDeliveryState.SENDING
        MessageDeliveryStatus.SENT -> TelegramPortDeliveryState.SENT
        MessageDeliveryStatus.DELIVERED -> TelegramPortDeliveryState.DELIVERED
        MessageDeliveryStatus.READ -> TelegramPortDeliveryState.READ
        null -> null
    }

    fun epochMillis(createdAt: String): Long =
        runCatching { Instant.parse(createdAt).toEpochMilli() }.getOrDefault(0L)

    fun canSend(conversationType: String, role: String): Boolean =
        conversationType != "channel" || role == "owner" || role == "admin"
}
