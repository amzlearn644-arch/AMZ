package com.amz.messenger.telegramport

import kotlinx.coroutines.flow.Flow

/**
 * Presentation-only contract between a Telegram-derived chat surface and Rozhinagram.
 *
 * This file is original Rozhinagram adapter code. It deliberately exposes no Telegram
 * TLObjects, MessageObject, account/session types, Supabase clients or transport details.
 */
data class TelegramPortConversation(
    val id: String,
    val title: String,
    val isGroup: Boolean,
    val isChannel: Boolean,
    val canSendMessages: Boolean,
    val avatarUrl: String? = null,
    val subtitle: String? = null,
)

data class TelegramPortMember(
    val userId: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
)

enum class TelegramPortMessageKind {
    TEXT, PHOTO, VIDEO, GIF, VOICE, AUDIO, DOCUMENT, CONTACT, LOCATION, POLL, SYSTEM, UNKNOWN
}

enum class TelegramPortDeliveryState {
    SENDING, SENT, DELIVERED, READ, FAILED
}

data class TelegramPortAttachment(
    val id: String,
    val kind: TelegramPortMessageKind,
    val displayName: String? = null,
    val mimeType: String? = null,
    /** An authorized URL or app-owned content URI; never a Telegram file reference. */
    val contentUri: String? = null,
    val thumbnailUri: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
)

data class TelegramPortMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String? = null,
    val createdAtEpochMs: Long,
    val text: String = "",
    val kind: TelegramPortMessageKind = TelegramPortMessageKind.TEXT,
    val deliveryState: TelegramPortDeliveryState? = null,
    val replyToMessageId: String? = null,
    val edited: Boolean = false,
    val isDeleted: Boolean = false,
    val isOutgoing: Boolean = false,
    val attachments: List<TelegramPortAttachment> = emptyList(),
    val reactionCounts: Map<String, Int> = emptyMap(),
    val currentUserReactions: Set<String> = emptySet(),
)

data class TelegramPortPage(
    val messages: List<TelegramPortMessage>,
    val hasOlderMessages: Boolean,
)

sealed interface TelegramPortSendResult {
    data class Sent(val messageId: String) : TelegramPortSendResult
    data class Rejected(val reason: String) : TelegramPortSendResult
}

/**
 * Implement this with the existing Rozhinagram ChatRepository and Storage services.
 * The Telegram-derived UI must only depend on this contract, never on Supabase or MTProto.
 */
interface TelegramChatPortGateway {
    fun observeConversation(conversationId: String): Flow<List<TelegramPortMessage>>

    suspend fun getConversation(conversationId: String): TelegramPortConversation?

    suspend fun getMembers(conversationId: String): List<TelegramPortMember>

    suspend fun loadOlderMessages(
        conversationId: String,
        beforeCreatedAt: String,
        limit: Int,
    ): TelegramPortPage

    suspend fun sendText(
        conversationId: String,
        text: String,
        replyToMessageId: String? = null,
        clientMessageId: String? = null,
        ttlSeconds: Long? = null,
        silent: Boolean = false,
        topicId: String? = null,
    ): TelegramPortSendResult

    suspend fun editText(messageId: String, text: String): Boolean

    suspend fun deleteMessages(messageIds: List<String>, forEveryone: Boolean): Boolean

    suspend fun toggleReaction(messageId: String, reaction: String): Boolean

    suspend fun markRead(conversationId: String, throughMessageId: String)

    suspend fun setTyping(conversationId: String, isTyping: Boolean)
}
