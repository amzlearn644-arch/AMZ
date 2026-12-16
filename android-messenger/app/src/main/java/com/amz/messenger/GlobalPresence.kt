package com.amz.messenger

import androidx.compose.runtime.mutableStateMapOf
import com.amz.messenger.data.ChatPresence

/**
 * In-memory view of devices currently publishing global presence.
 * Device IDs are used as keys so signing in on multiple devices is handled safely.
 */
object GlobalPresenceStore {
    private val sessions = mutableStateMapOf<String, ChatPresence>()

    fun applyChange(joins: List<ChatPresence>, leaves: List<ChatPresence>) {
        leaves.forEach { presence ->
            val key = presence.deviceId.ifBlank { presence.userId }
            sessions.remove(key)
        }
        joins.forEach { presence ->
            val key = presence.deviceId.ifBlank { presence.userId }
            sessions[key] = presence
        }
    }

    fun removeDevice(deviceId: String) {
        sessions.remove(deviceId)
    }

    fun clear() {
        sessions.clear()
    }

    fun isOnline(userId: String): Boolean =
        sessions.values.any { it.userId == userId }
}
