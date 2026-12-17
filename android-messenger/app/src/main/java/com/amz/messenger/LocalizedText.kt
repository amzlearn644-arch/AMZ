package com.amz.messenger

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * App-wide bilingual text adapter. All Compose Material text in this package
 * passes through this overload, so the selected language is applied consistently.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
    inlineContent: Map<String, InlineTextContent> = mapOf()
) {
    androidx.compose.material3.Text(
        text = localizeUiText(text), modifier = modifier, color = color, fontSize = fontSize,
        fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
        letterSpacing = letterSpacing, textDecoration = textDecoration, textAlign = textAlign,
        lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, onTextLayout = onTextLayout, style = style, inlineContent = inlineContent
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
    inlineContent: Map<String, InlineTextContent> = mapOf()
) {
    androidx.compose.material3.Text(
        text = text, modifier = modifier, color = color, fontSize = fontSize,
        fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
        letterSpacing = letterSpacing, textDecoration = textDecoration, textAlign = textAlign,
        lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, onTextLayout = onTextLayout, style = style, inlineContent = inlineContent
    )
}

private val faToEn = mapOf(
    "بازگشت" to "Back", "ذخیره" to "Save", "لغو" to "Cancel", "بستن" to "Close",
    "حذف" to "Delete", "افزودن" to "Add", "ویرایش" to "Edit", "جستجو" to "Search",
    "تازه‌سازی" to "Refresh", "تلاش مجدد" to "Try again", "ادامه" to "Continue",
    "مکث" to "Pause", "ارسال" to "Send", "دریافت" to "Download", "دانلود" to "Download",
    "آنلاین" to "Online", "آفلاین" to "Offline", "بدون اتصال" to "Connecting…",
    "در حال اتصال..." to "Connecting…", "در حال دریافت..." to "Loading…",
    "در حال دریافت..." to "Loading…", "در حال ذخیره..." to "Saving…",
    "در حال محاسبه..." to "Calculating…", "در حال انجام..." to "Working…",
    "در حال ثبت..." to "Submitting…", "در حال ارسال" to "Sending",
    "ناموفق" to "Failed", "کامل" to "Completed", "متوقف‌شده" to "Paused",
    "لغو شده" to "Cancelled", "در صف" to "Queued", "ارسالی ثبت نشده است." to "No uploads yet.",
    "دانلودی ثبت نشده است." to "No downloads yet.", "ارسال‌ها" to "Uploads",
    "دریافت‌ها" to "Downloads", "مدیریت انتقال فایل‌ها" to "File transfers",
    "مدیریت انتقال" to "Transfer manager", "انتقال لغو شد." to "Transfer cancelled.",
    "لغو دانلود" to "Cancel download", "پیام جدید" to "New message",
    "پیام‌ها" to "Messages", "گفتگوها" to "Chats", "مخاطبین" to "Contacts",
    "تماس‌ها" to "Calls", "تنظیمات" to "Settings", "پروفایل" to "Profile",
    "حریم خصوصی" to "Privacy", "اعلان‌ها" to "Notifications", "دستگاه‌ها" to "Devices",
    "داده و حافظه" to "Data and Storage", "حافظهٔ موقت برنامه" to "App cache",
    "پاک‌کردن حافظهٔ موقت" to "Clear cache", "حافظهٔ موقت پاک شد." to "Cache cleared.",
    "درباره Rozhinagram" to "About Rozhinagram", "نسخهٔ برنامه" to "App version",
    "زمان ساخت این نسخه" to "Build date", "سازگاری اندروید" to "Android compatibility",
    "نسخهٔ هدف اندروید" to "Target Android version", "تاریخ نصب روی این دستگاه" to "Installed on",
    "زبان برنامه" to "App language", "فارسی" to "Persian", "ساخته‌شده توسط Amin" to "Made by Amin",
    "Created by Amin" to "Created by Amin", "نامشخص" to "Unknown",
    "ورود به حساب" to "Sign in", "ساخت حساب" to "Create account", "ثبت‌نام" to "Sign up",
    "ورود" to "Sign in", "خروج از حساب" to "Sign out", "نام کاربری" to "Username",
    "نام نمایشی" to "Display name", "شماره تلفن الزامی" to "Phone number (required)",
    "شماره تلفن (حساب قدیمی: نام کاربری)" to "Phone number (legacy account: username)",
    "رمز عبور" to "Password", "رمز را فراموش کرده‌اید؟" to "Forgot password?",
    "بازیابی رمز عبور" to "Password recovery", "متوجه شدم" to "Got it",
    "حساب دارید؟ ورود" to "Already have an account? Sign in",
    "حساب ندارید؟ ثبت‌نام" to "No account? Sign up",
    "پنهان‌کردن رمز" to "Hide password", "نمایش رمز" to "Show password",
    "ثبت شماره تلفن" to "Add phone number", "ثبت و ادامه" to "Save and continue",
    "همه" to "All", "خصوصی" to "Private", "گروه‌ها" to "Groups",
    "کانال‌ها" to "Channels", "بایگانی" to "Archived", "استوری‌ها" to "Stories",
    "دوستان نزدیک استوری" to "Story close friends", "دوستان نزدیک" to "Close friends",
    "مدیریت اعضا" to "Manage members", "مدیریت موضوعات گروه" to "Manage group topics",
    "ساخت لینک دعوت" to "Create invite link", "ویرایش اطلاعات و حالت آهسته" to "Edit info and slow mode",
    "مدیریت پیام‌ها" to "Manage messages", "دسترسی‌های مدیر ذخیره شد." to "Admin permissions saved.",
    "ذخیره دسترسی‌ها ناموفق بود." to "Could not save admin permissions.",
    "قفل برنامه" to "App lock", "قفل AMZ" to "Rozhinagram lock",
    "بازکردن قفل" to "Unlock", "بازکردن قفل AMZ" to "Unlock Rozhinagram",
    "رمز ۶ تا ۱۲ رقمی" to "6–12 digit passcode", "رمز جدید" to "New passcode",
    "تکرار رمز" to "Repeat passcode", "تغییر رمز" to "Change passcode",
    "فعال‌سازی" to "Enable", "غیرفعال‌سازی" to "Disable",
    "تنظیمات اعلان‌ها" to "Notification settings", "پیام‌های خصوصی" to "Private messages",
    "نمایش متن پیام در اعلان" to "Show message text in notifications",
    "تنظیمات اعلان ذخیره شد." to "Notification settings saved.",
    "ذخیره تنظیمات" to "Save settings", "در حال ذخیره..." to "Saving…",
    "پیام‌های زمان‌بندی‌شده" to "Scheduled messages",
    "پیام زمان‌بندی‌شده‌ای برای این گفتگو وجود ندارد." to "No scheduled messages in this chat.",
    "ارسال هنگام آنلاین‌شدن مخاطب" to "Send when contact comes online",
    "لغو ارسال" to "Cancel sending", "آمار کانال" to "Channel statistics",
    "آمار در دسترس نیست." to "Statistics are unavailable.",
    "اعضای کانال" to "Channel members", "پیام‌های ثبت‌شده" to "Recorded messages",
    "خوانندگان منحصربه‌فرد" to "Unique readers", "در حال نوشتن..." to "Typing…",
    "پروفایل مخاطب" to "Contact profile", "در حال دریافت پروفایل..." to "Loading profile…",
    "پیام‌های سنجاق‌شده" to "Pinned messages", "پیام سنجاق‌شده‌ای وجود ندارد." to "No pinned messages.",
    "تاریخچهٔ ویرایش پیام" to "Message edit history", "متن قبلی" to "Previous text",
    "متن جدید" to "New text", "گزارش پیام" to "Report message",
    "گزارش پیام ثبت شد." to "Message reported.", "زمان‌بندی ارسال پیام" to "Schedule message",
    "چند دقیقه دیگر؟" to "In how many minutes?", "حداکثر ۳۰ روز" to "Up to 30 days",
    "زمان‌بندی" to "Schedule", "هنگام آنلاین‌شدن" to "When online",
    "احساسات" to "Emoji", "واکنش‌ها" to "Reactions", "مناسبت‌ها" to "Occasions",
    "استیکرهای AMZ" to "Rozhinagram stickers", "افزودن دوست ناموفق بود." to "Could not add friend.",
    "حذف دوست ناموفق بود." to "Could not remove friend.", "فهرست دوستان نزدیک" to "Close friends list",
    "جستجوی نام کاربری" to "Search username", "امروز" to "Today", "دیروز" to "Yesterday",
    "آخرین بازدید نامشخص" to "Last seen recently", "کاربر" to "User",
    "عملیات ناموفق بود. لطفاً دوباره تلاش کنید." to "Something went wrong. Please try again.",
    "عملیات انجام نشد. دوباره تلاش کنید." to "The operation failed. Please try again.",
    "دریافت اطلاعات حساب انجام نشد." to "Could not load account information.",
    "ورود انجام نشد. لطفاً دوباره تلاش کنید." to "Sign-in failed. Please try again.",
    "ثبت‌نام انجام نشد. لطفاً دوباره تلاش کنید." to "Sign-up failed. Please try again.",
    "ثبت شماره تلفن ناموفق بود." to "Could not save phone number.",
    "برای نمایش اعلان‌ها، مجوز اعلان را از تنظیمات اندروید فعال کن." to "Enable notification permission in Android settings to receive alerts.",
    "برای ضبط پیام صوتی، مجوز میکروفون لازم است." to "Microphone permission is required to record a voice message.",
    "فایل به صف ارسال پس‌زمینه اضافه شد." to "File added to the background upload queue.",
    "ثبت فایل برای ارسال ناموفق بود." to "Could not queue the file for upload.",
    "پیام‌رسان شخصی، سریع و ساده" to "A personal, fast and simple messenger",
    "شماره باید دقیقاً ۱۱ رقم و با 09 شروع شود." to "The phone number must be 11 digits and start with 09.",
    "حساب‌های فعلی با ایمیل واقعی ثبت‌نام نشده‌اند؛ بنابراین بازیابی ایمیلی هنوز برای آن‌ها فعال نیست." to "Existing accounts were not registered with an email address, so email recovery is not available for them yet.",
    "انتخاب زبان ذخیره می‌شود و تغییرات بلافاصله اعمال می‌شوند." to "Your language choice is saved and applied immediately."
)

fun localizeUiText(value: String): String {
    if (!AMZLanguageState.isEnglish) return value
    faToEn[value]?.let { return it }
    Regex("^پیام برای (.+) دقیقهٔ دیگر زمان‌بندی شد\\.$").matchEntire(value)?.let {
        return "Message scheduled in ${it.groupValues[1]} minutes."
    }
    Regex("^امروز ساعت (.+)$").matchEntire(value)?.let { return "Today at ${it.groupValues[1]}" }
    Regex("^دیروز ساعت (.+)$").matchEntire(value)?.let { return "Yesterday at ${it.groupValues[1]}" }
    return value
}
