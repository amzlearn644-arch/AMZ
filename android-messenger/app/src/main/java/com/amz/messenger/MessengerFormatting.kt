package com.amz.messenger

import android.icu.util.PersianCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/** LTR-isolated handle so RTL layouts always render @ before the username. */
fun messengerUsername(username: String): String =
    "\u2066@" + username.trim().removePrefix("@") + "\u2069"

fun messengerPersianDigits(value: String): String {
    if (AMZLanguageState.isEnglish) return value
    return buildString(value.length) {
        value.forEach { ch ->
            append(if (ch in '0'..'9') ('۰'.code + ch.code - '0'.code).toChar() else ch)
        }
    }
}

/**
 * Supabase timestamps are instants. Accept ISO instants/offsets and legacy
 * timestamp strings without an offset (treated as UTC), then always display
 * them in the device's current time zone.
 */
private fun parseMessengerInstant(value: String): Instant? {
    val normalized = value.trim()
    if (normalized.isEmpty()) return null
    return runCatching { Instant.parse(normalized) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(normalized).toInstant() }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(normalized.replace(' ', 'T')).toInstant(ZoneOffset.UTC)
        }.getOrNull()
        ?: runCatching {
            LocalDate.parse(normalized).atStartOfDay().toInstant(ZoneOffset.UTC)
        }.getOrNull()
}

private fun messengerZonedDateTime(value: String) =
    parseMessengerInstant(value)?.atZone(ZoneId.systemDefault())

fun messengerClock(value: String): String = runCatching {
    messengerZonedDateTime(value)
        ?.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
        ?.let(::messengerPersianDigits)
}.getOrNull().orEmpty()

fun messengerDateDividerLabel(value: String): String = runCatching {
    val zone = ZoneId.systemDefault()
    val date = messengerZonedDateTime(value)?.toLocalDate() ?: return@runCatching ""
    when (date) {
        LocalDate.now(zone) -> if (AMZLanguageState.isEnglish) "Today" else "امروز"
        LocalDate.now(zone).minusDays(1) -> if (AMZLanguageState.isEnglish) "Yesterday" else "دیروز"
        else -> formatMessengerCalendarDate(date)
    }
}.getOrDefault("")

/** Compact timestamp used by the conversation list: time for today, day/date otherwise. */
fun messengerListTimestamp(value: String): String = runCatching {
    val zone = ZoneId.systemDefault()
    val dateTime = messengerZonedDateTime(value) ?: return@runCatching ""
    when (dateTime.toLocalDate()) {
        LocalDate.now(zone) -> messengerClock(value)
        LocalDate.now(zone).minusDays(1) -> if (AMZLanguageState.isEnglish) "Yesterday" else "دیروز"
        else -> formatMessengerCalendarDate(dateTime.toLocalDate())
    }
}.getOrDefault("")

fun messengerLastSeenLabel(value: String?): String {
    if (value.isNullOrBlank()) return if (AMZLanguageState.isEnglish) "Last seen unknown" else "آخرین بازدید نامشخص"
    return runCatching {
        val dateTime = messengerZonedDateTime(value) ?: return@runCatching if (AMZLanguageState.isEnglish) "Last seen unknown" else "آخرین بازدید نامشخص"
        val zone = ZoneId.systemDefault()
        when (dateTime.toLocalDate()) {
            LocalDate.now(zone) -> if (AMZLanguageState.isEnglish) "Today at " + messengerClock(value) else "امروز ساعت " + messengerClock(value)
            LocalDate.now(zone).minusDays(1) -> if (AMZLanguageState.isEnglish) "Yesterday at " + messengerClock(value) else "دیروز ساعت " + messengerClock(value)
            else -> formatMessengerCalendarDate(dateTime.toLocalDate()) + if (AMZLanguageState.isEnglish) ", " + messengerClock(value) else "، " + messengerClock(value)
        }
    }.getOrDefault(if (AMZLanguageState.isEnglish) "Last seen unknown" else "آخرین بازدید نامشخص")
}

/** Uses Android ICU's PersianCalendar rather than a hand-written leap-year conversion. */
private fun formatMessengerCalendarDate(date: LocalDate): String {
    val zone = ZoneId.systemDefault()
    val rendered = if (MessengerCalendarState.isJalali) {
        val calendar = PersianCalendar(TimeZone.getTimeZone(zone))
        calendar.timeInMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        String.format(
            Locale.US,
            "%04d/%02d/%02d",
            calendar.get(PersianCalendar.YEAR),
            calendar.get(PersianCalendar.MONTH) + 1,
            calendar.get(PersianCalendar.DAY_OF_MONTH)
        )
    } else {
        date.format(DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.US))
    }
    return messengerPersianDigits(rendered)
}
