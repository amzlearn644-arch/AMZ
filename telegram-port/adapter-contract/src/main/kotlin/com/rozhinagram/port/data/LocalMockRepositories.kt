package com.rozhinagram.port.data

import com.rozhinagram.port.domain.AuthRepository
import com.rozhinagram.port.domain.ChatMessage
import com.rozhinagram.port.domain.ChatRepository
import com.rozhinagram.port.domain.ChatSummary
import com.rozhinagram.port.domain.Contact
import com.rozhinagram.port.domain.ContactsRepository
import com.rozhinagram.port.domain.MediaObject
import com.rozhinagram.port.domain.MediaRepository
import com.rozhinagram.port.domain.PushRegistrationRepository
import com.rozhinagram.port.domain.RepositoryResult
import com.rozhinagram.port.domain.SendMessageCommand
import java.util.UUID

/**
 * In-memory prototype only. No network, Supabase, Telegram or Pushy calls are made.
 * Data is intentionally volatile and resets when the process is recreated.
 */
class LocalMockRepositories(
    private val nowMillis: () -> Long = System::currentTimeMillis
) : AuthRepository, ChatRepository, ContactsRepository, MediaRepository,
    PushRegistrationRepository {

    private val lock = Any()
    private val currentId = "local-user"
    private val chats = mutableListOf(
        ChatSummary("demo-chat", "Rozhinagram demo", "پیام آزمایشی", unreadCount = 1),
        ChatSummary("demo-channel", "کانال نمونه", "این یک کانال محلی است", isChannel = true)
    )
    private val messages = mutableMapOf(
        "demo-chat" to mutableListOf(
            ChatMessage(
                id = "demo-message-1",
                chatId = "demo-chat",
                senderId = "demo-contact",
                text = "به نمونهٔ آزمایشی روژیناگرام خوش آمدی.",
                sentAtEpochMillis = nowMillis(),
                outgoing = false
            )
        ),
        "demo-channel" to mutableListOf(
            ChatMessage(
                id = "demo-channel-message-1",
                chatId = "demo-channel",
                senderId = "demo-admin",
                text = "پیام نمونهٔ کانال",
                sentAtEpochMillis = nowMillis(),
                outgoing = false
            )
        )
    )
    private val listeners = linkedSetOf<(List<ChatSummary>) -> Unit>()

    override suspend fun currentUserId(): String = currentId

    override suspend fun signOut() = Unit

    override suspend fun observeChats(
        onChanged: (List<ChatSummary>) -> Unit
    ): AutoCloseable {
        synchronized(lock) {
            listeners += onChanged
            onChanged(chats.toList())
        }
        return AutoCloseable {
            synchronized(lock) { listeners -= onChanged }
        }
    }

    override suspend fun loadMessages(
        chatId: String,
        limit: Int
    ): RepositoryResult<List<ChatMessage>> = synchronized(lock) {
        val chatMessages = messages[chatId]
            ?: return@synchronized RepositoryResult.Failure("گفتگو در داده‌های آزمایشی پیدا نشد")
        RepositoryResult.Success(chatMessages.takeLast(limit.coerceAtLeast(0)).toList())
    }

    override suspend fun sendMessage(
        command: SendMessageCommand
    ): RepositoryResult<ChatMessage> {
        val text = command.text.trim()
        if (text.isEmpty()) return RepositoryResult.Failure("متن پیام خالی است")

        val sent = synchronized(lock) {
            if (chats.none { it.id == command.chatId && !it.isChannel }) {
                return@synchronized null
            }
            val message = ChatMessage(
                id = UUID.randomUUID().toString(),
                chatId = command.chatId,
                senderId = currentId,
                text = text,
                sentAtEpochMillis = nowMillis(),
                outgoing = true
            )
            messages.getOrPut(command.chatId) { mutableListOf() }.add(message)
            val index = chats.indexOfFirst { it.id == command.chatId }
            if (index >= 0) chats[index] = chats[index].copy(lastMessage = text)
            listeners.toList().forEach { it(chats.toList()) }
            message
        } ?: return RepositoryResult.Failure("ارسال در این نمونهٔ محلی پشتیبانی نمی‌شود")
        return RepositoryResult.Success(sent)
    }

    override suspend fun markChatRead(chatId: String): RepositoryResult<Unit> =
        synchronized(lock) {
            val index = chats.indexOfFirst { it.id == chatId }
            if (index < 0) return@synchronized RepositoryResult.Failure("گفتگو پیدا نشد")
            chats[index] = chats[index].copy(unreadCount = 0)
            listeners.toList().forEach { it(chats.toList()) }
            RepositoryResult.Success(Unit)
        }

    override suspend fun search(query: String): RepositoryResult<List<Contact>> {
        val normalized = query.trim()
        if (normalized.length < 3) return RepositoryResult.Success(emptyList())
        val contacts = listOf(
            Contact("demo-contact", "کاربر نمونه", "sample_user"),
            Contact("demo-admin", "مدیر کانال", "channel_admin")
        )
        return RepositoryResult.Success(
            contacts.filter {
                it.displayName.contains(normalized, ignoreCase = true) ||
                    it.username.orEmpty().contains(normalized, ignoreCase = true)
            }
        )
    }

    override suspend fun upload(
        localUri: String,
        mimeType: String
    ): RepositoryResult<MediaObject> = RepositoryResult.Failure(
        "بارگذاری رسانه تا اتصال به بک‌اند مستقل غیرفعال است"
    )

    override suspend fun download(mediaId: String): RepositoryResult<String> =
        RepositoryResult.Failure("دریافت رسانه در نمونهٔ محلی در دسترس نیست")

    override suspend fun registerCurrentDevice(): RepositoryResult<Unit> =
        RepositoryResult.Failure("ثبت Pushy تا راه‌اندازی بک‌اند مستقل غیرفعال است")

    override suspend fun unregisterCurrentDevice(): RepositoryResult<Unit> =
        RepositoryResult.Success(Unit)
}
