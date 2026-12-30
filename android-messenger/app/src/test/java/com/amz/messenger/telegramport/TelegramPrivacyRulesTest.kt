package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramPrivacyRulesTest {
    @Test fun visibilityValuesAreValidatedAndNormalized() {
        assertTrue(TelegramPrivacyRules.isValidVisibility("everyone"))
        assertTrue(TelegramPrivacyRules.isValidVisibility(" contacts "))
        assertTrue(TelegramPrivacyRules.isValidVisibility("NOBODY"))
        assertFalse(TelegramPrivacyRules.isValidVisibility("friends"))
        assertEquals("contacts", TelegramPrivacyRules.normalizeVisibility("invalid"))
        assertEquals("everyone", TelegramPrivacyRules.normalizeVisibility(" EVERYONE "))
        assertEquals("nobody", TelegramPrivacyRules.normalizeVisibility(null, "nobody"))
        assertEquals("contacts", TelegramPrivacyRules.normalizeVisibility(null, "invalid"))
    }

    @Test fun ownerCanAlwaysViewOwnPrivateFields() {
        assertTrue(TelegramPrivacyRules.canViewPrivateField("same", "same", "nobody", false))
    }

    @Test fun visibilityContactsMeansSharedDirectConversation() {
        assertTrue(TelegramPrivacyRules.canViewPrivateField("owner", "viewer", "everyone", false))
        assertTrue(TelegramPrivacyRules.canViewPrivateField("owner", "viewer", "contacts", true))
        assertFalse(TelegramPrivacyRules.canViewPrivateField("owner", "viewer", "contacts", false))
        assertFalse(TelegramPrivacyRules.canViewPrivateField("owner", "viewer", "nobody", true))
    }

    @Test fun typingVisibilityMatchesRealtimePolicy() {
        assertTrue(TelegramPrivacyRules.canBroadcastTyping("everyone", false))
        assertTrue(TelegramPrivacyRules.canBroadcastTyping("contacts", true))
        assertFalse(TelegramPrivacyRules.canBroadcastTyping("contacts", false))
        assertFalse(TelegramPrivacyRules.canBroadcastTyping("nobody", true))
    }

    @Test fun readReceiptsAreCreatedOnlyWhenEnabled() {
        assertTrue(TelegramPrivacyRules.shouldCreateReadReceipt(true))
        assertFalse(TelegramPrivacyRules.shouldCreateReadReceipt(false))
    }

    @Test fun searchOptOutDoesNotHideSelfOrSharedConversationProfiles() {
        assertTrue(TelegramPrivacyRules.canAppearInSearch(false, true, false))
        assertTrue(TelegramPrivacyRules.canAppearInSearch(false, false, true))
        assertFalse(TelegramPrivacyRules.canAppearInSearch(false, false, false))
        assertTrue(TelegramPrivacyRules.canAppearInSearch(true, false, false))
    }
}
