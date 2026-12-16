package com.amz.messenger.data

import android.content.Context
import android.net.Uri
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import java.util.UUID

class ChatRepository {
    private val client = SupabaseProvider.client
    private val db get() = client.postgrest

    suspend fun getProfile(userId: String): Profile =
        db["profiles"].select { filter { eq("id", userId) } }.decodeSingle()

    suspend fun updateLastSeen(userId: String) {
        db["profiles"].update({
            set("last_seen_at", java.time.Instant.now().toString())
        }) { filter { eq("id", userId) } }
    }

    suspend fun searchUsers(query: String): List<Profile> {
        if (query.isBlank()) return emptyList()
        return db["profiles"].select {
            filter { ilike("username", "%${query.trim()}%") }
            limit(30)
        }.decodeList()
    }

    suspend fun getConversations(userId: String, includeArchived: Boolean = false): List<ConversationItem> {
        val memberships: List<MemberRow> = db["conversation_members"].select {
            filter { eq("user_id", userId) }
        }.decodeList()
        val rows = memberships.filter { includeArchived || !it.isArchived }
        val items = mutableListOf<ConversationItem>()
        for (member in rows) {
            val conversation = runCatching {
                db["conversations"].select {
                    filter { eq("id", member.conversationId) }
                }.decodeSingle<Conversation>()
            }.getOrNull() ?: continue

            val title = if (conversation.conversationType == "direct") {
                val peer = db["conversation_members"].select {
                    filter { eq("conversation_id", conversation.id) }
                }.decodeList<MemberRow>().firstOrNull { it.userId != userId }
                val profile = peer?.let { runCatching { getProfile(it.userId) }.getOrNull() }
                profile?.displayName ?: profile?.username?.let { "@$it" } ?: "گفتگوی خصوصی"
            } else {
                conversation.title ?: "گروه"
            }
            val subtitle = when (conversation.conversationType) {
                "channel" -> "کانال"
                "group" -> "گروه"
                else -> "گفتگوی خصوصی"
            }
            items += ConversationItem(conversation, title, subtitle, member.isArchived, member.isMuted)
        }
        return items.sortedByDescending { it.conversation.createdAt }
    }

    suspend fun getMessages(conversationId: String): List<ChatMessage> =
        db["messages"].select {
            filter { eq("conversation_id", conversationId) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(150)
        }.decodeList<ChatMessage>().reversed()

    suspend fun createDirect(peerId: String): String {
        val params = buildJsonObject {
            putJsonArray("p_member_ids") { add(peerId) }
            put("p_is_group", false)
            put("p_title", JsonNull)
        }
        return db.rpc("create_conversation", params).decodeAs<String>()
    }

    suspend fun createGroup(title: String, memberIds: List<String>): String {
        val params = buildJsonObject {
            putJsonArray("p_member_ids") { memberIds.forEach { add(it) } }
            put("p_is_group", true)
            put("p_title", title)
        }
        return db.rpc("create_conversation", params).decodeAs<String>()
    }

    suspend fun createChannel(title: String, description: String): String {
        val params = buildJsonObject {
            put("p_title", title)
            put("p_description", description)
            put("p_is_public", true)
        }
        return db.rpc("create_channel", params).decodeAs<String>()
    }

    suspend fun sendText(conversationId: String, senderId: String, body: String, replyTo: String? = null) {
        db["messages"].insert(NewMessage(conversationId, senderId, body.trim(), replyTo = replyTo))
    }

    suspend fun editMessage(messageId: String, body: String) {
        db["messages"].update({
            set("body", body)
            set("edited_at", java.time.Instant.now().toString())
        }) { filter { eq("id", messageId) } }
    }

    suspend fun deleteMessage(messageId: String) {
        db["messages"].update({
            set("body", "این پیام حذف شد")
            set("deleted_at", java.time.Instant.now().toString())
        }) { filter { eq("id", messageId) } }
    }

    suspend fun saveMessage(userId: String, messageId: String) {
        db["saved_messages"].insert(buildJsonObject {
            put("user_id", userId)
            put("message_id", messageId)
        })
    }

    suspend fun react(messageId: String, userId: String, emoji: String) {
        db["message_reactions"].insert(buildJsonObject {
            put("message_id", messageId)
            put("user_id", userId)
            put("emoji", emoji)
        })
    }

    suspend fun markRead(conversationId: String, userId: String) {
        db["conversation_members"].update({
            set("last_read_at", java.time.Instant.now().toString())
        }) {
            filter {
                eq("conversation_id", conversationId)
                eq("user_id", userId)
            }
        }
    }

    suspend fun setConversationPreference(
        conversationId: String,
        userId: String,
        archived: Boolean? = null,
        muted: Boolean? = null
    ) {
        db["conversation_members"].update({
            if (archived != null) set("is_archived", archived)
            if (muted != null) set("is_muted", muted)
        }) {
            filter {
                eq("conversation_id", conversationId)
                eq("user_id", userId)
            }
        }
    }

    suspend fun searchMessages(conversationId: String, query: String): List<ChatMessage> =
        db["messages"].select {
            filter {
                eq("conversation_id", conversationId)
                ilike("body", "%${query.trim()}%")
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(50)
        }.decodeList()

    suspend fun uploadFile(context: Context, uri: Uri, conversationId: String, userId: String) {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val name = uri.lastPathSegment?.substringAfterLast('/')?.take(100) ?: "attachment"
        val extension = name.substringAfterLast('.', "").lowercase()
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("فایل قابل خواندن نیست.")
        }
        val blockedExtensions = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "tif", "tiff",
            "mp4", "m4v", "mov", "avi", "mkv", "webm", "3gp", "mpeg", "mpg"
        )
        val imageSignature =
            (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) ||
            (bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))) ||
            (bytes.size >= 6 && (bytes.copyOfRange(0, 6).decodeToString() == "GIF87a" || bytes.copyOfRange(0, 6).decodeToString() == "GIF89a")) ||
            (bytes.size >= 12 && bytes.copyOfRange(0, 4).decodeToString() == "RIFF" && bytes.copyOfRange(8, 12).decodeToString() == "WEBP")
        val mediaTypeBlocked = mime.startsWith("image/") || mime.startsWith("video/") ||
            extension in blockedExtensions || imageSignature
        require(!mediaTypeBlocked) {
            "ارسال عکس و ویدئو در این پیام‌رسان غیرفعال است."
        }
        require(bytes.size <= 50 * 1024 * 1024) { "حداکثر حجم فایل ۵۰ مگابایت است." }
        val path = "$conversationId/$userId/${UUID.randomUUID()}_$name"
        client.storage.from("amz-chat-files").upload(path, bytes)
        db["messages"].insert(
            NewMessage(
                conversationId = conversationId,
                senderId = userId,
                body = "فایل: $name",
                messageType = if (mime.startsWith("audio/")) "voice" else "file",
                attachmentPath = path,
                attachmentName = name,
                attachmentMime = mime.ifBlank { "application/octet-stream" },
                attachmentSize = bytes.size.toLong()
            )
        )
    }

    suspend fun getSavedMessages(userId: String): List<ChatMessage> {
        val saved = db["saved_messages"].select {
            filter { eq("user_id", userId) }
            order("saved_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(100)
        }.decodeList<SavedMessageRow>()
        if (saved.isEmpty()) return emptyList()
        val messages = mutableListOf<ChatMessage>()
        for (row in saved) {
            val message = runCatching {
                db["messages"].select { filter { eq("id", row.messageId) } }.decodeSingle<ChatMessage>()
            }.getOrNull()
            if (message != null) messages += message
        }
        return messages
    }
}
