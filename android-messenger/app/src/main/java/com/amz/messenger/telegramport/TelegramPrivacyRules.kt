package com.amz.messenger.telegramport

/**
 * Privacy policy helpers for Rozhinagram's Telegram-inspired settings UI.
 *
 * The behavior mirrors the deployed Supabase privacy migration:
 * - "contacts" means a shared direct conversation in this product,
 * - typing presence for "contacts" is limited to direct conversations,
 * - search opt-out still permits a shared conversation,
 * - read receipts are generated only when enabled.
 *
 * These helpers are for validation and UI decisions only. Supabase RLS/RPC
 * remains the authorization boundary.
 */
object TelegramPrivacyRules {
    private val allowedVisibility = setOf("everyone", "contacts", "nobody")

    fun isValidVisibility(value: String): Boolean =
        value.trim().lowercase() in allowedVisibility

    fun normalizeVisibility(value: String?, fallback: String = "contacts"): String {
        val candidate = value?.trim()?.lowercase()
        return candidate?.takeIf { it in allowedVisibility }
            ?: fallback.takeIf { it in allowedVisibility }
            ?: "contacts"
    }

    fun canViewPrivateField(
        ownerId: String,
        viewerId: String,
        visibility: String,
        sharesDirectConversation: Boolean
    ): Boolean {
        if (ownerId == viewerId) return true
        return when (normalizeVisibility(visibility)) {
            "everyone" -> true
            "contacts" -> sharesDirectConversation
            else -> false
        }
    }

    fun canBroadcastTyping(visibility: String, isDirectConversation: Boolean): Boolean {
        return when (normalizeVisibility(visibility)) {
            "everyone" -> true
            "contacts" -> isDirectConversation
            else -> false
        }
    }

    fun shouldCreateReadReceipt(enabled: Boolean): Boolean = enabled

    fun canAppearInSearch(
        isSearchable: Boolean,
        isSelf: Boolean,
        sharesConversation: Boolean
    ): Boolean = isSelf || isSearchable || sharesConversation
}
