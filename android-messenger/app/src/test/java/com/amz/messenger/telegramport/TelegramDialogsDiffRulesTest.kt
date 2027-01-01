package com.amz.messenger.telegramport

import com.amz.messenger.data.Conversation
import com.amz.messenger.data.ConversationItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramDialogsDiffRulesTest {
    private fun conversation(id: String, title: String) = TelegramDialogsEntry.Conversation(
        ConversationItem(
            conversation = Conversation(id = id),
            title = title,
            subtitle = "preview"
        )
    )

    @Test
    fun conversationIdentityUsesSupabaseConversationId() {
        val first = conversation("conversation-a", "First")
        val updated = conversation("conversation-a", "Renamed")
        val different = conversation("conversation-b", "First")

        assertTrue(TelegramDialogsDiffRules.areItemsTheSame(first, updated))
        assertFalse(TelegramDialogsDiffRules.areItemsTheSame(first, different))
    }

    @Test
    fun contentChangesAreDetectedWithoutChangingIdentity() {
        val first = conversation("conversation-a", "First")
        val updated = conversation("conversation-a", "Renamed")

        assertTrue(TelegramDialogsDiffRules.areItemsTheSame(first, updated))
        assertFalse(TelegramDialogsDiffRules.areContentsTheSame(first, updated))
        assertTrue(TelegramDialogsDiffRules.areContentsTheSame(first, first))
    }

    @Test
    fun fixedHeaderRowsKeepIndependentStableKeys() {
        assertEquals("folders", TelegramDialogsEntry.Folders.key)
        assertEquals("stories", TelegramDialogsEntry.Stories.key)
        assertEquals("loading", TelegramDialogsEntry.Loading.key)
        assertFalse(
            TelegramDialogsDiffRules.areItemsTheSame(
                TelegramDialogsEntry.Folders,
                TelegramDialogsEntry.Stories
            )
        )
    }
}
