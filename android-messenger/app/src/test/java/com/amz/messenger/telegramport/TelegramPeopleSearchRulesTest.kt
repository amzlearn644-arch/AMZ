package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramPeopleSearchRulesTest {
    @Test fun trimsAtPrefixAndCollapsesWhitespace() {
        assertEquals("amin test", TelegramPeopleSearchRules.normalizeQuery("  @amin   test  "))
    }

    @Test fun sectionKeyUsesDisplayNameAndFallsBackToUsername() {
        assertEquals("A", TelegramPeopleSearchRules.sectionKey("Amin"))
        assertEquals("ا", TelegramPeopleSearchRules.sectionKey("امین"))
        assertEquals("R", TelegramPeopleSearchRules.sectionKey("", "rozhinagram"))
    }

    @Test fun sortKeyUsesDisplayNameAndUsernameFallback() {
        assertEquals("amin", TelegramPeopleSearchRules.sortKey("Amin"))
        assertEquals("rozhinagram", TelegramPeopleSearchRules.sortKey("", "Rozhinagram"))
    }

    @Test fun requiresThreeCharactersAfterNormalization() {
        assertFalse(TelegramPeopleSearchRules.shouldSearch(" @ab "))
        assertTrue(TelegramPeopleSearchRules.shouldSearch(" @amin "))
    }
}
