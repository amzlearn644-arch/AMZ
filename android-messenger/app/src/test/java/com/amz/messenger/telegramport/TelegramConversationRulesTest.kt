package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramConversationRulesTest {
    @Test fun roleLabelsIncludeUsernameWithoutDuplicatingAtSign() {
        assertEquals("سازنده · @amin", TelegramConversationRules.roleLabel("OWNER", "@amin"))
        assertEquals("مدیر · @amin", TelegramConversationRules.roleLabel(" admin ", "amin"))
        assertEquals("@amin", TelegramConversationRules.roleLabel("member", "amin"))
        assertEquals("عضو", TelegramConversationRules.roleLabel("member", " "))
    }

    @Test fun ownerCanManageGroupAdminsAndMembersButNotSelfOrOwner() {
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "admin-1", false, true, "owner", "admin", true))
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "member-1", false, true, "owner", "member", true))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner", false, true, "owner", "member", true))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner-2", false, true, "owner", "owner", true))
    }

    @Test fun groupAdminCannotManageAnotherAdminButCanManageMembers() {
        assertFalse(TelegramConversationRules.canShowMemberActions("admin-1", "admin-2", false, true, "ADMIN", "ADMIN", true))
        assertTrue(TelegramConversationRules.canShowMemberActions("admin-1", "member-1", false, true, "admin", "member", true))
    }

    @Test fun channelOwnerCanRemoveSubscribersButChannelsHaveNoAdminRole() {
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "member", true, false, "owner", "member", false))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "admin", true, false, "owner", "admin", false))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner-2", true, false, "owner", "owner", false))
        assertTrue(TelegramConversationRules.canPostToConversation("channel", "owner"))
        assertFalse(TelegramConversationRules.canPostToConversation("channel", "admin"))
        assertFalse(TelegramConversationRules.canPostToConversation("channel", "member"))
    }

    @Test fun onlyMembersCanPostInDirectAndGroupConversations() {
        assertTrue(TelegramConversationRules.canPostToConversation("direct", "member"))
        assertTrue(TelegramConversationRules.canPostToConversation("group", "member"))
        assertFalse(TelegramConversationRules.canPostToConversation("unknown", "owner"))
    }

    @Test fun publicGroupsAndChannelsAreDiscoverableButPrivateOnesAreNot() {
        assertTrue(TelegramConversationRules.isDiscoverable("group", true))
        assertTrue(TelegramConversationRules.isDiscoverable("channel", true))
        assertFalse(TelegramConversationRules.isDiscoverable("group", false))
        assertFalse(TelegramConversationRules.isDiscoverable("channel", false))
        assertFalse(TelegramConversationRules.isDiscoverable("direct", true))
    }

    @Test fun joinRequestAndInviteManagementRequireGroupPermission() {
        assertTrue(TelegramConversationRules.canReviewJoinRequests(true, "admin", true))
        assertFalse(TelegramConversationRules.canReviewJoinRequests(false, "owner", true))
        assertFalse(TelegramConversationRules.canReviewJoinRequests(true, "member", false))
        assertTrue(TelegramConversationRules.canManageInvites(true, "owner", true))
        assertFalse(TelegramConversationRules.canManageInvites(true, "member", true))
        assertFalse(TelegramConversationRules.canManageInvites(false, "owner", true))
    }
}
