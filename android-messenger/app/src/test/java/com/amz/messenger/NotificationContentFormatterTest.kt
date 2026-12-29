package com.amz.messenger

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationContentFormatterTest {
    @Test
    fun titleAlwaysUsesRozhinagramBrand() {
        assertEquals("Rozhinagram", NotificationContentFormatter.APP_TITLE)
    }

    @Test
    fun includesSenderAndMessageWhenPreviewIsEnabled() {
        assertEquals(
            "Amin: Hello",
            NotificationContentFormatter.body(
                senderName = "Amin",
                rawBody = "Hello",
                previewEnabled = true,
                genericBody = "New message"
            )
        )
    }

    @Test
    fun keepsSenderButHidesMessageWhenPreviewIsDisabled() {
        assertEquals(
            "Amin: New message",
            NotificationContentFormatter.body(
                senderName = " Amin ",
                rawBody = "Private text",
                previewEnabled = false,
                genericBody = "New message"
            )
        )
    }

    @Test
    fun supportsMissingSenderWithoutLeadingSeparator() {
        assertEquals(
            "New message",
            NotificationContentFormatter.body(
                senderName = null,
                rawBody = "Private text",
                previewEnabled = false,
                genericBody = "New message"
            )
        )
    }
}
