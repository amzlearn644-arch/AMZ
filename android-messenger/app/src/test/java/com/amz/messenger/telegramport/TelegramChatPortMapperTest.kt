package com.amz.messenger.telegramport

import com.amz.messenger.data.MessageDeliveryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramChatPortMapperTest {
    @Test fun mapsTelegramMessageKindsFromRozhinagramTypes() {
        assertEquals(TelegramPortMessageKind.PHOTO, TelegramChatPortMapper.messageKind("image"))
        assertEquals(TelegramPortMessageKind.VOICE, TelegramChatPortMapper.messageKind("voice"))
        assertEquals(TelegramPortMessageKind.DOCUMENT, TelegramChatPortMapper.messageKind("file"))
        assertEquals(TelegramPortMessageKind.POLL, TelegramChatPortMapper.messageKind("poll"))
        assertEquals(TelegramPortMessageKind.UNKNOWN, TelegramChatPortMapper.messageKind("future_type"))
    }

    @Test fun mapsDeliveryReceiptsWithoutInventingReadState() {
        assertEquals(TelegramPortDeliveryState.SENT, TelegramChatPortMapper.deliveryState(MessageDeliveryStatus.SENT))
        assertEquals(TelegramPortDeliveryState.DELIVERED, TelegramChatPortMapper.deliveryState(MessageDeliveryStatus.DELIVERED))
        assertEquals(TelegramPortDeliveryState.READ, TelegramChatPortMapper.deliveryState(MessageDeliveryStatus.READ))
        assertNull(TelegramChatPortMapper.deliveryState(null))
    }

    @Test fun channelPostingIsRestrictedToAdministrators() {
        assertTrue(TelegramChatPortMapper.canSend("direct", "member"))
        assertTrue(TelegramChatPortMapper.canSend("group", "member"))
        assertTrue(TelegramChatPortMapper.canSend("channel", "owner"))
        assertTrue(TelegramChatPortMapper.canSend("channel", "admin"))
        assertFalse(TelegramChatPortMapper.canSend("channel", "member"))
    }

    @Test fun parsesIsoTimestampToEpochMilliseconds() {
        assertEquals(1_735_689_600_000L, TelegramChatPortMapper.epochMillis("2025-01-01T00:00:00Z"))
        assertEquals(0L, TelegramChatPortMapper.epochMillis("invalid"))
    }
}
