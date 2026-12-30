package com.amz.messenger.telegramport

/**
 * Pure presentation/eligibility rules adapted from Telegram Android's
 * ChatUsersActivity / ManageChatUserCell interaction model.
 *
 * These rules only govern client affordances. Supabase RLS/RPC remains the
 * authority for posting, joining, invitations and member-management actions.
 */
object TelegramConversationRules {
    fun roleLabel(role: String, username: String): String {
        val normalizedRole = role.trim().lowercase()
        val handle = username.trim().removePrefix("@").takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
        return when (normalizedRole) {
            "owner" -> listOf("سازنده", handle).filter { it.isNotBlank() }.joinToString(" · ")
            "admin" -> listOf("مدیر", handle).filter { it.isNotBlank() }.joinToString(" · ")
            else -> handle.ifBlank { "عضو" }
        }
    }

    fun canPostToConversation(conversationType: String, role: String): Boolean {
        return when (conversationType.trim().lowercase()) {
            "direct", "group" -> true
            // Current Rozhinagram channel schema intentionally has no admin
            // publisher role: the owner is the only publisher.
            "channel" -> role.trim().equals("owner", ignoreCase = true)
            else -> false
        }
    }

    fun isDiscoverable(conversationType: String, isPublic: Boolean): Boolean {
        return isPublic && conversationType.trim().lowercase() in setOf("group", "channel")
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
        val actorRole = viewerRole.trim().lowercase()
        val memberRole = targetRole.trim().lowercase()
        if (viewerId == targetId || memberRole == "owner") return false
        if (viewerIsChannelOwner) return memberRole == "member"
        if (!isGroup || !canManageGroupMembers) return false
        if (actorRole == "admin" && memberRole == "admin") return false
        return actorRole == "owner" || actorRole == "admin"
    }

    fun canReviewJoinRequests(isGroup: Boolean, viewerRole: String, canManageMembers: Boolean): Boolean {
        return isGroup && canManageMembers && viewerRole.trim().lowercase() in setOf("owner", "admin")
    }

    fun canManageInvites(isGroup: Boolean, viewerRole: String, hasInvitePermission: Boolean): Boolean {
        return isGroup && hasInvitePermission && viewerRole.trim().lowercase() in setOf("owner", "admin")
    }
}
