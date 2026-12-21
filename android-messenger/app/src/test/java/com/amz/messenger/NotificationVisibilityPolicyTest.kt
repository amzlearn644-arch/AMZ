package com.amz.messenger

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationVisibilityPolicyTest {
    @Test
    fun suppressesWhenTheSameConversationIsVisible() {
        assertTrue(
            NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = true,
                activeConversationId = "chat-a",
                incomingConversationId = "chat-a"
            )
        )
    }

    @Test
    fun notifiesWhenAnotherConversationIsOpen() {
        assertFalse(
            NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = true,
                activeConversationId = "chat-a",
                incomingConversationId = "chat-b"
            )
        )
    }

    @Test
    fun notifiesWhenAppIsInBackgroundEvenIfChatIdRemainsCached() {
        assertFalse(
            NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = false,
                activeConversationId = "chat-a",
                incomingConversationId = "chat-a"
            )
        )
    }

    @Test
    fun doesNotSuppressWhenIncomingConversationIdIsMissing() {
        assertFalse(
            NotificationVisibilityPolicy.shouldSuppressIncomingNotification(
                appIsForeground = true,
                activeConversationId = "chat-a",
                incomingConversationId = null
            )
        )
    }
}
