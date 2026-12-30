package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramConversationRulesTest {
    @Test fun roleLabelsIncludeUsernameWithoutDuplicatingAtSign() {
        assertEquals("سازنده · @amin", TelegramConversationRules.roleLabel("owner", "@amin"))
        assertEquals("مدیر · @amin", TelegramConversationRules.roleLabel("admin", "amin"))
        assertEquals("@amin", TelegramConversationRules.roleLabel("member", "amin"))
        assertEquals("عضو", TelegramConversationRules.roleLabel("member", " "))
    }

    @Test fun ownerCanManageGroupAdminsAndMembersButNotSelfOrOwner() {
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "admin-1", false, true, "owner", "admin", true))
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "member-1", false, true, "owner", "member", true))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner", false, true, "owner", "member", true))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner-2", false, true, "owner", "owner", true))
    }

    @Test fun groupAdminCannotManageAnotherAdmin() {
        assertFalse(TelegramConversationRules.canShowMemberActions("admin-1", "admin-2", false, true, "admin", "admin", true))
        assertTrue(TelegramConversationRules.canShowMemberActions("admin-1", "member-1", false, true, "admin", "member", true))
    }

    @Test fun channelOwnerCanRemoveMembersButNotAdminsOrOwners() {
        assertTrue(TelegramConversationRules.canShowMemberActions("owner", "member", true, false, "owner", "member", false))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "admin", true, false, "owner", "admin", false))
        assertFalse(TelegramConversationRules.canShowMemberActions("owner", "owner-2", true, false, "owner", "owner", false))
    }

    @Test fun directChatsAndMembersWithoutPermissionHaveNoManagementActions() {
        assertFalse(TelegramConversationRules.canShowMemberActions("a", "b", false, false, "owner", "member", false))
        assertFalse(TelegramConversationRules.canShowMemberActions("a", "b", false, true, "member", "member", false))
    }
}
