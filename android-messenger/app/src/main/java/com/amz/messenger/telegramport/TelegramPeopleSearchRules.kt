package com.amz.messenger.telegramport

import java.util.Locale

/**
 * Search normalization for Rozhinagram's people directory.
 * The interaction model follows Telegram Android ContactsActivity search mode,
 * while all lookup and privacy decisions remain owned by ChatRepository/Supabase.
 */
object TelegramPeopleSearchRules {
    fun normalizeQuery(value: String): String =
        value.trim().removePrefix("@").trim().replace(Regex("\\s+"), " ")

    fun shouldSearch(value: String): Boolean = normalizeQuery(value).length >= 3

    fun sectionKey(displayName: String, username: String = ""): String =
        (displayName.ifBlank { username }).trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"

    fun sortNames(values: List<String>): List<String> =
        values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.trim() })
}
