package com.amz.messenger

/**
 * Keeps the app identity stable in the notification title while preserving
 * sender attribution and respecting the user's message-preview preference.
 */
internal object NotificationContentFormatter {
    const val APP_TITLE = "Rozhinagram"

    fun body(
        senderName: String?,
        rawBody: String,
        previewEnabled: Boolean,
        genericBody: String
    ): String {
        val message = if (previewEnabled) rawBody else genericBody
        val sender = senderName?.trim()?.takeIf { it.isNotEmpty() }
        return sender?.let { "$it: $message" } ?: message
    }
}
