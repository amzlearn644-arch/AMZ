package com.amz.messenger.data

import android.content.Context
import android.net.Uri
import com.amz.messenger.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

class ChatRepository(context: Context) {
    private val localCache = LocalChatCache(context.applicationContext)
    private val client = SupabaseProvider.client
    private val db get() = client.postgrest

    suspend fun getProfile(userId: String): Profile =
        db["profiles"].select { filter { eq("id", userId) } }.decodeSingle()

    suspend fun updateLastSeen(userId: String) {
        db["profiles"].update({ set("last_seen_at", Instant.now().toString()) }) {
            filter { eq("id", userId) }
        }
    }

    suspend fun updateProfile(userId: String, displayName: String, bio: String, visibility: String) {
        require(displayName.trim().length in 2..40) { "نام نمایشی باید بین ۲ تا ۴۰ نویسه باشد." }
        require(bio.length <= 160) { "دربارهٔ من حداکثر ۱۶۰ نویسه است." }
        require(visibility in setOf("everyone", "contacts", "nobody"))
        db["profiles"].update({
            set("display_name", displayName.trim())
            set("bio", bio.trim())
            set("last_seen_visibility", visibility)
        }) { filter { eq("id", userId) } }
    }

    suspend fun updatePrivacySettings(
        userId: String,
        lastSeenVisibility: String,
        profilePhotoVisibility: String,
        typingVisibility: String,
        readReceiptsEnabled: Boolean,
        isSearchable: Boolean
    ) {
        require(lastSeenVisibility in setOf("everyone", "contacts", "nobody"))
        require(profilePhotoVisibility in setOf("everyone", "contacts", "nobody"))
        require(typingVisibility in setOf("everyone", "contacts", "nobody"))
        db["profiles"].update({
            set("last_seen_visibility", lastSeenVisibility)
            set("profile_photo_visibility", profilePhotoVisibility)
            set("typing_visibility", typingVisibility)
            set("read_receipts_enabled", readReceiptsEnabled)
            set("is_searchable", isSearchable)
        }) { filter { eq("id", userId) } }
    }

    suspend fun updateAvatar(userId: String, uri: Uri, context: Context): String {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        require(mime in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) {
            "فرمت تصویر پروفایل پشتیبانی نمی‌شود."
        }
        val existingPhotos = db["profile_photos"].select {
            filter { eq("user_id", userId) }
        }.decodeList<ProfilePhotoRow>()
        val currentAvatar = getProfile(userId).avatarUrl
        val avatarAlreadyListed = existingPhotos.any {
            "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/amz-avatars/${it.storagePath}" == currentAvatar
        }
        val visiblePhotoCount = existingPhotos.size + if (currentAvatar != null && !avatarAlreadyListed) 1 else 0
        require(visiblePhotoCount < 6) { "حداکثر ۶ عکس پروفایل می‌توانی داشته باشی؛ ابتدا یکی را حذف کن." }
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("تصویر قابل خواندن نیست.")
        }
        require(bytes.size <= 5 * 1024 * 1024) { "حداکثر حجم تصویر پروفایل ۵ مگابایت است." }
        val ext = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/avif" -> "avif"
            else -> "jpg"
        }
        val path = "$userId/${UUID.randomUUID()}.$ext"
        client.storage.from("amz-avatars").upload(path, bytes)
        val publicUrl = "${com.amz.messenger.BuildConfig.SUPABASE_URL}/storage/v1/object/public/amz-avatars/$path"
        db["profiles"].update({ set("avatar_url", publicUrl) }) { filter { eq("id", userId) } }
        db["profile_photos"].insert(buildJsonObject {
            put("user_id", userId); put("storage_path", path); put("position", existingPhotos.size)
        })
        return publicUrl
    }

    suspend fun getProfilePhotos(userId: String): List<String> {
        val rows = db["profile_photos"].select {
            filter { eq("user_id", userId) }
            order("position", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(6)
        }.decodeList<ProfilePhotoRow>()
        val stored = rows.map { "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/amz-avatars/${it.storagePath}" }
        val primary = getProfile(userId).avatarUrl
        return (listOfNotNull(primary) + stored).distinct().take(6)
    }

    suspend fun setPrimaryProfilePhoto(userId: String, photoUrl: String) {
        val path = photoUrl.substringAfter("/amz-avatars/", "")
        require(path.startsWith("$userId/")) { "تصویر پروفایل معتبر نیست." }
        db["profiles"].update({ set("avatar_url", photoUrl) }) { filter { eq("id", userId) } }
    }

    suspend fun deleteProfilePhoto(userId: String, photoUrl: String) {
        val path = photoUrl.substringAfter("/amz-avatars/", "")
        require(path.startsWith("$userId/")) { "تصویر پروفایل معتبر نیست." }
        db["profile_photos"].delete { filter { eq("user_id", userId); eq("storage_path", path) } }
        if (photoUrl == getProfile(userId).avatarUrl) {
            val remainingRows = db["profile_photos"].select {
                filter { eq("user_id", userId) }
                order("position", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
                limit(6)
            }.decodeList<ProfilePhotoRow>()
            val nextAvatar = remainingRows.firstOrNull()?.storagePath?.let {
                "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/amz-avatars/$it"
            }
            db["profiles"].update({ set("avatar_url", nextAvatar) }) { filter { eq("id", userId) } }
        }
    }

    suspend fun searchUsers(query: String, pageSize: Int = 30): List<Profile> {
        val clean = query.trim().removePrefix("@")
        if (clean.isBlank()) return emptyList()
        return client.postgrest.rpc("search_profiles_normalized", buildJsonObject {
            put("p_query", clean)
            put("p_limit", pageSize.coerceIn(1, 50))
        }).decodeList()
    }

    suspend fun searchAllMessages(query: String, pageSize: Int = 50): List<ChatMessage> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return db["messages"].select {
            filter { ilike("body", "%$clean%") }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(pageSize.coerceIn(1, 100).toLong())
        }.decodeList()
    }

    suspend fun getPublicChannelPreview(conversationId: String, pageSize: Int = 20): List<ChatMessage> =
        client.postgrest.rpc("get_public_channel_preview", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_limit", pageSize.coerceIn(1, 30))
        }).decodeList()

    suspend fun searchPublicChannels(query: String, pageSize: Int = 30): List<Conversation> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return client.postgrest.rpc("search_public_channels_for_preview", buildJsonObject {
            put("p_query", clean); put("p_limit", pageSize.coerceIn(1, 50))
        }).decodeList()
    }

    suspend fun searchPublicGroups(query: String, pageSize: Int = 30): List<Conversation> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return client.postgrest.rpc("search_public_groups_for_preview", buildJsonObject {
            put("p_query", clean); put("p_limit", pageSize.coerceIn(1, 50))
        }).decodeList()
    }

    suspend fun getConversations(userId: String, includeArchived: Boolean = false): List<ConversationItem> {
        try {
        val memberships = db["conversation_members"].select {
            filter { eq("user_id", userId) }
        }.decodeList<MemberRow>()
        val items = mutableListOf<ConversationItem>()
        for (member in memberships.filter { includeArchived || !it.isArchived }) {
            val conversation = runCatching {
                db["conversations"].select { filter { eq("id", member.conversationId) } }
                    .decodeSingle<Conversation>()
            }.getOrNull() ?: continue

            val members = runCatching {
                db["conversation_members"].select { filter { eq("conversation_id", conversation.id) } }
                    .decodeList<MemberRow>()
            }.getOrDefault(emptyList())
            val peer = members.firstOrNull { it.userId != userId }
            val profile = peer?.let { runCatching { getProfile(it.userId) }.getOrNull() }
            val title = when (conversation.conversationType) {
                "direct" -> profile?.displayName ?: profile?.username?.let { "@$it" } ?: "گفتگوی خصوصی"
                "channel" -> conversation.title ?: "کانال"
                else -> conversation.title ?: "گروه"
            }
            val lastMessage = runCatching {
                db["messages"].select {
                    filter { eq("conversation_id", conversation.id) }
                    order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                    limit(1)
                }.decodeList<ChatMessage>().firstOrNull()
            }.getOrNull()
            val unread = runCatching {
                db["messages"].select {
                    filter {
                        eq("conversation_id", conversation.id)
                        neq("sender_id", userId)
                        if (member.lastReadAt != null) gt("created_at", member.lastReadAt)
                    }
                    limit(100)
                }.decodeList<ChatMessage>().size
            }.getOrDefault(0)
            val subtitle = when (conversation.conversationType) {
                "channel" -> "کانال عمومی"
                "group" -> "گروه • ${members.size} عضو"
                else -> "گفتگوی خصوصی"
            }
            items += ConversationItem(
                conversation = conversation,
                title = title,
                subtitle = subtitle,
                avatarUrl = profile?.takeIf {
                    it.profilePhotoVisibility == "everyone" ||
                        (it.profilePhotoVisibility == "contacts" && conversation.conversationType == "direct")
                }?.avatarUrl,
                lastMessage = lastMessage,
                unreadCount = unread,
                archived = member.isArchived,
                muted = member.isMuted,
                myRole = member.role,
                peerId = peer?.userId,
                adminPermissions = member.adminPermissions
            )
        }
        val sorted = items.sortedWith(compareByDescending<ConversationItem> { it.lastMessage?.createdAt ?: it.conversation.createdAt })
        localCache.saveConversations(userId, sorted)
        return sorted
        } catch (error: Exception) {
            val cached = localCache.loadConversations(userId, includeArchived)
            if (cached.isNotEmpty()) return cached
            throw error
        }
    }

    suspend fun getCachedConversations(
        userId: String,
        includeArchived: Boolean = false
    ): List<ConversationItem> = localCache.loadConversations(userId, includeArchived)

    suspend fun getCachedMessages(
        conversationId: String,
        userId: String
    ): List<ChatMessage> = localCache.loadMessages(userId, conversationId)

    suspend fun saveCachedMessages(
        userId: String,
        conversationId: String,
        messages: List<ChatMessage>
    ) = localCache.saveMessages(userId, conversationId, messages, 100)

    suspend fun clearLocalMessageCache(userId: String) = localCache.clearMessages(userId)

    suspend fun localMessageCacheSize(userId: String): Long = localCache.messageCacheSize(userId)

    suspend fun getOlderMessages(
        conversationId: String,
        userId: String,
        beforeCreatedAt: String,
        pageSize: Int = 40
    ): List<ChatMessage> {
        val deletedForMe = runCatching {
            db["message_deletions"].select {
                filter { eq("user_id", userId) }
                limit(500)
            }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
        }.getOrDefault(emptySet())
        return db["messages"].select {
            filter {
                eq("conversation_id", conversationId)
                lt("created_at", beforeCreatedAt)
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(pageSize.coerceIn(1, 100).toLong())
        }.decodeList<ChatMessage>().asReversed().filterNot { it.id in deletedForMe }
    }

    suspend fun getMessages(conversationId: String, userId: String, pageSize: Int = 40): List<ChatMessage> {
        return try {
            val deletedForMe = runCatching {
                db["message_deletions"].select {
                    filter { eq("user_id", userId) }
                    limit(500)
                }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
            }.getOrDefault(emptySet())
            val latest = db["messages"].select {
                filter { eq("conversation_id", conversationId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                limit(pageSize.coerceIn(1, 200).toLong())
            }.decodeList<ChatMessage>().asReversed().filterNot { it.id in deletedForMe }
            localCache.saveMessages(userId, conversationId, latest, 100)
            latest
        } catch (error: Exception) {
            val cached = localCache.loadMessages(userId, conversationId)
            if (cached.isNotEmpty()) cached else throw error
        }
    }

    suspend fun getPinnedMessages(conversationId: String): List<ChatMessage> =
        db["messages"].select {
            filter { eq("conversation_id", conversationId); eq("is_pinned", true) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(30)
        }.decodeList()

    suspend fun createDirect(peerId: String): String {
        val params = buildJsonObject {
            putJsonArray("p_member_ids") { add(peerId) }
            put("p_is_group", false)
            put("p_title", kotlinx.serialization.json.JsonNull)
        }
        return client.postgrest.rpc("create_conversation", params).decodeAs<String>()
    }

    suspend fun createGroup(title: String, memberIds: List<String>, isPublic: Boolean = false): String {
        val ids = memberIds.distinct().take(99)
        return client.postgrest.rpc("create_group_with_visibility", buildJsonObject {
            put("p_title", title.trim())
            putJsonArray("p_member_ids") { ids.forEach { add(it) } }
            put("p_is_public", isPublic)
        }).decodeAs<String>()
    }

    suspend fun createChannel(title: String, description: String): String {
        val params = buildJsonObject {
            put("p_title", title.trim())
            put("p_description", description.trim())
            put("p_is_public", true)
        }
        return client.postgrest.rpc("create_channel", params).decodeAs<String>()
    }

    suspend fun joinPublicChannel(conversationId: String, userId: String) {
        require(userId.isNotBlank()) { "برای پیوستن باید وارد حساب شوی." }
        val joined = client.postgrest.rpc("join_public_channel", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeAs<Boolean>()
        check(joined) { "پیوستن به کانال انجام نشد." }
    }

    suspend fun joinPublicGroup(conversationId: String): Boolean =
        client.postgrest.rpc("join_public_group", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeAs<Boolean>()

    suspend fun createInvite(conversationId: String, expiresInHours: Int = 168, maxUses: Int? = null): String {
        val params = buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_expires_in_hours", expiresInHours.coerceIn(1, 8760))
            if (maxUses == null) put("p_max_uses", kotlinx.serialization.json.JsonNull)
            else put("p_max_uses", maxUses.coerceIn(1, 10000))
        }
        return client.postgrest.rpc("create_conversation_invite", params).decodeAs<String>()
    }

    suspend fun joinByInvite(code: String): String =
        client.postgrest.rpc("join_conversation_by_invite", buildJsonObject {
            put("p_invite_code", code.trim())
        }).decodeAs<String>()

    suspend fun manageMember(conversationId: String, userId: String, action: String, role: String = "member") {
        client.postgrest.rpc("manage_conversation_member", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_user_id", userId)
            put("p_action", action)
            put("p_role", role)
        })
    }

    suspend fun setConversationAdminRole(
        conversationId: String,
        userId: String,
        role: String,
        permissions: Map<String, Boolean> = emptyMap()
    ) {
        require(role in setOf("admin", "member"))
        client.postgrest.rpc("set_conversation_admin_role", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_user_id", userId)
            put("p_role", role)
            put("p_permissions", buildJsonObject {
                permissions.forEach { (key, enabled) -> put(key, enabled) }
            })
        })
    }

    suspend fun getMembers(conversationId: String): List<Pair<Profile, MemberRow>> {
        val members = db["conversation_members"].select {
            filter { eq("conversation_id", conversationId) }
        }.decodeList<MemberRow>()
        return members.mapNotNull { m -> runCatching { getProfile(m.userId) }.getOrNull()?.let { it to m } }
    }

    suspend fun updateConversationMetadata(
        conversationId: String,
        title: String,
        description: String,
        slowModeSeconds: Int
    ) {
        require(title.trim().length in 2..60) { "عنوان گفتگو باید بین ۲ تا ۶۰ نویسه باشد." }
        require(description.trim().length <= 500) { "توضیحات حداکثر ۵۰۰ نویسه است." }
        require(slowModeSeconds in 0..3600) { "محدودیت ارسال باید بین صفر تا ۳۶۰۰ ثانیه باشد." }
        client.postgrest.rpc("update_conversation_metadata", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_title", title.trim())
            put("p_description", description.trim())
            put("p_slow_mode_seconds", slowModeSeconds)
        })
    }

    suspend fun setGroupVisibility(conversationId: String, isPublic: Boolean) {
        client.postgrest.rpc("set_group_visibility", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_is_public", isPublic)
        })
    }

    suspend fun sendText(
        conversationId: String,
        senderId: String,
        body: String,
        replyTo: String? = null,
        forwardedFrom: String? = null,
        ttlSeconds: Long? = null
    ): ChatMessage {
        require(body.trim().isNotEmpty()) { "متن پیام خالی است." }
        require(body.length <= 10000) { "حداکثر طول پیام ۱۰ هزار نویسه است." }
        val expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() }
        return db["messages"].insert(
            NewMessage(conversationId, senderId, body.trim(), replyTo = replyTo, forwardedFrom = forwardedFrom, expiresAt = expiresAt)
        ).decodeSingle()
    }

    /**
     * Push delivery is requested immediately after the message is committed.
     * The Edge Function authenticates the sender JWT and keeps Pushy credentials server-side.
     */
    suspend fun notifyMessage(messageId: String, accessToken: String?) = withContext(Dispatchers.IO) {
        val token = accessToken?.takeIf { it.isNotBlank() } ?: return@withContext
        val connection = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/notify-message")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 18_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            connection.outputStream.use {
                it.write(JSONObject().put("message_id", messageId).toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IOException("Notification request failed (HTTP $status): ${response.take(180)}")
            }
            val failedGroups = runCatching { JSONObject(response).optInt("failed_groups", 0) }.getOrDefault(0)
            if (failedGroups > 0) {
                throw IOException("Pushy could not deliver to $failedGroups device group(s) after server retry.")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun createMessagePoll(
        conversationId: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean
    ): String {
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        require(question.trim().length in 3..300) { "پرسش نظرسنجی باید بین ۳ تا ۳۰۰ نویسه باشد." }
        require(cleanOptions.size in 2..10) { "نظرسنجی باید بین ۲ تا ۱۰ گزینه داشته باشد." }
        require(cleanOptions.map { it.lowercase() }.distinct().size == cleanOptions.size) { "گزینه‌های تکراری مجاز نیستند." }
        require(cleanOptions.all { it.length <= 100 }) { "هر گزینه حداکثر ۱۰۰ نویسه می‌تواند باشد." }
        return client.postgrest.rpc(
            "create_message_poll",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                put("p_question", question.trim())
                put("p_allow_multiple", allowMultiple)
                put("p_options", buildJsonArray { cleanOptions.forEach { add(JsonPrimitive(it)) } })
            }
        ).decodeAs<String>()
    }

    suspend fun getPollState(messageId: String, userId: String): PollUiState? {
        val poll = db["message_polls"].select {
            filter { eq("message_id", messageId) }
            limit(1)
        }.decodeList<MessagePollRow>().firstOrNull() ?: return null
        val options = db["message_poll_options"].select {
            filter { eq("message_id", messageId) }
            order("position", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(10)
        }.decodeList<MessagePollOptionRow>()
        val myVotes = db["message_poll_votes"].select {
            filter { eq("message_id", messageId); eq("user_id", userId) }
            limit(10)
        }.decodeList<MessagePollVoteRow>()
        return PollUiState(
            allowMultiple = poll.allowMultiple,
            isClosed = poll.isClosed,
            options = options.map { PollOptionSummary(it.id, it.optionText, it.voteCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) },
            myOptionIds = myVotes.map { it.optionId }.toSet()
        )
    }

    suspend fun voteInPoll(messageId: String, optionId: String, userId: String) {
        val state = getPollState(messageId, userId) ?: error("نظرسنجی پیدا نشد.")
        require(!state.isClosed) { "این نظرسنجی بسته شده است." }
        val alreadySelected = optionId in state.myOptionIds

        if (state.allowMultiple && alreadySelected) {
            db["message_poll_votes"].delete {
                filter { eq("message_id", messageId); eq("option_id", optionId); eq("user_id", userId) }
            }
        } else if (!alreadySelected) {
            db["message_poll_votes"].insert(
                buildJsonObject {
                    put("message_id", messageId)
                    put("option_id", optionId)
                    put("user_id", userId)
                }
            )
        }
    }

    suspend fun editMessage(messageId: String, body: String) {
        require(body.trim().isNotEmpty() && body.length <= 10000)
        db["messages"].update({
            set("body", body.trim()); set("edited_at", Instant.now().toString())
        }) { filter { eq("id", messageId) } }
    }

    suspend fun getMessageEditHistory(messageId: String): List<MessageEditHistory> =
        db["message_edit_history"].select {
            filter { eq("message_id", messageId) }
            order("edited_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(30)
        }.decodeList()

    suspend fun deleteMessageForEveryone(messageId: String) {
        // Use the server-side authorization function. A direct UPDATE only soft-deleted
        // the row for some policies and did not provide the requested two-sided deletion.
        val deleted = client.postgrest.rpc(
            "delete_message_for_everyone",
            buildJsonObject { put("p_message_id", messageId) }
        ).decodeAs<Boolean>()
        check(deleted) { "حذف دوطرفه این پیام مجاز نبود یا پیام دیگر وجود ندارد." }
    }

    suspend fun deleteDirectChatForEveryone(conversationId: String) {
        client.postgrest.rpc(
            "delete_direct_chat_for_everyone",
            buildJsonObject { put("p_conversation_id", conversationId) }
        )
    }

    suspend fun deleteMessageForMe(messageId: String) {
        client.postgrest.rpc("delete_message_for_me", buildJsonObject { put("p_message_id", messageId) })
    }

    suspend fun forwardMessage(message: ChatMessage, targetConversationId: String, senderId: String): ChatMessage {
        return db["messages"].insert(NewMessage(
            conversationId = targetConversationId, senderId = senderId,
            body = message.body, messageType = message.messageType,
            attachmentPath = message.attachmentPath, attachmentName = message.attachmentName,
            attachmentMime = message.attachmentMime, attachmentSize = message.attachmentSize,
            forwardedFrom = message.id
        )).decodeSingle()
    }

    suspend fun pinMessage(messageId: String, pinned: Boolean) {
        client.postgrest.rpc("toggle_message_pin", buildJsonObject {
            put("p_message_id", messageId); put("p_pinned", pinned)
        })
    }

    suspend fun saveMessage(userId: String, messageId: String) {
        db["saved_messages"].insert(buildJsonObject {
            put("user_id", userId); put("message_id", messageId)
        })
    }

    suspend fun getSavedMessages(userId: String): List<ChatMessage> =
        client.postgrest.rpc("get_my_saved_messages").decodeList()

    suspend fun removeSavedMessage(userId: String, messageId: String) {
        db["saved_messages"].delete { filter { eq("user_id", userId); eq("message_id", messageId) } }
    }

    suspend fun clearSavedMessages(userId: String) {
        db["saved_messages"].delete { filter { eq("user_id", userId) } }
    }

    suspend fun clearConversationHistoryForMe(conversationId: String): Int =
        client.postgrest.rpc("clear_conversation_history_for_me", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeAs<Int>()

    suspend fun toggleReaction(messageId: String, userId: String, emoji: String) {
        val existing = runCatching {
            db["message_reactions"].select {
                filter { eq("message_id", messageId); eq("user_id", userId); eq("emoji", emoji) }
                limit(1)
            }.decodeList<MessageReactionRow>().firstOrNull()
        }.getOrNull()
        if (existing != null) {
            db["message_reactions"].delete {
                filter { eq("message_id", messageId); eq("user_id", userId); eq("emoji", emoji) }
            }
        } else {
            db["message_reactions"].insert(buildJsonObject {
                put("message_id", messageId); put("user_id", userId); put("emoji", emoji)
            })
        }
    }

    suspend fun getReactions(messageId: String, userId: String): List<ReactionSummary> {
        val rows = db["message_reactions"].select {
            filter { eq("message_id", messageId) }; limit(200)
        }.decodeList<MessageReactionRow>()
        return rows.groupBy { it.emoji }.map { (emoji, items) ->
            ReactionSummary(emoji, items.size, items.any { it.userId == userId })
        }.sortedByDescending { it.count }
    }

    suspend fun markRead(conversationId: String, userId: String) {
        val now = Instant.now().toString()
        db["conversation_members"].update({ set("last_read_at", now) }) {
            filter { eq("conversation_id", conversationId); eq("user_id", userId) }
        }
        val unread = runCatching {
            db["messages"].select {
                filter { eq("conversation_id", conversationId); neq("sender_id", userId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                limit(100)
            }.decodeList<ChatMessage>()
        }.getOrDefault(emptyList())
        unread.forEach { message ->
            runCatching { db["message_read_receipts"].insert(buildJsonObject {
                put("message_id", message.id); put("user_id", userId)
            }) }
        }
    }

    suspend fun getReadMessageIds(messageIds: List<String>): Set<String> {
        if (messageIds.isEmpty()) return emptySet()
        val rows = db["message_read_receipts"].select {
            filter { isIn("message_id", messageIds) }; limit(500)
        }.decodeList<MessageReadReceiptRow>()
        return rows.map { it.messageId }.toSet()
    }

    suspend fun setConversationPreference(conversationId: String, userId: String, archived: Boolean? = null, muted: Boolean? = null) {
        db["conversation_members"].update({
            if (archived != null) set("is_archived", archived)
            if (muted != null) set("is_muted", muted)
        }) { filter { eq("conversation_id", conversationId); eq("user_id", userId) } }
    }

    suspend fun searchMessages(conversationId: String, query: String): List<ChatMessage> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return db["messages"].select {
            filter { eq("conversation_id", conversationId); ilike("body", "%$clean%") }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(50)
        }.decodeList()
    }

    suspend fun uploadAttachment(context: Context, uri: Uri, conversationId: String, userId: String, ttlSeconds: Long? = null): ChatMessage {
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        val name = uri.lastPathSegment?.substringAfterLast('/')?.take(100) ?: "attachment"
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("فایل قابل خواندن نیست.")
        }
        require(bytes.isNotEmpty()) { "فایل خالی است." }
        require(bytes.size <= 50 * 1024 * 1024) { "حداکثر حجم پیوست ۵۰ مگابایت است." }
        val type = when {
            mime.startsWith("image/") -> "image"
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "voice"
            else -> "file"
        }
        val ext = name.substringAfterLast('.', "bin").replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "bin" }
        val path = "$conversationId/$userId/${UUID.randomUUID()}.$ext"
        client.storage.from("amz-chat-files").upload(path, bytes)
        return db["messages"].insert(NewMessage(
            conversationId = conversationId, senderId = userId,
            body = when (type) { "image" -> "تصویر"; "video" -> "ویدئو"; "voice" -> "پیام صوتی"; else -> name },
            messageType = type, attachmentPath = path, attachmentName = name,
            attachmentMime = mime, attachmentSize = bytes.size.toLong(),
            expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() }
        )).decodeSingle()
    }

    suspend fun uploadVoiceFile(file: java.io.File, conversationId: String, userId: String, ttlSeconds: Long? = null): ChatMessage {
        require(file.exists() && file.length() in 1..(50L * 1024 * 1024)) { "فایل پیام صوتی معتبر نیست." }
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
        val path = "$conversationId/$userId/${UUID.randomUUID()}.m4a"
        client.storage.from("amz-chat-files").upload(path, bytes)
        return db["messages"].insert(
            NewMessage(
                conversationId = conversationId,
                senderId = userId,
                body = "پیام صوتی",
                messageType = "voice",
                attachmentPath = path,
                attachmentName = "voice.m4a",
                attachmentMime = "audio/mp4",
                attachmentSize = bytes.size.toLong(),
                expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() }
            )
        ).decodeSingle()
    }

    suspend fun createStory(context: Context, uri: Uri?, body: String, userId: String): Story {
        var path: String? = null
        var mime: String? = null
        if (uri != null) {
            mime = context.contentResolver.getType(uri)?.lowercase()
            require(mime?.startsWith("image/") == true || mime?.startsWith("video/") == true) {
                "استوری فقط می‌تواند تصویر یا ویدئو باشد."
            }
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("فایل قابل خواندن نیست.")
            }
            require(bytes.size <= 50 * 1024 * 1024) { "حداکثر حجم استوری ۵۰ مگابایت است." }
            val ext = when (mime) {
                "image/png" -> "png"; "image/webp" -> "webp"; "video/mp4" -> "mp4"; "video/webm" -> "webm"
                else -> if (mime?.startsWith("video/") == true) "mov" else "jpg"
            }
            path = "$userId/${UUID.randomUUID()}.$ext"
            client.storage.from("amz-stories").upload(path!!, bytes)
        }
        require(body.length <= 500) { "متن استوری حداکثر ۵۰۰ نویسه است." }
        require(body.isNotBlank() || path != null) { "متن یا رسانهٔ استوری را انتخاب کن." }
        return db["stories"].insert(NewStory(userId, body.trim(), path, mime)).decodeSingle()
    }

    suspend fun getStoriesFeed(currentUserId: String): List<StoryFeedItem> {
        val stories = db["stories"].select {
            filter { gt("expires_at", Instant.now().toString()) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(100)
        }.decodeList<Story>()
        val viewed = runCatching {
            db["story_views"].select {
                filter { eq("viewer_id", currentUserId) }; limit(500)
            }.decodeList<StoryViewRow>().map { it.storyId }.toSet()
        }.getOrDefault(emptySet())
        return stories.mapNotNull { story ->
            val owner = runCatching { getProfile(story.userId) }.getOrNull() ?: return@mapNotNull null
            val mediaUrl = story.mediaPath?.let { getStoryMediaUrl(it) }
            StoryFeedItem(story, owner, mediaUrl, story.id in viewed)
        }
    }

    suspend fun viewStory(storyId: String, userId: String) {
        runCatching { db["story_views"].insert(buildJsonObject {
            put("story_id", storyId); put("viewer_id", userId)
        }) }
    }

    suspend fun getStoryMediaUrl(path: String): String =
        client.storage.from("amz-stories").createSignedUrl(path, 15.minutes)

    suspend fun getAttachmentUrl(path: String): String =
        client.storage.from("amz-chat-files").createSignedUrl(path, 15.minutes)

    suspend fun blockUser(blockerId: String, blockedId: String) {
        db["user_blocks"].insert(buildJsonObject {
            put("blocker_id", blockerId); put("blocked_id", blockedId)
        })
    }

    suspend fun unblockUser(blockerId: String, blockedId: String) {
        db["user_blocks"].delete {
            filter { eq("blocker_id", blockerId); eq("blocked_id", blockedId) }
        }
    }

    suspend fun reportUser(reporterId: String, reportedUserId: String?, messageId: String?, reason: String) {
        require(reason.trim().length in 3..1000)
        db["user_reports"].insert(buildJsonObject {
            put("reporter_id", reporterId)
            if (reportedUserId != null) put("reported_user_id", reportedUserId)
            if (messageId != null) put("message_id", messageId)
            put("reason", reason.trim())
        })
    }

    suspend fun leaveConversation(conversationId: String, userId: String) {
        manageMember(conversationId, userId, "leave")
    }
}
