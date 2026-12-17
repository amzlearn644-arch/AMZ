package com.amz.messenger

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderUnreadCounterTest {

    private val conversations = listOf(
        FolderUnreadItem("direct", 2, archived = false, muted = false),
        FolderUnreadItem("group", 5, archived = false, muted = false),
        FolderUnreadItem("channel", 7, archived = false, muted = true),
        FolderUnreadItem("group", 3, archived = true, muted = false),
        FolderUnreadItem("direct", 4, archived = false, muted = true),
        FolderUnreadItem("group", -9, archived = false, muted = false)
    )

    @Test
    fun builtInFoldersCountOnlyTheirVisibleConversationTypes() {
        assertEquals(18, countStandardFolderUnread(conversations, StandardFolderType.ALL))
        assertEquals(6, countStandardFolderUnread(conversations, StandardFolderType.PRIVATE))
        assertEquals(5, countStandardFolderUnread(conversations, StandardFolderType.GROUPS))
        assertEquals(7, countStandardFolderUnread(conversations, StandardFolderType.CHANNELS))
        assertEquals(3, countStandardFolderUnread(conversations, StandardFolderType.ARCHIVED))
    }

    @Test
    fun customFolderRespectsMutedAndArchivedPreferences() {
        assertEquals(
            5,
            countCustomFolderUnread(conversations, setOf("group", "channel"), includeMuted = false)
        )
        assertEquals(
            12,
            countCustomFolderUnread(conversations, setOf("group", "channel"), includeMuted = true)
        )
    }

    @Test
    fun unknownTypesAndNegativeCountsDoNotCreateUnreadBadges() {
        assertEquals(
            0,
            countCustomFolderUnread(conversations, setOf("unknown"), includeMuted = true)
        )
    }
}
