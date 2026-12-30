package com.amz.messenger.telegramport

/** Pure role labels and client-side affordance rules; server authorization remains mandatory. */
object TelegramConversationRules {
    fun roleLabel(role: String, username: String): String {
        val handle = username.trim().removePrefix("@").takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
        return when (role.lowercase()) {
            "owner" -> listOf("سازنده", handle).filter { it.isNotBlank() }.joinToString(" · ")
            "admin" -> listOf("مدیر", handle).filter { it.isNotBlank() }.joinToString(" · ")
            else -> handle.ifBlank { "عضو" }
        }
    }

    fun canShowMemberActions(
        viewerId: String,
        targetId: String,
        viewerIsChannelOwner: Boolean,
        isGroup: Boolean,
        viewerRole: String,
        targetRole: String,
        canManageGroupMembers: Boolean
    ): Boolean {
        if (viewerId == targetId || targetRole == "owner") return false
        if (viewerIsChannelOwner) return targetRole == "member"
        if (!isGroup || !canManageGroupMembers) return false
        if (viewerRole == "admin" && targetRole == "admin") return false
        return true
    }
}
