package com.amz.messenger

/**
 * Small, Android-free projection of a conversation used to calculate folder badges.
 * Kept pure so the unread-count rules can be covered by local unit tests.
 */
internal data class FolderUnreadItem(
    val conversationType: String,
    val unreadCount: Int,
    val archived: Boolean,
    val muted: Boolean
)

internal enum class StandardFolderType {
    ALL, PRIVATE, GROUPS, CHANNELS, ARCHIVED
}

internal fun countStandardFolderUnread(
    items: Iterable<FolderUnreadItem>,
    folder: StandardFolderType
): Int = items.asSequence()
    .filter { item ->
        when (folder) {
            StandardFolderType.ALL -> !item.archived
            StandardFolderType.PRIVATE -> item.conversationType == "direct" && !item.archived
            StandardFolderType.GROUPS -> item.conversationType == "group" && !item.archived
            StandardFolderType.CHANNELS -> item.conversationType == "channel" && !item.archived
            StandardFolderType.ARCHIVED -> item.archived
        }
    }
    .sumOf { it.unreadCount.coerceAtLeast(0) }

internal fun countCustomFolderUnread(
    items: Iterable<FolderUnreadItem>,
    conversationTypes: Set<String>,
    includeMuted: Boolean
): Int = items.asSequence()
    .filter { item ->
        item.conversationType in conversationTypes &&
            (includeMuted || !item.muted) &&
            !item.archived
    }
    .sumOf { it.unreadCount.coerceAtLeast(0) }
