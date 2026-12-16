package com.amz.messenger.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String = "کاربر",
    val bio: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null
)

@Serializable
data class MemberRow(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "member",
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("is_muted") val isMuted: Boolean = false,
    @SerialName("last_read_at") val lastReadAt: String? = null
)

@Serializable
data class Conversation(
    val id: String,
    val title: String? = null,
    @SerialName("is_group") val isGroup: Boolean = false,
    @SerialName("conversation_type") val conversationType: String = "direct",
    val description: String? = null,
    @SerialName("is_public") val isPublic: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

data class ConversationItem(
    val conversation: Conversation,
    val title: String,
    val subtitle: String,
    val archived: Boolean = false,
    val muted: Boolean = false
)

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("forwarded_from") val forwardedFrom: String? = null,
    @SerialName("is_pinned") val isPinned: Boolean = false
)

@Serializable
data class NewMessage(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("forwarded_from") val forwardedFrom: String? = null
)


@kotlinx.serialization.Serializable
data class SavedMessageRow(
    @kotlinx.serialization.SerialName("user_id") val userId: String,
    @kotlinx.serialization.SerialName("message_id") val messageId: String,
    @kotlinx.serialization.SerialName("saved_at") val savedAt: String = ""
)
