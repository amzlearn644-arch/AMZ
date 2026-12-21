package com.amz.messenger

/**
 * A push notification is suppressed only while the same conversation is
 * actually visible in the foreground. Merely having the app open is not enough.
 */
internal object NotificationVisibilityPolicy {
    fun shouldSuppressIncomingNotification(
        appIsForeground: Boolean,
        activeConversationId: String?,
        incomingConversationId: String?
    ): Boolean {
        return appIsForeground &&
            !incomingConversationId.isNullOrBlank() &&
            activeConversationId == incomingConversationId
    }
}
