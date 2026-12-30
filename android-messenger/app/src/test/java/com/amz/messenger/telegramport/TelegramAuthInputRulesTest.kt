package com.amz.messenger.telegramport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramAuthInputRulesTest {
    @Test fun normalizesPersianAndArabicIndicDigits() {
        assertEquals("09123456789", TelegramAuthInputRules.normalizeDigits("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("09123456789", TelegramAuthInputRules.normalizeDigits("٠٩١٢٣٤٥٦٧٨٩"))
    }

    @Test fun acceptsOnlyTheRozhinagramPhoneFormat() {
        assertTrue(TelegramAuthInputRules.isValidPhone("09123456789"))
        assertTrue(TelegramAuthInputRules.isValidPhone("۰۹۱۲۳۴۵۶۷۸۹"))
        assertFalse(TelegramAuthInputRules.isValidPhone("9123456789"))
        assertFalse(TelegramAuthInputRules.isValidPhone("0912345678"))
        assertFalse(TelegramAuthInputRules.isValidPhone("+989123456789"))
    }

    @Test fun validatesUsernameAndDisplayName() {
        assertTrue(TelegramAuthInputRules.isValidUsername("amin_123"))
        assertFalse(TelegramAuthInputRules.isValidUsername("ab"))
        assertFalse(TelegramAuthInputRules.isValidUsername("امین"))
        assertTrue(TelegramAuthInputRules.isValidDisplayName("Amin"))
        assertFalse(TelegramAuthInputRules.isValidDisplayName("A"))
    }

    @Test fun passwordMustContainAtLeastEightCharacters() {
        assertTrue(TelegramAuthInputRules.isValidPassword("password8"))
        assertFalse(TelegramAuthInputRules.isValidPassword("1234567"))
    }
}
