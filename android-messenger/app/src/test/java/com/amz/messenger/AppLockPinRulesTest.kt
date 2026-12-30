package com.amz.messenger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPinRulesTest {
    @Test fun normalizesPersianAndArabicIndicDigits() {
        assertEquals("123456", AppLockPinRules.normalizeDigits("۱۲۳۴۵۶"))
        assertEquals("123456", AppLockPinRules.normalizeDigits("١٢٣٤٥٦"))
        assertEquals("120456", AppLockPinRules.normalizeDigits("۱۲0٤٥٦"))
    }

    @Test fun stripsNonDigitCharacters() {
        assertEquals("123456", AppLockPinRules.normalizeDigits("12-34 56"))
    }

    @Test fun validatesOnlySixToTwelveAsciiDigits() {
        assertTrue(AppLockPinRules.isValidPin("123456"))
        assertTrue(AppLockPinRules.isValidPin("123456789012"))
        assertFalse(AppLockPinRules.isValidPin("12345"))
        assertFalse(AppLockPinRules.isValidPin("1234567890123"))
        assertFalse(AppLockPinRules.isValidPin("۱۲۳۴۵۶"))
    }
}
