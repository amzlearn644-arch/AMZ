package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Test

class TelegramAppearanceRulesTest {
    @Test fun accentIndexRemainsInsidePaletteBounds() {
        assertEquals(0, TelegramAppearanceRules.normalizeAccentIndex(-3, 7))
        assertEquals(4, TelegramAppearanceRules.normalizeAccentIndex(4, 7))
        assertEquals(6, TelegramAppearanceRules.normalizeAccentIndex(99, 7))
    }

    @Test fun emptyPaletteFallsBackToZero() {
        assertEquals(0, TelegramAppearanceRules.normalizeAccentIndex(12, 0))
        assertEquals(0, TelegramAppearanceRules.normalizeAccentIndex(-2, -1))
    }
}
