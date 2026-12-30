package com.amz.messenger.telegramport

import com.amz.messenger.data.ChatMessage
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.ConversationItem
import com.amz.messenger.data.MessageDeliveryStatus
import com.amz.messenger.data.Profile
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transform

/**
 * Rozhinagram-owned adapter between the Telegram-derived chat presentation and the
 * existing Supabase repository. No Telegram transport/model types cross this boundary.
 *
 * The message stream is supplied by the host chat lifecycle so the existing Supabase
 * Realtime subscription, encrypted cache and reconciliation logic remain authoritative.
 */
class RozhinagramTelegramChatGateway(
    private val item: ConversationItem,
    private val userId: String,
    private val currentProfile: Profile?,
    private val repository: ChatRepository,
    private val messageSnapshots: Flow<List<ChatMessage>>,
) : TelegramChatPortGateway {

    @Volatile
    private var membersById: Map<String, Profile> = emptyMap()

    override fun observeConversation(conversationId: String): Flow<List<TelegramPortMessage>> {
        require(conversationId == item.conversation.id) { "شناسهٔ گفتگو معتبر نیست." }
        return messageSnapshots.distinctUntilChanged().transform { messages ->
            val ids = messages.map { it.id }
            val reactions = try {
                repository.getReactionsForMessages(ids, userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                emptyMap()
            }
            val statuses = try {
                repository.getMessageStatuses(messages.filter { it.senderId == userId }.map { it.id })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                emptyMap()
            }
            emit(messages.map { message ->
                message.toTelegramPortMessage(
                    userId = userId,
                    senderProfiles = membersById,
                    currentProfile = currentProfile,
                    reactions = reactions[message.id].orEmpty(),
                    delivery = statuses[message.id]
                )
            })
        }
    }

    override suspend fun getConversation(conversationId: String): TelegramPortConversation? {
        if (conversationId != item.conversation.id) return null
        val type = item.conversation.conversationType
        val isChannel = type == "channel"
        val canPost = !isChannel || item.myRole == "owner" || item.myRole == "admin"
        return TelegramPortConversation(
            id = item.conversation.id,
            title = item.title,
            isGroup = type == "group",
            isChannel = isChannel,
            canSendMessages = canPost,
            avatarUrl = item.avatarUrl,
            subtitle = item.subtitle
        )
    }

    override suspend fun getMembers(conversationId: String): List<TelegramPortMember> {
        if (conversationId != item.conversation.id) return emptyList()
        val members = repository.getMembers(conversationId)
        membersById = members.associate { (profile, _) -> profile.id to profile }
        return members.map { (profile, member) ->
            TelegramPortMember(
                userId = profile.id,
                displayName = profile.displayName,
                avatarUrl = profile.avatarUrl,
                isOnline = false
            )
        }
    }

    override suspend fun loadOlderMessages(
        conversationId: String,
        beforeCreatedAt: String,
        limit: Int
    ): TelegramPortPage {
        require(conversationId == item.conversation.id) { "شناسهٔ گفتگو معتبر نیست." }
        val older = repository.getOlderMessages(
            conversationId = conversationId,
            userId = userId,
            beforeCreatedAt = beforeCreatedAt,
            pageSize = limit.coerceIn(1, 100)
        )
        return TelegramPortPage(
            messages = older.map { it.toTelegramPortMessage(userId, membersById, currentProfile) },
            hasOlderMessages = older.size >= limit.coerceIn(1, 100)
        )
    }

    override suspend fun sendText(
        conversationId: String,
        text: String,
        replyToMessageId: String?,
        clientMessageId: String?,
        ttlSeconds: Long?,
        silent: Boolean,
        topicId: String?
    ): TelegramPortSendResult {
        if (conversationId != item.conversation.id) return TelegramPortSendResult.Rejected("گفتگو پیدا نشد.")
        if (!TelegramChatPortMapper.canSend(item.conversation.conversationType, item.myRole)) return TelegramPortSendResult.Rejected("اجازهٔ ارسال پیام نداری.")
        val id = clientMessageId ?: UUID.randomUUID().toString()
        return try {
            repository.sendText(
                conversationId = conversationId,
                senderId = userId,
                body = text,
                replyTo = replyToMessageId,
                clientMessageId = id,
                ttlSeconds = ttlSeconds,
                silent = silent,
                topicId = topicId
            )
            TelegramPortSendResult.Sent(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            TelegramPortSendResult.Rejected(failure.message ?: "ارسال پیام انجام نشد.")
        }
    }

    override suspend fun editText(messageId: String, text: String): Boolean = try {
        repository.editMessage(messageId, text)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        false
    }

    override suspend fun deleteMessages(messageIds: List<String>, forEveryone: Boolean): Boolean {
        if (messageIds.isEmpty()) return false
        return try {
            messageIds.distinct().forEach { id ->
                if (forEveryone) repository.deleteMessageForEveryone(id)
                else repository.deleteMessageForMe(id)
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun toggleReaction(messageId: String, reaction: String): Boolean = try {
        repository.toggleReaction(messageId, userId, reaction)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        false
    }

    override suspend fun markRead(conversationId: String, throughMessageId: String) {
        if (conversationId == item.conversation.id) repository.markRead(conversationId, userId)
    }

    override suspend fun setTyping(conversationId: String, isTyping: Boolean) {
        if (conversationId == item.conversation.id) {
            repository.setTypingStatus(
                conversationId = conversationId,
                userId = userId,
                displayName = currentProfile?.displayName ?: "کاربر",
                typing = isTyping
            )
        }
    }
}

private fun ChatMessage.toTelegramPortMessage(
    userId: String,
    senderProfiles: Map<String, Profile>,
    currentProfile: Profile?,
    reactions: List<com.amz.messenger.data.ReactionSummary> = emptyList(),
    delivery: MessageDeliveryStatus? = null,
): TelegramPortMessage {
    val outgoing = senderId == userId
    val sender = if (outgoing) currentProfile else senderProfiles[senderId]
    val kind = TelegramChatPortMapper.messageKind(messageType)
    val attachment = if (attachmentPath != null || attachmentName != null) {
        listOf(
            TelegramPortAttachment(
                id = id,
                kind = kind,
                displayName = attachmentName,
                mimeType = attachmentMime,
                sizeBytes = attachmentSize
            )
        )
    } else emptyList()
    val state = TelegramChatPortMapper.deliveryState(delivery)
    return TelegramPortMessage(
        id = id,
        conversationId = conversationId,
        senderId = senderId,
        senderName = sender?.displayName ?: if (outgoing) "شما" else "کاربر",
        senderAvatarUrl = sender?.avatarUrl,
        createdAtEpochMs = TelegramChatPortMapper.epochMillis(createdAt),
        text = body,
        kind = kind,
        deliveryState = state,
        replyToMessageId = replyTo,
        edited = editedAt != null,
        isDeleted = deletedAt != null,
        isOutgoing = outgoing,
        attachments = attachment,
        reactionCounts = reactions.associate { it.emoji to it.count },
        currentUserReactions = reactions.filter { it.mine }.map { it.emoji }.toSet()
    )
}

