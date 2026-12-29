package com.amz.messenger.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatTypingStatus(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("updated_at") val updatedAt: String
)

@Serializable
data class Profile(
    val id: String,
    val username: String,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("display_name") val displayName: String = "کاربر",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("last_seen_visibility") val lastSeenVisibility: String = "contacts",
    @SerialName("profile_photo_visibility") val profilePhotoVisibility: String = "everyone",
    @SerialName("typing_visibility") val typingVisibility: String = "contacts",
    @SerialName("read_receipts_enabled") val readReceiptsEnabled: Boolean = true,
    @SerialName("public_key") val publicKey: String? = null,
    @SerialName("is_searchable") val isSearchable: Boolean = true
)

@Serializable
data class ProfilePhoto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("storage_path") val storagePath: String,
    val position: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("signed_url") val signedUrl: String? = null
)

@Serializable
data class MemberRow(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "member",
    @SerialName("joined_at") val joinedAt: String = "",
    @SerialName("last_read_at") val lastReadAt: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("is_muted") val isMuted: Boolean = false,
    @SerialName("joined_via_invite") val joinedViaInvite: Boolean = false,
    @SerialName("admin_permissions") val adminPermissions: Map<String, Boolean> = emptyMap()
)

@Serializable
data class Conversation(
    val id: String,
    val title: String? = null,
    @SerialName("is_group") val isGroup: Boolean = false,
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("conversation_type") val conversationType: String = "direct",
    val description: String? = null,
    @SerialName("is_public") val isPublic: Boolean = false,
    @SerialName("invite_code") val inviteCode: String? = null,
    @SerialName("invite_expires_at") val inviteExpiresAt: String? = null,
    @SerialName("slow_mode_seconds") val slowModeSeconds: Int = 0,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("requires_invite_approval") val requiresInviteApproval: Boolean = false,
    @SerialName("avatar_path") val avatarPath: String? = null
)

@Serializable
enum class MessageDeliveryStatus { SENDING, SENT, DELIVERED, READ }

@Serializable
data class ConversationItem(
    val conversation: Conversation,
    val title: String,
    val subtitle: String,
    val avatarUrl: String? = null,
    val lastMessage: ChatMessage? = null,
    val lastMessageStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    val unreadCount: Int = 0,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val myRole: String = "member",
    val peerId: String? = null,
    val myAdminPermissions: Map<String, Boolean> = emptyMap()
) {
    fun hasConversationPermission(permission: String): Boolean =
        myRole == "owner" ||
            (conversation.conversationType == "group" && myRole == "admin" && myAdminPermissions[permission] == true)
}

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("forwarded_from") val forwardedFrom: String? = null,
    @SerialName("is_pinned") val isPinned: Boolean = false,
    @SerialName("is_silent") val isSilent: Boolean = false,
    @SerialName("topic_id") val topicId: String? = null,
    @SerialName("audio_waveform") val audioWaveform: List<Int>? = null
)

@Serializable
data class NewMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("forwarded_from") val forwardedFrom: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("is_silent") val isSilent: Boolean = false,
    @SerialName("topic_id") val topicId: String? = null,
    @SerialName("audio_waveform") val audioWaveform: List<Int>? = null
)

@Serializable
data class ConversationAnalytics(
    val members: Long = 0,
    val messages: Long = 0,
    @SerialName("read_receipts") val readReceipts: Long = 0,
    @SerialName("unique_readers") val uniqueReaders: Long = 0,
    @SerialName("active_members_7d") val activeMembers7d: Long = 0
)

@Serializable
data class ConversationJoinRequest(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class CustomChatFolder(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val icon: String = "folder",
    @SerialName("conversation_types") val conversationTypes: List<String> = listOf("direct", "group", "channel"),
    @SerialName("include_muted") val includeMuted: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class NotificationPreferences(
    @SerialName("user_id") val userId: String,
    @SerialName("messages_enabled") val messagesEnabled: Boolean = true,
    @SerialName("groups_enabled") val groupsEnabled: Boolean = true,
    @SerialName("channels_enabled") val channelsEnabled: Boolean = true,
    @SerialName("stories_enabled") val storiesEnabled: Boolean = false,
    @SerialName("preview_enabled") val previewEnabled: Boolean = true
)

@Serializable
data class DeviceRegistration(
    val id: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
    val platform: String = "android",
    @SerialName("app_version") val appVersion: String? = null,
    @SerialName("last_active_at") val lastActiveAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("is_current") val isCurrent: Boolean = false
)

@Serializable
data class ConversationTopic(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    val name: String,
    val description: String = "",
    @SerialName("icon_emoji") val iconEmoji: String = "💬",
    @SerialName("created_by") val createdBy: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("is_closed") val isClosed: Boolean = false,
    @SerialName("poll_type") val pollType: String = "regular",
    @SerialName("correct_option_id") val correctOptionId: String? = null,
    val explanation: String = "",
    @SerialName("hide_results_until_vote") val hideResultsUntilVote: Boolean = false
)

@Serializable
data class ScheduledMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("send_at") val sendAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("send_when_online") val sendWhenOnline: Boolean = false,
    @SerialName("sent_at") val sentAt: String? = null,
    @SerialName("cancelled_at") val cancelledAt: String? = null
)

@Serializable
data class SavedMessageRow(
    @SerialName("user_id") val userId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("saved_at") val savedAt: String = ""
)

@Serializable
data class MessageReactionRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    val emoji: String,
    @SerialName("created_at") val createdAt: String = ""
)

data class ReactionSummary(
    val emoji: String,
    val count: Int,
    val mine: Boolean
)

@Serializable
data class MessagePollRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("allow_multiple") val allowMultiple: Boolean = false,
    @SerialName("is_closed") val isClosed: Boolean = false
)

@Serializable
data class MessagePollOptionRow(
    val id: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("option_text") val optionText: String,
    val position: Int,
    @SerialName("vote_count") val voteCount: Long = 0L
)

@Serializable
data class MessagePollVoteRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("option_id") val optionId: String,
    @SerialName("user_id") val userId: String
)

data class PollOptionSummary(
    val id: String,
    val text: String,
    val votes: Int
)

@Serializable
data class PollStateRow(
    @SerialName("allow_multiple") val allowMultiple: Boolean,
    @SerialName("is_closed") val isClosed: Boolean,
    @SerialName("option_id") val optionId: String,
    @SerialName("option_text") val optionText: String,
    @SerialName("vote_count") val voteCount: Long,
    @SerialName("my_vote") val myVote: Boolean,
    @SerialName("poll_type") val pollType: String,
    @SerialName("correct_option_id") val correctOptionId: String? = null,
    val explanation: String = "",
    @SerialName("hide_results_until_vote") val hideResultsUntilVote: Boolean = false
)

data class PollUiState(
    val allowMultiple: Boolean,
    val isClosed: Boolean,
    val options: List<PollOptionSummary>,
    val myOptionIds: Set<String>,
    val pollType: String = "regular",
    val correctOptionId: String? = null,
    val explanation: String = "",
    val hideResultsUntilVote: Boolean = false
) {
    val totalVotes: Int get() = options.sumOf { it.votes }
}

@Serializable
data class MessageDeletionRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("deleted_at") val deletedAt: String = ""
)

@Serializable
data class MessageEditHistory(
    @SerialName("message_id") val messageId: String,
    @SerialName("editor_id") val editorId: String,
    @SerialName("old_body") val oldBody: String,
    @SerialName("new_body") val newBody: String,
    @SerialName("edited_at") val editedAt: String
)

@Serializable
data class Story(
    val id: String,
    @SerialName("user_id") val userId: String,
    val body: String = "",
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("media_mime") val mediaMime: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    val audience: String = "everyone",
    @SerialName("allowed_user_ids") val allowedUserIds: List<String> = emptyList(),
    @SerialName("replies_enabled") val repliesEnabled: Boolean = true
)

data class StoryFeedItem(
    val story: Story,
    val owner: Profile,
    val mediaUrl: String? = null,
    val viewed: Boolean = false
)

@Serializable
data class StoryReply(
    val id: String,
    @SerialName("story_id") val storyId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class StoryViewRow(
    @SerialName("story_id") val storyId: String,
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("viewed_at") val viewedAt: String = ""
)

@Serializable
data class SavedNote(
    val id: String,
    @SerialName("user_id") val userId: String,
    val body: String = "",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("created_at") val createdAt: String,
    @kotlinx.serialization.Transient val signedUrl: String? = null
)

@Serializable
data class NewSavedNote(
    @SerialName("user_id") val userId: String,
    val body: String = "",
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("id") val id: String = java.util.UUID.randomUUID().toString()
)

@Serializable
data class NewStory(
    @SerialName("user_id") val userId: String,
    val body: String = "",
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("media_mime") val mediaMime: String? = null,
    val audience: String = "everyone",
    @SerialName("allowed_user_ids") val allowedUserIds: List<String> = emptyList(),
    @SerialName("replies_enabled") val repliesEnabled: Boolean = true
)

@Serializable
data class CallSession(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("initiator_id") val initiatorId: String,
    @SerialName("recipient_id") val recipientId: String? = null,
    @SerialName("call_type") val callType: String,
    val status: String = "ringing",
    val offer: kotlinx.serialization.json.JsonObject? = null,
    val answer: kotlinx.serialization.json.JsonObject? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("ended_at") val endedAt: String? = null
)

@Serializable
data class NewCallSession(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("initiator_id") val initiatorId: String,
    @SerialName("recipient_id") val recipientId: String,
    @SerialName("call_type") val callType: String,
    val status: String = "ringing"
)

@Serializable
data class IceCandidateRow(
    @SerialName("call_id") val callId: String,
    @SerialName("sender_id") val senderId: String,
    val candidate: kotlinx.serialization.json.JsonObject
)

@Serializable
data class ProfileUpdate(
    @SerialName("display_name") val displayName: String,
    val bio: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("last_seen_visibility") val lastSeenVisibility: String = "contacts",
    @SerialName("profile_photo_visibility") val profilePhotoVisibility: String = "everyone",
    @SerialName("typing_visibility") val typingVisibility: String = "contacts",
    @SerialName("read_receipts_enabled") val readReceiptsEnabled: Boolean = true
)


@Serializable
data class MessageReadReceiptRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("read_at") val readAt: String = ""
)

@Serializable
data class MessageDeliveryReceiptRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("delivered_at") val deliveredAt: String = ""
)


@Serializable
data class ChatPresence(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String,
    val typing: Boolean = false,
    @SerialName("device_id") val deviceId: String = ""
)

@Serializable
data class ProfileAvatarPath(@SerialName("avatar_url") val avatarUrl: String? = null)

@Serializable
data class ConversationAvatarPath(@SerialName("avatar_path") val avatarPath: String? = null)
