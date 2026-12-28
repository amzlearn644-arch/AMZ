package com.rozhinagram.port.domain

/**
 * Provider-neutral domain contracts for the TGPORT-7K29 prototype.
 *
 * These contracts deliberately contain no Supabase, Telegram/MTProto, Firebase,
 * or Pushy types. The UI port must depend on these contracts rather than on
 * Telegram controllers or backend SDK objects.
 */
data class ChatSummary(
    val id: String,
    val title: String,
    val lastMessage: String,
    val unreadCount: Int = 0,
    val isChannel: Boolean = false,
    val isGroup: Boolean = false,
    val username: String? = null,
    val isJoined: Boolean = true,
    val canPost: Boolean = true,
    val isOwner: Boolean = false
)

data class ChatMessage(
    val id: String,
    val chatId: String,
    val senderId: String,
    val text: String,
    val sentAtEpochMillis: Long,
    val outgoing: Boolean,
    val replyToMessageId: String? = null,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val deliveryStatus: String = "sent"
)

data class SendMessageCommand(
    val chatId: String,
    val text: String,
    val replyToMessageId: String? = null,
    val clientNonce: String = java.util.UUID.randomUUID().toString()
)

sealed interface RepositoryResult<out T> {
    data class Success<T>(val value: T) : RepositoryResult<T>
    data class Failure(val reason: String) : RepositoryResult<Nothing>
}

data class AuthUser(val id: String, val phone: String, val username: String)

interface AuthRepository {
    suspend fun register(phone: String, username: String, password: String): RepositoryResult<AuthUser>
    suspend fun login(identifier: String, password: String): RepositoryResult<AuthUser>
    suspend fun currentUserId(): String?
    suspend fun signOut()
}

interface ChatRepository {
    suspend fun observeChats(onChanged: (List<ChatSummary>) -> Unit): AutoCloseable
    suspend fun loadMessages(chatId: String, limit: Int = 50): RepositoryResult<List<ChatMessage>>
    suspend fun sendMessage(command: SendMessageCommand): RepositoryResult<ChatMessage>
    suspend fun markChatRead(chatId: String): RepositoryResult<Unit>
}

interface ContactsRepository {
    suspend fun search(query: String): RepositoryResult<List<Contact>>
}

data class ChatMember(val id: String, val username: String, val role: String)

data class Contact(
    val id: String,
    val displayName: String,
    val username: String? = null
)

interface MediaRepository {
    suspend fun upload(localUri: String, mimeType: String): RepositoryResult<MediaObject>
    suspend fun download(mediaId: String): RepositoryResult<String>
}

data class MediaObject(
    val id: String,
    val mimeType: String,
    val remoteUri: String
)

/** Pushy-specific implementation belongs in an adapter module, not in UI/domain. */
interface PushRegistrationRepository {
    suspend fun registerCurrentDevice(): RepositoryResult<Unit>
    suspend fun unregisterCurrentDevice(): RepositoryResult<Unit>
}
