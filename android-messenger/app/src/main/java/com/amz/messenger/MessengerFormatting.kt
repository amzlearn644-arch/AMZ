package com.amz.messenger

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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

fun messengerClock(value: String): String = runCatching {
    Instant.parse(value).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
        .let(::messengerPersianDigits)
}.getOrDefault("")

fun messengerDateDividerLabel(value: String): String = runCatching {
    val date = Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDate()
    when (date) {
        LocalDate.now(ZoneId.systemDefault()) -> "امروز"
        LocalDate.now(ZoneId.systemDefault()).minusDays(1) -> "دیروز"
        else -> if (AMZLanguageState.isEnglish) date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)) else jalaliDateLabel(date)
    }
}.getOrDefault("")

/** Compact timestamp used by the conversation list: time for today, day/date otherwise. */
fun messengerListTimestamp(value: String): String = runCatching {
    val dateTime = Instant.parse(value).atZone(ZoneId.systemDefault())
    val today = LocalDate.now(ZoneId.systemDefault())
    when (dateTime.toLocalDate()) {
        today -> messengerClock(value)
        today.minusDays(1) -> "دیروز"
        else -> if (AMZLanguageState.isEnglish) dateTime.toLocalDate().format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)) else jalaliDateLabel(dateTime.toLocalDate())
    }
}.getOrDefault("")

fun messengerLastSeenLabel(value: String?): String {
    if (value.isNullOrBlank()) return "آخرین بازدید نامشخص"
    return runCatching {
        val dateTime = Instant.parse(value).atZone(ZoneId.systemDefault())
        val today = LocalDate.now(ZoneId.systemDefault())
        when (dateTime.toLocalDate()) {
            today -> "امروز ساعت " + messengerClock(value)
            today.minusDays(1) -> "دیروز ساعت " + messengerClock(value)
            else -> if (AMZLanguageState.isEnglish) dateTime.format(DateTimeFormatter.ofPattern("MMM d, yyyy, HH:mm", Locale.US)) else jalaliDateLabel(dateTime.toLocalDate()) + "، " + messengerClock(value)
        }
    }.getOrDefault("آخرین بازدید نامشخص")
}

private fun jalaliDateLabel(date: LocalDate): String {
    val (year, month, day) = gregorianToJalali(date.year, date.monthValue, date.dayOfMonth)
    return messengerPersianDigits("%04d/%02d/%02d".format(year, month, day))
}

private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    val monthDays = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    val adjustedYear = gy - 1600
    var dayNumber = 365 * adjustedYear +
        (adjustedYear + 3) / 4 -
        (adjustedYear + 99) / 100 +
        (adjustedYear + 399) / 400
    for (month in 0 until gm - 1) dayNumber += monthDays[month]
    val leap = (gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0
    if (gm > 2 && leap) dayNumber++
    dayNumber += gd - 1

    var jalaliDayNumber = dayNumber - 79
    val cycle = jalaliDayNumber / 12053
    jalaliDayNumber %= 12053
    var jy = 979 + 33 * cycle + 4 * (jalaliDayNumber / 1461)
    jalaliDayNumber %= 1461
    if (jalaliDayNumber >= 366) {
        jy += (jalaliDayNumber - 1) / 365
        jalaliDayNumber = (jalaliDayNumber - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (jalaliDayNumber < 186) {
        jm = 1 + jalaliDayNumber / 31
        jd = 1 + jalaliDayNumber % 31
    } else {
        jm = 7 + (jalaliDayNumber - 186) / 30
        jd = 1 + (jalaliDayNumber - 186) % 30
    }
    return Triple(jy, jm, jd)
}
