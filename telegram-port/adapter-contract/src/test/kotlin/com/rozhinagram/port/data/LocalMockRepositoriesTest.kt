package com.rozhinagram.port.data

import com.rozhinagram.port.domain.RepositoryResult
import com.rozhinagram.port.domain.SendMessageCommand
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocalMockRepositoriesTest {
    @Test
    fun registrationRejectsDuplicateUsernameAndPhone() = runBlocking {
        val repository = LocalMockRepositories()
        assertTrue(repository.register("09123456789", "amin_user", "StrongPass123") is RepositoryResult.Success)
        assertTrue(repository.register("09111111111", "amin_user", "StrongPass123") is RepositoryResult.Failure)
        assertTrue(repository.register("09123456789", "other_user", "StrongPass123") is RepositoryResult.Failure)
    }

    @Test
    fun loginAcceptsPhoneOrUsernameAndRejectsWrongPassword() = runBlocking {
        val repository = LocalMockRepositories()
        repository.register("09123456789", "amin_user", "StrongPass123")
        assertTrue(repository.login("09123456789", "StrongPass123") is RepositoryResult.Success)
        assertTrue(repository.login("amin_user", "StrongPass123") is RepositoryResult.Success)
        assertTrue(repository.login("amin_user", "wrong-password") is RepositoryResult.Failure)
    }

    @Test
    fun sendsTrimmedTextAndUpdatesChatPreview() = runBlocking {
        val repository = LocalMockRepositories(nowMillis = { 1234L })
        val sent = repository.sendMessage(SendMessageCommand("demo-chat", "  سلام  "))
        assertTrue(sent is RepositoryResult.Success)
        val message = (sent as RepositoryResult.Success).value
        assertEquals("سلام", message.text)
        assertTrue(message.outgoing)
        var preview = ""
        val subscription = repository.observeChats { chats ->
            preview = chats.first { it.id == "demo-chat" }.lastMessage
        }
        subscription.close()
        assertEquals("سلام", preview)
        val loaded = repository.loadMessages("demo-chat", 50) as RepositoryResult.Success
        assertEquals("سلام", loaded.value.last().text)
    }

    @Test
    fun rejectsBlankMessages() = runBlocking {
        val result = LocalMockRepositories().sendMessage(SendMessageCommand("demo-chat", "  "))
        assertTrue(result is RepositoryResult.Failure)
    }

    @Test
    fun channelIsReadOnlyInLocalPrototype() = runBlocking {
        val result = LocalMockRepositories().sendMessage(SendMessageCommand("demo-channel", "نباید ارسال شود"))
        assertTrue(result is RepositoryResult.Failure)
    }

    @Test
    fun contactSearchRequiresThreeCharacters() = runBlocking {
        val repository = LocalMockRepositories()
        val short = repository.search("sa") as RepositoryResult.Success
        assertTrue(short.value.isEmpty())
        val match = repository.search("sample") as RepositoryResult.Success
        assertEquals("sample_user", match.value.single().username)
    }

    @Test
    fun chatObserverCanBeUnsubscribed() = runBlocking {
        val repository = LocalMockRepositories()
        var updates = 0
        val subscription = repository.observeChats { updates++ }
        assertEquals(1, updates)
        subscription.close()
        repository.sendMessage(SendMessageCommand("demo-chat", "test"))
        assertEquals(1, updates)
    }

    @Test
    fun markReadClearsUnreadCount() = runBlocking {
        val repository = LocalMockRepositories()
        assertTrue(repository.markChatRead("demo-chat") is RepositoryResult.Success)
        var unread = -1
        val subscription = repository.observeChats { chats ->
            unread = chats.first { it.id == "demo-chat" }.unreadCount
        }
        subscription.close()
        assertEquals(0, unread)
    }
    @Test
    fun sendsReplyReferenceWithMessage() = runBlocking {
        val repository = LocalMockRepositories(nowMillis = { 5678L })
        val original = repository.sendMessage(SendMessageCommand("demo-chat", "پیام اصلی"))
            as RepositoryResult.Success
        val reply = repository.sendMessage(
            SendMessageCommand("demo-chat", "پاسخ", replyToMessageId = original.value.id)
        ) as RepositoryResult.Success
        assertEquals(original.value.id, reply.value.replyToMessageId)
        val loaded = repository.loadMessages("demo-chat", 50) as RepositoryResult.Success
        assertEquals(original.value.id, loaded.value.last().replyToMessageId)
    }

}
