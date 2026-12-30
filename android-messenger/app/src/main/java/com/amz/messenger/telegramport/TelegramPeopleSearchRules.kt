package com.amz.messenger.telegramport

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

    fun sortKey(displayName: String, username: String = ""): String =
        (displayName.ifBlank { username }).trim().lowercase(java.util.Locale.ROOT)
}
