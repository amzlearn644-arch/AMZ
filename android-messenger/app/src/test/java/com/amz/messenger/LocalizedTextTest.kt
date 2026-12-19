package com.amz.messenger

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LocalizedTextTest {
    @Before
    fun useEnglish() {
        AMZLanguageState.language = "en"
    }

    @After
    fun restorePersian() {
        AMZLanguageState.language = "fa"
    }

    @Test
    fun translatesCommonNavigationAndSettingsLabels() {
        assertEquals("Chats", localizeUiText("گفتگوها"))
        assertEquals("Settings", localizeUiText("تنظیمات"))
        assertEquals("Data and Storage", localizeUiText("داده و حافظه"))
        assertEquals("App language", localizeUiText("زبان برنامه"))
    }

    @Test
    fun translatesDynamicMessageAndTimeLabels() {
        assertEquals("Message scheduled in 15 minutes.", localizeUiText("پیام برای 15 دقیقهٔ دیگر زمان‌بندی شد."))
        assertEquals("Today at 10:30", localizeUiText("امروز ساعت 10:30"))
        assertEquals("Queued: 3 messages • automatic retry", localizeUiText("در صف ارسال: 3 پیام • تلاش مجدد خودکار"))
        assertEquals("60 seconds", localizeUiText("۶۰ ثانیه"))
        assertEquals("Sending voice message: 75%", localizeUiText("در حال ارسال پیام صوتی: ۷۵٪"))
        assertEquals("Option 2", localizeUiText("گزینه ۲"))
        assertEquals("Group • 4 members", localizeUiText("گروه • ۴ عضو"))
    }

    @Test
    fun keepsPersianWhenPersianIsSelected() {
        AMZLanguageState.language = "fa"
        assertEquals("تنظیمات", localizeUiText("تنظیمات"))
    }
}
