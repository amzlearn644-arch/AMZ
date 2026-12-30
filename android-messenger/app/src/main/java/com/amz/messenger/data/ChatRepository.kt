package com.amz.messenger.data

import android.util.Log
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.storage.UploadStatus
import io.github.jan.supabase.storage.resumable.ResumableUpload
import io.ktor.http.ContentType
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.discard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlin.time.Duration.Companion.minutes

@kotlinx.serialization.Serializable
private data class MessageIdOnly(val id: String)

@kotlinx.serialization.Serializable
private data class MessageDeletionIdOnly(@kotlinx.serialization.SerialName("message_id") val messageId: String)

private fun persianDigits(value: String): String = value.map { ch ->
    if (ch in '0'..'9') ('۰'.code + (ch.code - '0'.code)).toChar() else ch
}.joinToString("")

class ChatRepository {
    private val signedAvatarCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private val signedConversationAvatarCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private val savedMessageMutex = Mutex()
    // Signed storage URLs are viewer-authorized. Never reuse one across account switches.
    private fun viewerScopedCacheKey(path: String): String =
        "${client.auth.currentUserOrNull()?.id ?: "signed-out"}::$path"

    private fun evictConversationAvatarCache(path: String) {
        signedConversationAvatarCache.keys.removeIf { it.endsWith("::$path") }
    }
    private val client = SupabaseProvider.client
    private val db get() = client.postgrest

    suspend fun syncPhoneContacts(context: Context): List<Profile> {
        val token = client.auth.currentSessionOrNull()?.accessToken ?: error("ورود لازم است.")
        fun normalizePhone(raw: String): String? {
            var digits = buildString { raw.forEach { ch -> if (ch in '۰'..'۹') append(('0'.code + (ch.code - '۰'.code)).toChar()) else if (ch.isDigit()) append(ch) } }
            digits = when {
                digits.startsWith("0098") -> "0" + digits.drop(4)
                digits.startsWith("98") && digits.length == 12 -> "0" + digits.drop(2)
                digits.startsWith("9") && digits.length == 10 -> "0" + digits
                else -> digits
            }
            return digits.takeIf { it.matches(Regex("^09[0-9]{9}$")) }
        }
        val phones = withContext(Dispatchers.IO) {
            val result = linkedSetOf<String>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && result.size < 2000) {
                    cursor.getString(index)?.let(::normalizePhone)?.let { result.add(it) }
                }
            }
            result.toList()
        }
        if (phones.isEmpty()) return emptyList()
        val syncedProfiles = withContext(Dispatchers.IO) {
            val connection = URL("${com.amz.messenger.BuildConfig.SUPABASE_URL}/functions/v1/sync-contacts").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $token")
                val payload = JSONObject().put("phones", org.json.JSONArray(phones)).toString()
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val response = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream)
                    .bufferedReader().use { it.readText() }
                if (connection.responseCode !in 200..299) error("همگام‌سازی مخاطبین ناموفق بود.")
                val matches = JSONObject(response).optJSONArray("matches") ?: org.json.JSONArray()
                buildList {
                    for (i in 0 until matches.length()) {
                        val row = matches.getJSONObject(i)
                        add(Profile(
                            id = row.getString("id"),
                            username = row.optString("username"),
                            displayName = row.optString("display_name", "کاربر"),
                            avatarUrl = row.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }
                        ))
                    }
                }
            } finally { connection.disconnect() }
        }
        // Edge Function results carry storage object paths, not public URLs.
        return resolveAvatars(syncedProfiles)
    }

    suspend fun getProfile(userId: String): Profile {
        val profile = client.postgrest.rpc("get_profile_view", buildJsonObject {
            put("p_user_id", userId)
        }).decodeSingle<Profile>()
        val isSearchable = runCatching {
            client.postgrest.rpc("get_profile_searchability", buildJsonObject {
                put("p_user_id", userId)
            }).decodeAs<Boolean>()
        }.getOrDefault(true)
        return resolveAvatar(profile.copy(isSearchable = isSearchable))
    }

    /** Confirms the authenticated REST/RPC path used by messaging is reachable. */
    suspend fun checkMessagingBackend(userId: String) {
        client.postgrest.rpc("get_profile_view", buildJsonObject {
            put("p_user_id", userId)
        }).decodeSingle<Profile>()
    }

    suspend fun getProfilePhotos(userId: String): List<ProfilePhoto> {
        val records = db["profile_photos"].select {
            filter { eq("user_id", userId) }
        }.decodeList<ProfilePhoto>().sortedBy { it.position }
        return records.map { photo ->
            val signed = runCatching {
                client.storage.from("amz-avatars").createSignedUrl(photo.storagePath, 5.minutes)
            }.getOrNull()
            photo.copy(signedUrl = signed)
        }
    }

    suspend fun addProfilePhoto(userId: String, uri: Uri, context: Context): ProfilePhoto {
        val existing = getProfilePhotos(userId)
        require(existing.size < 6) { "حداکثر ۶ عکس پروفایل می‌توانی داشته باشی." }
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        require(mime in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) {
            "فرمت تصویر پروفایل پشتیبانی نمی‌شود."
        }
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("تصویر قابل خواندن نیست.")
        }
        require(bytes.size <= 5 * 1024 * 1024) { "حداکثر حجم هر عکس پروفایل ۵ مگابایت است." }
        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/avif" -> "avif"
            else -> "jpg"
        }
        val position = (0..5).first { slot -> existing.none { it.position == slot } }
        val path = "$userId/gallery/${UUID.randomUUID()}.$extension"
        client.storage.from("amz-avatars").upload(path, bytes)
        try {
            db["profile_photos"].insert(buildJsonObject {
                put("user_id", userId)
                put("storage_path", path)
                put("position", position)
            })
        } catch (error: Throwable) {
            runCatching { client.storage.from("amz-avatars").delete(path) }
            throw error
        }
        val saved = db["profile_photos"].select {
            filter { eq("user_id", userId); eq("storage_path", path) }
        }.decodeSingle<ProfilePhoto>()
        val signed = client.storage.from("amz-avatars").createSignedUrl(path, 5.minutes)
        return saved.copy(signedUrl = signed)
    }

    suspend fun deleteProfilePhoto(userId: String, photoId: String) {
        val photo = getProfilePhotos(userId).firstOrNull { it.id == photoId }
            ?: error("عکس پروفایل پیدا نشد.")
        client.storage.from("amz-avatars").delete(photo.storagePath)
        db["profile_photos"].delete {
            filter { eq("id", photoId); eq("user_id", userId) }
        }
    }

    private suspend fun resolveAvatar(profile: Profile): Profile {
        val stored = profile.avatarUrl?.takeIf { it.isNotBlank() } ?: return profile
        val path = when {
            "/amz-avatars/" in stored -> stored.substringAfter("/amz-avatars/").substringBefore('?')
            stored.startsWith("http://") || stored.startsWith("https://") -> return profile.copy(avatarUrl = null)
            else -> stored
        }
        val now = System.currentTimeMillis()
        val cacheKey = viewerScopedCacheKey(path)
        signedAvatarCache[cacheKey]?.takeIf { it.first > now }?.let { (_, cachedUrl) ->
            return profile.copy(avatarUrl = cachedUrl)
        }
        val signed = runCatching {
            client.storage.from("amz-avatars").createSignedUrl(path, 5.minutes)
        }.onFailure { Log.w("AMZ-Storage", "Avatar signing failed for an authorized profile", it) }
            .getOrNull()
        if (signed != null) {
            // Cache for four minutes; leave a safety margin before the 5-minute URL expires.
            signedAvatarCache[cacheKey] = (now + 4 * 60_000L) to signed
        }
        return profile.copy(avatarUrl = signed)
    }

    private suspend fun resolveAvatars(profiles: List<Profile>): List<Profile> =
        profiles.map { resolveAvatar(it) }

    suspend fun setActiveChat(conversationId: String, deviceId: String) {
        client.postgrest.rpc("set_my_active_chat", buildJsonObject {
            put("p_device_id", deviceId)
            put("p_conversation_id", conversationId)
        })
    }

    suspend fun clearActiveChat(conversationId: String, deviceId: String) {
        client.postgrest.rpc("clear_my_active_chat", buildJsonObject {
            put("p_device_id", deviceId)
            put("p_conversation_id", conversationId)
        })
    }

    suspend fun setTypingStatus(conversationId: String, userId: String, displayName: String, typing: Boolean) {
        db["chat_typing_status"].upsert(buildJsonObject {
            put("conversation_id", conversationId)
            put("user_id", userId)
            put("display_name", displayName.take(80))
            put("is_typing", typing)
            put("updated_at", Instant.now().toString())
        })
    }

    suspend fun getTypingUsers(conversationId: String, excludingUserId: String): List<ChatTypingStatus> {
        val cutoff = Instant.now().minusSeconds(8).toString()
        return db["chat_typing_status"].select(columns = Columns.raw("user_id,display_name,updated_at")) {
            filter {
                eq("conversation_id", conversationId)
                eq("is_typing", true)
                gt("updated_at", cutoff)
                neq("user_id", excludingUserId)
            }
            limit(100)
        }.decodeList<ChatTypingStatus>()
    }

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

    suspend fun deleteMainAvatar(userId: String): Profile {
        val current = db["profiles"].select(columns = Columns.raw("avatar_url")) {
            filter { eq("id", userId) }
        }.decodeSingle<ProfileAvatarPath>().avatarUrl
        db["profiles"].update({ set("avatar_url", null as String?) }) { filter { eq("id", userId) } }
        val storagePath = current?.let { stored ->
            when {
                "/amz-avatars/" in stored -> stored.substringAfter("/amz-avatars/").substringBefore('?').removePrefix("sign/").removePrefix("public/")
                else -> stored
            }
        }
        if (!storagePath.isNullOrBlank() && storagePath.startsWith("$" + "{userId}/")) {
            runCatching { client.storage.from("amz-avatars").delete(storagePath) }
        }
        storagePath?.let { signedAvatarCache.remove(it) }
        return getProfile(userId)
    }

    suspend fun updateAvatar(userId: String, uri: Uri, context: Context): String {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        require(mime in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) {
            "فرمت تصویر پروفایل پشتیبانی نمی‌شود."
        }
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
        db["profiles"].update({ set("avatar_url", path) }) { filter { eq("id", userId) } }
        return client.storage.from("amz-avatars").createSignedUrl(path, 5.minutes)
    }

    /**
     * Returns profiles already connected to the signed-in user through direct conversations.
     * RLS on profiles remains the authority: this method cannot widen profile discovery.
     */
    suspend fun getProfilesByIds(userIds: List<String>): List<Profile> {
        val ids = userIds.asSequence().filter { it.isNotBlank() }.distinct().take(200).toList()
        if (ids.isEmpty()) return emptyList()
        val rows = db["profiles"].select(
            columns = Columns.raw("id,username,display_name,avatar_url,bio,last_seen_visibility,profile_photo_visibility,typing_visibility,read_receipts_enabled,public_key")
        ) {
            filter { isIn("id", ids) }
            limit(ids.size.toLong())
        }.decodeList<Profile>()
        return resolveAvatars(rows)
    }

    suspend fun searchUsers(query: String, pageSize: Int = 30): List<Profile> {
        val clean = query.trim().removePrefix("@")
        if (clean.length < 3) return emptyList()
        return resolveAvatars(
            client.postgrest.rpc("search_profiles_normalized", buildJsonObject {
                put("p_query", clean)
                put("p_limit", pageSize.coerceIn(1, 50))
            }).decodeList<Profile>()
        )
    }

    suspend fun searchAllMessages(query: String, userId: String, pageSize: Int = 50): List<ChatMessage> {
        val clean = query.trim()
        if (clean.length < 2 || userId.isBlank()) return emptyList()
        val rows = db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
            filter { ilike("body", "%$clean%") }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(pageSize.coerceIn(1, 100).toLong())
        }.decodeList<ChatMessage>()
        if (rows.isEmpty()) return emptyList()
        val hiddenIds = db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
            filter { eq("user_id", userId); isIn("message_id", rows.map { it.id }) }
            limit(rows.size.toLong())
        }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
        return rows.filterNot { it.id in hiddenIds || it.deletedAt != null }
    }

    suspend fun searchPublicChannels(query: String, pageSize: Int = 30): List<Conversation> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return client.postgrest.rpc("search_public_channels_for_preview", buildJsonObject {
            put("p_query", clean)
            put("p_limit", pageSize.coerceIn(1, 50))
        }).decodeList<Conversation>()
    }

    suspend fun searchPublicGroups(query: String, pageSize: Int = 30): List<Conversation> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return client.postgrest.rpc("search_public_groups_for_preview", buildJsonObject {
            put("p_query", clean)
            put("p_limit", pageSize.coerceIn(1, 50))
        }).decodeList<Conversation>()
    }

    suspend fun getConversations(userId: String, includeArchived: Boolean = false): List<ConversationItem> {
        // Fetch related rows in batches instead of issuing 4-5 sequential requests per chat.
        val memberships = db["conversation_members"].select(columns = Columns.raw("conversation_id,user_id,role,joined_at,last_read_at,is_archived,is_muted,joined_via_invite,admin_permissions")) {
            filter { eq("user_id", userId) }
        }.decodeList<MemberRow>().filter { includeArchived || !it.isArchived }
        if (memberships.isEmpty()) return emptyList()

        val conversationIds = memberships.map { it.conversationId }.distinct()
        val conversations = db["conversations"].select(columns = Columns.raw("id,title,is_group,created_by,created_at,updated_at,conversation_type,description,is_public,invite_code,invite_expires_at,slow_mode_seconds,is_verified,requires_invite_approval,avatar_path")) {
            filter { isIn("id", conversationIds) }
        }.decodeList<Conversation>().associateBy { it.id }
        val validIds = conversationIds.filter { it in conversations }
        if (validIds.isEmpty()) return emptyList()

        val allMembers = db["conversation_members"].select(columns = Columns.raw("conversation_id,user_id,role,joined_at,last_read_at,is_archived,is_muted,joined_via_invite,admin_permissions")) {
            filter { isIn("conversation_id", validIds) }
        }.decodeList<MemberRow>().groupBy { it.conversationId }
        val peerIds = allMembers.values.flatten().asSequence()
            .filter { it.userId != userId }.map { it.userId }.distinct().toList()
        val profiles = if (peerIds.isEmpty()) emptyMap() else resolveAvatars(
            db["profiles"].select(columns = Columns.raw("id,username,display_name,avatar_url,bio,last_seen_visibility,profile_photo_visibility,typing_visibility,read_receipts_enabled,public_key")) {
                filter { isIn("id", peerIds) }
            }.decodeList<Profile>()
        ).associateBy { it.id }

        // A bounded shared message window supplies last-message previews and unread badges.
        val deletedForMe = runCatching {
            db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
                filter { eq("user_id", userId) }
                limit(2000)
            }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
        }.getOrDefault(emptySet())

        val recentMessages = db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
            filter { isIn("conversation_id", validIds) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(3000)
        }.decodeList<ChatMessage>()
            .filterNot { it.id in deletedForMe }
            .groupBy { it.conversationId }

        val latestOwnMessageIds = recentMessages.values.mapNotNull { rows ->
            rows.firstOrNull()?.takeIf { it.senderId == userId }?.id
        }
        val messageStatuses = runCatching {
            getMessageStatuses(latestOwnMessageIds)
        }.getOrDefault(emptyMap())

        val items = memberships.mapNotNull { member ->
            val conversation = conversations[member.conversationId] ?: return@mapNotNull null
            val members = allMembers[conversation.id].orEmpty()
            val peer = members.firstOrNull { it.userId != userId }
            val profile = peer?.let { profiles[it.userId] }
            val title = when (conversation.conversationType) {
                "direct" -> profile?.displayName ?: profile?.username?.let { "\u2066@$it\u2069" } ?: "گفتگوی خصوصی"
                "channel" -> conversation.title ?: "کانال"
                else -> conversation.title ?: "گروه"
            }
            val messages = recentMessages[conversation.id].orEmpty()
            val lastMessage = messages.firstOrNull()
            val unread = messages.count { message ->
                message.senderId != userId &&
                    (member.lastReadAt == null || message.createdAt > member.lastReadAt)
            }
            val subtitle = when (conversation.conversationType) {
                "channel" -> "کانال عمومی"
                "group" -> "گروه • ${persianDigits(members.size.toString())} عضو"
                else -> "گفتگوی خصوصی"
            }
            ConversationItem(
                conversation = conversation,
                title = title,
                subtitle = subtitle,
                avatarUrl = if (conversation.conversationType == "direct") {
                    profile?.takeIf {
                        it.profilePhotoVisibility == "everyone" ||
                            (it.profilePhotoVisibility == "contacts" && conversation.conversationType == "direct")
                    }?.avatarUrl
                } else resolveConversationAvatar(conversation.avatarPath),
                lastMessage = lastMessage,
                lastMessageStatus = lastMessage?.let { messageStatuses[it.id] }
                    ?: MessageDeliveryStatus.SENT,
                unreadCount = unread,
                archived = member.isArchived,
                muted = member.isMuted,
                myRole = member.role,
                peerId = peer?.userId,
                myAdminPermissions = member.adminPermissions
            )
        }
        return items.sortedWith(compareByDescending<ConversationItem> { it.lastMessage?.createdAt ?: it.conversation.createdAt })
    }

    suspend fun getMessages(conversationId: String, userId: String, pageSize: Int = 200): List<ChatMessage> {
        val requested = pageSize.coerceIn(1, 500)
        val batchSize = requested.coerceAtLeast(100)
        val visible = mutableListOf<ChatMessage>()
        var offset = 0L
        while (visible.size < requested) {
            val rows = db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
                filter { eq("conversation_id", conversationId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                order("id", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                range(offset..(offset + batchSize - 1L))
            }.decodeList<ChatMessage>()
            if (rows.isEmpty()) break
            val hiddenIds = db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
                filter { eq("user_id", userId); isIn("message_id", rows.map { it.id }) }
                limit(rows.size.toLong())
            }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
            visible += rows.filterNot { it.id in hiddenIds || it.deletedAt != null }
            if (rows.size < batchSize) break
            offset += batchSize
        }
        // Keep paging based on visible messages, not hidden rows, so a run of
        // messages deleted only for this account cannot hide older chat history.
        return visible.take(requested).asReversed()
    }

    suspend fun getOlderMessages(
        conversationId: String,
        userId: String,
        beforeCreatedAt: String,
        pageSize: Int = 50
    ): List<ChatMessage> {
        val requested = pageSize.coerceIn(1, 100)
        val batchSize = requested.coerceAtLeast(100)
        val visible = mutableListOf<ChatMessage>()
        var offset = 0L
        while (visible.size < requested) {
            val rows = db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
                filter { eq("conversation_id", conversationId); lt("created_at", beforeCreatedAt) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                order("id", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                range(offset..(offset + batchSize - 1L))
            }.decodeList<ChatMessage>()
            if (rows.isEmpty()) break
            val hiddenIds = db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
                filter { eq("user_id", userId); isIn("message_id", rows.map { it.id }) }
                limit(rows.size.toLong())
            }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
            visible += rows.filterNot { it.id in hiddenIds || it.deletedAt != null }
            if (rows.size < batchSize) break
            offset += batchSize
        }
        return visible.take(requested).asReversed()
    }

    suspend fun getExistingMessageIds(messageIds: List<String>, userId: String): Set<String> {
        val ids = messageIds.distinct()
        if (ids.isEmpty()) return emptySet()
        val existing = ids.chunked(200).flatMap { batch ->
            db["messages"].select(columns = Columns.raw("id")) {
                filter { isIn("id", batch) }
                limit(batch.size.toLong())
            }.decodeList<MessageIdOnly>()
        }.map { it.id }.toSet()
        if (existing.isEmpty()) return emptySet()
        val hidden = db["message_deletions"].select(columns = Columns.raw("message_id")) {
            filter { eq("user_id", userId); isIn("message_id", existing.toList()) }
            limit(existing.size.toLong())
        }.decodeList<MessageDeletionIdOnly>().map { it.messageId }.toSet()
        return existing - hidden
    }

    suspend fun getMessagesByIds(messageIds: List<String>, userId: String? = null): Map<String, ChatMessage> {
        if (messageIds.isEmpty()) return emptyMap()
        val rows = messageIds.distinct().chunked(200).flatMap { batch ->
            db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
                filter { isIn("id", batch) }
                limit(batch.size.toLong())
            }.decodeList<ChatMessage>()
        }
        val visibleRows = if (userId.isNullOrBlank() || rows.isEmpty()) rows else {
            val hiddenIds = db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
                filter { eq("user_id", userId); isIn("message_id", rows.map { it.id }) }
                limit(rows.size.toLong())
            }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
            rows.filterNot { it.id in hiddenIds || it.deletedAt != null }
        }
        return visibleRows.associateBy { it.id }
    }

    suspend fun getPinnedMessages(conversationId: String): List<ChatMessage> =
        db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
            filter { eq("conversation_id", conversationId); eq("is_pinned", true) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(30)
        }.decodeList()

    private suspend fun resolveConversationAvatar(path: String?): String? {
        val clean = path?.takeIf { it.isNotBlank() } ?: return null
        val now = System.currentTimeMillis()
        val cacheKey = viewerScopedCacheKey(clean)
        signedConversationAvatarCache[cacheKey]?.takeIf { it.first > now }?.let { return it.second }
        val signed = runCatching {
            client.storage.from("amz-conversation-avatars").createSignedUrl(clean, 5.minutes)
        }.onFailure { Log.w("AMZ-Storage", "Group avatar signing failed", it) }.getOrNull()
        if (signed != null) signedConversationAvatarCache[cacheKey] = (now + 4 * 60_000L) to signed
        return signed
    }

    suspend fun updateConversationAvatar(conversationId: String, userId: String, uri: Uri, context: Context): String {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        require(mime in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) { "فرمت تصویر گروه پشتیبانی نمی‌شود." }
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تصویر قابل خواندن نیست.")
        }
        require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "تصویر گروه باید حداکثر ۵ مگابایت باشد." }
        val oldPath = db["conversations"].select(columns = Columns.raw("avatar_path")) {
            filter { eq("id", conversationId) }
        }.decodeSingle<ConversationAvatarPath>().avatarPath
        val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; "image/avif" -> "avif"; else -> "jpg" }
        val path = "${conversationId}/${userId}/${UUID.randomUUID()}.$ext"
        client.storage.from("amz-conversation-avatars").upload(path, bytes)
        try {
            db["conversations"].update({ set("avatar_path", path) }) { filter { eq("id", conversationId) } }
        } catch (error: Throwable) {
            runCatching { client.storage.from("amz-conversation-avatars").delete(path) }
            throw error
        }
        oldPath?.takeIf { it != path }?.let { runCatching { client.storage.from("amz-conversation-avatars").delete(it) } }
        oldPath?.let(::evictConversationAvatarCache)
        return resolveConversationAvatar(path) ?: error("تصویر گروه بارگذاری شد اما لینک نمایش ساخته نشد.")
    }

    suspend fun deleteConversationAvatar(conversationId: String) {
        val oldPath = db["conversations"].select(columns = Columns.raw("avatar_path")) {
            filter { eq("id", conversationId) }
        }.decodeSingle<ConversationAvatarPath>().avatarPath
        db["conversations"].update({ set("avatar_path", null as String?) }) { filter { eq("id", conversationId) } }
        if (!oldPath.isNullOrBlank()) {
            client.storage.from("amz-conversation-avatars").delete(oldPath)
            evictConversationAvatarCache(oldPath)
        }
    }

    suspend fun transferConversationOwnership(conversationId: String, newOwnerId: String) {
        client.postgrest.rpc("transfer_conversation_ownership", buildJsonObject {
            put("p_conversation_id", conversationId); put("p_new_owner_id", newOwnerId)
        })
    }

    suspend fun getDirectBlockState(peerId: String): Int =
        client.postgrest.rpc("get_direct_block_state", buildJsonObject { put("p_peer_id", peerId) }).decodeAs<Int>()

    suspend fun clearConversationHistoryForMe(conversationId: String): Int =
        client.postgrest.rpc("clear_conversation_history_for_me", buildJsonObject { put("p_conversation_id", conversationId) }).decodeAs<Int>()

    suspend fun clearDirectHistoryForEveryone(conversationId: String): Int =
        client.postgrest.rpc("clear_direct_history_for_everyone", buildJsonObject { put("p_conversation_id", conversationId) }).decodeAs<Int>()

    suspend fun deleteDirectChatForMe(conversationId: String) {
        try {
            client.postgrest.rpc("delete_direct_chat_for_me", buildJsonObject { put("p_conversation_id", conversationId) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val userId = client.auth.currentUserOrNull()?.id
            val stillMember = userId?.let { uid ->
                runCatching {
                    db["conversation_members"].select(columns = Columns.raw("user_id")) {
                        filter { eq("conversation_id", conversationId); eq("user_id", uid) }
                        limit(1)
                    }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
                }.getOrNull()
            }
            if (stillMember != false) throw failure
        }
    }

    suspend fun deleteDirectChatForEveryone(conversationId: String) {
        try {
            client.postgrest.rpc("delete_direct_chat_for_everyone", buildJsonObject { put("p_conversation_id", conversationId) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val stillExists = runCatching {
                db["conversations"].select(columns = Columns.raw("id")) {
                    filter { eq("id", conversationId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            }.getOrNull()
            if (stillExists != false) throw failure
        }
    }

    suspend fun deleteGroupChannelForEveryone(conversationId: String) {
        try {
            val deleted = client.postgrest.rpc(
                "delete_group_channel_for_everyone",
                buildJsonObject { put("p_conversation_id", conversationId) }
            ).decodeAs<Boolean>()
            if (deleted) return
            val stillExists = db["conversations"].select(columns = Columns.raw("id")) {
                filter { eq("id", conversationId) }
                limit(1)
            }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            check(!stillExists) { "گروه یا کانال پیدا نشد یا اجازهٔ حذف آن را نداری." }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val stillExists = runCatching {
                db["conversations"].select(columns = Columns.raw("id")) {
                    filter { eq("id", conversationId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            }.getOrNull()
            if (stillExists != false) throw failure
        }
    }

    suspend fun createDirect(peerId: String): String {
        val params = buildJsonObject {
            putJsonArray("p_member_ids") { add(peerId) }
            put("p_is_group", false)
        }
        return client.postgrest.rpc("create_conversation", params).decodeAs<String>()
    }

    suspend fun createGroup(title: String, memberIds: List<String>, isPublic: Boolean = false): String {
        val ids = memberIds.distinct().take(99)
        val params = buildJsonObject {
            put("p_title", title.trim())
            putJsonArray("p_member_ids") { ids.forEach { add(it) } }
            put("p_is_public", isPublic)
        }
        return client.postgrest.rpc("create_group_with_visibility", params).decodeAs<String>()
    }

    suspend fun setGroupVisibility(conversationId: String, isPublic: Boolean) {
        client.postgrest.rpc("set_group_visibility", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_is_public", isPublic)
        })
    }

    suspend fun joinPublicGroup(conversationId: String): Boolean =
        client.postgrest.rpc("join_public_group", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeAs<Boolean>()

    suspend fun createChannel(title: String, description: String): String {
        val params = buildJsonObject {
            put("p_title", title.trim())
            put("p_description", description.trim())
            put("p_is_public", true)
        }
        return client.postgrest.rpc("create_channel", params).decodeAs<String>()
    }

    suspend fun joinPublicChannel(conversationId: String) {
        val joined = client.postgrest.rpc(
            "join_public_channel",
            buildJsonObject { put("p_conversation_id", conversationId) }
        ).decodeAs<Boolean>()
        check(joined) { "عضویت در کانال تأیید نشد." }
    }

    suspend fun requestJoinByInvite(code: String): String? =
        client.postgrest.rpc("request_conversation_join", buildJsonObject {
            put("p_invite_code", code.trim().substringAfterLast('/'))
        }).decodeAs<String?>()

    suspend fun getConversationAnalytics(conversationId: String): ConversationAnalytics =
        client.postgrest.rpc("get_conversation_analytics", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeAs()

    suspend fun getPendingJoinRequests(conversationId: String): List<ConversationJoinRequest> =
        client.postgrest.rpc("get_pending_join_requests", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeList()

    suspend fun reviewJoinRequest(requestId: String, approve: Boolean): Boolean =
        client.postgrest.rpc("review_conversation_join_request", buildJsonObject {
            put("p_request_id", requestId)
            put("p_approve", approve)
        }).decodeAs<Boolean>()

    suspend fun getProfilesByIds(userIds: List<String>): List<Profile> {
        if (userIds.isEmpty()) return emptyList()
        return resolveAvatars(db["profiles"].select(columns = Columns.raw("id,username,display_name,avatar_url,bio,last_seen_visibility,profile_photo_visibility,typing_visibility,read_receipts_enabled,public_key")) {
            filter { isIn("id", userIds.distinct()) }
            limit(userIds.size.toLong())
        }.decodeList<Profile>())
    }

    suspend fun setInviteApproval(conversationId: String, enabled: Boolean) {
        client.postgrest.rpc("set_conversation_invite_approval", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_enabled", enabled)
        })
    }

    suspend fun createInvite(conversationId: String, expiresInHours: Int = 168, maxUses: Int? = null): String {
        val params = buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_expires_in_hours", expiresInHours.coerceIn(1, 8760))
            if (maxUses != null) put("p_max_uses", maxUses.coerceIn(1, 10000))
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

    suspend fun getMembers(conversationId: String): List<Pair<Profile, MemberRow>> {
        val members = db["conversation_members"].select(columns = Columns.raw("conversation_id,user_id,role,joined_at,last_read_at,is_archived,is_muted,joined_via_invite,admin_permissions")) {
            filter { eq("conversation_id", conversationId) }
        }.decodeList<MemberRow>()
        if (members.isEmpty()) return emptyList()

        // One profile query for the whole group; avoid N+1 network requests on large groups.
        val userIds = members.map { it.userId }.distinct()
        val profilesById = db["profiles"].select(columns = Columns.raw("id,username,display_name,avatar_url,bio,last_seen_visibility,profile_photo_visibility,typing_visibility,read_receipts_enabled,public_key")) {
            filter { isIn("id", userIds) }
            limit(userIds.size.toLong())
        }.decodeList<Profile>().associateBy { it.id }

        return members.mapNotNull { member ->
            profilesById[member.userId]?.let { profile -> profile to member }
        }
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

    suspend fun sendSticker(conversationId: String, senderId: String, sticker: String, topicId: String? = null) {
        require(sticker.length in 1..16)
        db["messages"].insert(NewMessage(
            conversationId = conversationId,
            senderId = senderId,
            body = sticker,
            messageType = "sticker",
            topicId = topicId
        ))
    }

    suspend fun sendText(
        conversationId: String,
        senderId: String,
        body: String,
        replyTo: String? = null,
        forwardedFrom: String? = null,
        ttlSeconds: Long? = null,
        clientMessageId: String = UUID.randomUUID().toString(),
        silent: Boolean = false,
        topicId: String? = null
    ) {
        require(body.trim().isNotEmpty()) { "متن پیام خالی است." }
        require(body.length <= 10000) { "حداکثر طول پیام ۱۰ هزار نویسه است." }
        val expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() }
        var inserted = false
        runCatching {
            db["messages"].insert(
                NewMessage(id = clientMessageId, conversationId = conversationId, senderId = senderId, body = body.trim(), replyTo = replyTo, forwardedFrom = forwardedFrom, expiresAt = expiresAt, isSilent = silent, topicId = topicId)
            )
            inserted = true
        }.onFailure { insertError ->
            val alreadyStored = runCatching {
                db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) { filter { eq("id", clientMessageId); eq("sender_id", senderId) } }
                    .decodeList<ChatMessage>().isNotEmpty()
            }.getOrDefault(false)
            if (!alreadyStored) throw insertError
        }
        // Persist push dispatch in WorkManager so leaving the Activity or process
        // recreation cannot silently discard the notification request. Only a newly
        // inserted message is enqueued; idempotent retries do not create duplicates.
        if (inserted) {
            runCatching {
                PushNotificationWorker.enqueue(SupabaseProvider.applicationContext(), clientMessageId)
            }.onFailure { enqueueError ->
                // Keep the successful message send independent from push scheduling.
                // This fallback preserves best-effort delivery if WorkManager cannot initialize.
                Log.w("Rozhinagram-Push", "Could not enqueue durable push work; trying immediate delivery.", enqueueError)
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { dispatchPushNotification(clientMessageId) }
                        .onFailure { Log.w("Rozhinagram-Push", "Immediate push dispatch failed; message remains sent.", it) }
                }
            }
        }

    }

    suspend fun cleanupExpiredMedia() {
        val token = client.auth.currentSessionOrNull()?.accessToken ?: return
        withContext(Dispatchers.IO) {
            val connection = URL("${com.amz.messenger.BuildConfig.SUPABASE_URL}/functions/v1/cleanup-expired-media").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                connection.responseCode
            } finally { connection.disconnect() }
        }
    }

    suspend fun dispatchPushNotification(messageId: String) {
        val token = client.auth.currentSessionOrNull()?.accessToken ?: return
        withContext(Dispatchers.IO) {
            val connection = URL("${com.amz.messenger.BuildConfig.SUPABASE_URL}/functions/v1/notify-message").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", com.amz.messenger.BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.outputStream.use { it.write(JSONObject().put("message_id", messageId).toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val response = (if (status >= 400) connection.errorStream else connection.inputStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw java.io.IOException("Push dispatch failed (HTTP $status): ${response.take(240)}")
                }
                // The Edge Function reports provider-level failures in a 200 response.
                // Treat those as retryable so WorkManager does not mark a failed Pushy
                // delivery as completed merely because the HTTP request itself succeeded.
                val failedGroups = runCatching { JSONObject(response).optInt("failed_groups", 0) }
                    .getOrDefault(0)
                if (failedGroups > 0) {
                    throw java.io.IOException("Pushy rejected $failedGroups notification group(s)")
                }
            } finally { connection.disconnect() }
        }
    }

    suspend fun scheduleText(
        conversationId: String,
        body: String,
        sendAt: String,
        replyTo: String? = null,
        expiresInSeconds: Long? = null,
        scheduledId: String = UUID.randomUUID().toString()
    ): String {
        require(body.trim().isNotEmpty() && body.length <= 10000)
        return client.postgrest.rpc("schedule_message", buildJsonObject {
            put("p_id", scheduledId)
            put("p_conversation_id", conversationId)
            put("p_body", body.trim())
            put("p_send_at", sendAt)
            if (replyTo != null) put("p_reply_to", replyTo)
            if (expiresInSeconds != null) put("p_expires_in_seconds", expiresInSeconds)
        }).decodeAs<String>()
    }

    suspend fun getCustomFolders(userId: String): List<CustomChatFolder> =
        db["user_chat_folders"].select(columns = Columns.raw("id,user_id,name,icon,conversation_types,include_muted,sort_order")) {
            filter { eq("user_id", userId) }
            order("sort_order", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(30)
        }.decodeList()

    suspend fun createCustomFolder(userId: String, name: String, types: List<String>, includeMuted: Boolean) {
        require(name.trim().length in 1..32)
        require(types.isNotEmpty() && types.all { it in setOf("direct", "group", "channel") })
        db["user_chat_folders"].insert(buildJsonObject {
            put("user_id", userId)
            put("name", name.trim())
            putJsonArray("conversation_types") { types.distinct().forEach { add(JsonPrimitive(it)) } }
            put("include_muted", includeMuted)
        })
    }

    suspend fun deleteCustomFolder(userId: String, folderId: String) {
        db["user_chat_folders"].delete { filter { eq("user_id", userId); eq("id", folderId) } }
    }

    suspend fun getNotificationPreferences(userId: String): NotificationPreferences =
        db["push_notification_preferences"].select(columns = Columns.raw("user_id,messages_enabled,groups_enabled,channels_enabled,stories_enabled,preview_enabled")) { filter { eq("user_id", userId) } }
            .decodeList<NotificationPreferences>().firstOrNull() ?: NotificationPreferences(userId)

    suspend fun saveNotificationPreferences(preferences: NotificationPreferences) {
        db["push_notification_preferences"].upsert(preferences)
    }

    suspend fun getMyDevices(): List<DeviceRegistration> {
        // A device can have multiple active registration rows after reinstall/re-login.
        // Show one row per physical app device, keeping its most recently active record.
        return client.postgrest.rpc("list_my_devices")
            .decodeList<DeviceRegistration>()
            .groupBy { it.deviceId.trim() }
            .values
            .mapNotNull { registrations ->
                registrations.maxByOrNull { it.lastActiveAt }
            }
            .sortedByDescending { it.lastActiveAt }
    }

    suspend fun revokeDevice(deviceId: String, currentDeviceId: String): Boolean {
        require(deviceId != currentDeviceId) { "Cannot revoke the current device." }
        try {
            val revoked = client.postgrest.rpc("revoke_my_device", buildJsonObject {
                put("p_device_id", deviceId)
                put("p_current_device_id", currentDeviceId)
            }).decodeAs<Boolean>()
            return revoked || getMyDevices().none { it.deviceId == deviceId }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val stillActive = runCatching { getMyDevices().any { it.deviceId == deviceId } }.getOrNull()
            if (stillActive == false) return true
            throw failure
        }
    }

    suspend fun isCurrentDeviceAllowed(deviceId: String): Boolean =
        client.postgrest.rpc("check_current_device", buildJsonObject {
            put("p_device_id", deviceId)
        }).decodeAs<Boolean>()

    suspend fun setConversationAdminRole(conversationId: String, userId: String, role: String, permissions: Map<String, Boolean>) {
        client.postgrest.rpc("set_conversation_admin_role", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_user_id", userId)
            put("p_role", role)
            put("p_permissions", buildJsonObject { permissions.forEach { (key, value) -> put(key, value) } })
        })
    }

    suspend fun getConversationTopics(conversationId: String): List<ConversationTopic> =
        db["conversation_topics"].select(columns = Columns.raw("id,conversation_id,name,description,icon_emoji,created_by,created_at,is_closed,poll_type,correct_option_id,explanation,hide_results_until_vote")) {
            filter { eq("conversation_id", conversationId) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(100)
        }.decodeList()

    suspend fun createConversationTopic(conversationId: String, name: String, description: String, emoji: String = "💬"): String =
        client.postgrest.rpc("create_conversation_topic", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_name", name.trim())
            put("p_description", description.trim())
            put("p_icon_emoji", emoji)
        }).decodeAs<String>()

    suspend fun setConversationTopicClosed(topicId: String, closed: Boolean) {
        client.postgrest.rpc("set_topic_closed", buildJsonObject {
            put("p_topic_id", topicId)
            put("p_closed", closed)
        })
    }

    suspend fun scheduleWhenOnline(conversationId: String, body: String, replyTo: String? = null, expiresInSeconds: Long? = null, scheduledId: String = UUID.randomUUID().toString()): String =
        client.postgrest.rpc("schedule_message_when_online", buildJsonObject {
            put("p_id", scheduledId)
            put("p_conversation_id", conversationId)
            put("p_body", body.trim())
            if (replyTo != null) put("p_reply_to", replyTo)
            if (expiresInSeconds != null) put("p_expires_in_seconds", expiresInSeconds)
        }).decodeAs<String>()

    suspend fun getScheduledMessages(conversationId: String): List<ScheduledMessage> =
        db["scheduled_messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,send_at,created_at,send_when_online,sent_at,cancelled_at")) {
            filter {
                eq("conversation_id", conversationId)
                gt("send_at", Instant.now().toString())
            }
            order("send_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(100)
        }.decodeList<ScheduledMessage>().filter { it.sentAt == null && it.cancelledAt == null }

    suspend fun cancelScheduledMessage(id: String): Boolean =
        client.postgrest.rpc("cancel_scheduled_message", buildJsonObject {
            put("p_id", id)
        }).decodeAs<Boolean>()

    suspend fun createMessagePoll(
        conversationId: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        topicId: String? = null
    ): String {
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        require(question.trim().length in 3..300) { "پرسش نظرسنجی باید بین ۳ تا ۳۰۰ نویسه باشد." }
        require(cleanOptions.size in 2..10) { "نظرسنجی باید بین ۲ تا ۱۰ گزینه داشته باشد." }
        require(cleanOptions.map { it.lowercase() }.distinct().size == cleanOptions.size) { "گزینه‌های تکراری مجاز نیستند." }
        require(cleanOptions.all { it.length <= 100 }) { "هر گزینه حداکثر ۱۰۰ نویسه می‌تواند باشد." }
        val inTopic = !topicId.isNullOrBlank()
        return client.postgrest.rpc(
            if (inTopic) "create_message_poll_in_topic" else "create_message_poll",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                put("p_question", question.trim())
                put("p_allow_multiple", allowMultiple)
                put("p_options", buildJsonArray { cleanOptions.forEach { add(JsonPrimitive(it)) } })
                if (inTopic) put("p_topic_id", topicId!!)
            }
        ).decodeAs<String>()
    }

    suspend fun createMessageQuiz(
        conversationId: String,
        question: String,
        options: List<String>,
        correctPosition: Int,
        explanation: String,
        topicId: String? = null
    ): String {
        val clean = options.map { it.trim() }
        require(question.trim().length in 3..300 && clean.size in 2..10 && clean.all { it.isNotBlank() && it.length <= 100 })
        require(correctPosition in 1..clean.size)
        val inTopic = !topicId.isNullOrBlank()
        return client.postgrest.rpc(
            if (inTopic) "create_message_quiz_in_topic" else "create_message_quiz",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                put("p_question", question.trim())
                put("p_options", buildJsonArray { clean.forEach { add(JsonPrimitive(it)) } })
                put("p_correct_option_position", correctPosition)
                put("p_explanation", explanation.take(500))
                if (inTopic) put("p_topic_id", topicId!!)
            }
        ).decodeAs<String>()
    }

    suspend fun getPollState(messageId: String, userId: String): PollUiState? {
        val rows = client.postgrest.rpc("get_message_poll_state", buildJsonObject {
            put("p_message_id", messageId)
        }).decodeList<PollStateRow>()
        val first = rows.firstOrNull() ?: return null
        return PollUiState(
            allowMultiple = first.allowMultiple,
            isClosed = first.isClosed,
            options = rows.map { PollOptionSummary(it.optionId, it.optionText, it.voteCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) },
            myOptionIds = rows.filter { it.myVote }.map { it.optionId }.toSet(),
            pollType = first.pollType,
            correctOptionId = first.correctOptionId,
            explanation = first.explanation,
            hideResultsUntilVote = first.hideResultsUntilVote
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
        db["message_edit_history"].select(columns = Columns.raw("message_id,editor_id,old_body,new_body,edited_at")) {
            filter { eq("message_id", messageId) }
            order("edited_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(30)
        }.decodeList()

    suspend fun deleteMessageForEveryone(messageId: String) {
        try {
            val deleted = client.postgrest.rpc(
                "delete_message_for_everyone",
                buildJsonObject { put("p_message_id", messageId) }
            ).decodeAs<Boolean>()
            if (deleted) return
            val stillExists = db["messages"].select(columns = Columns.raw("id")) {
                filter { eq("id", messageId) }
                limit(1)
            }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            check(!stillExists) { "پیام پیدا نشد یا اجازهٔ حذف برای همه را نداری." }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val stillExists = runCatching {
                db["messages"].select(columns = Columns.raw("id")) {
                    filter { eq("id", messageId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            }.getOrNull()
            if (stillExists != false) throw failure
        }
    }

    suspend fun deleteMessageForMe(messageId: String) {
        try {
            client.postgrest.rpc("delete_message_for_me", buildJsonObject { put("p_message_id", messageId) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val userId = client.auth.currentUserOrNull()?.id
            val deletionExists = userId?.let { uid ->
                runCatching {
                    db["message_deletions"].select(columns = Columns.raw("message_id,user_id")) {
                        filter { eq("message_id", messageId); eq("user_id", uid) }
                        limit(1)
                    }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
                }.getOrNull()
            }
            if (deletionExists != true) throw failure
        }
    }

    suspend fun forwardMessage(message: ChatMessage, targetConversationId: String, senderId: String) {
        db["messages"].insert(NewMessage(
            conversationId = targetConversationId, senderId = senderId,
            body = message.body, messageType = message.messageType,
            attachmentPath = message.attachmentPath, attachmentName = message.attachmentName,
            attachmentMime = message.attachmentMime, attachmentSize = message.attachmentSize,
            forwardedFrom = message.id
        ))
    }

    suspend fun pinMessage(messageId: String, pinned: Boolean) {
        try {
            client.postgrest.rpc("toggle_message_pin", buildJsonObject {
                put("p_message_id", messageId); put("p_pinned", pinned)
            })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val matches = runCatching {
                db["messages"].select(columns = Columns.raw("id,is_pinned")) {
                    filter { eq("id", messageId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().firstOrNull()
                    ?.get("is_pinned")?.toString() == pinned.toString()
            }.getOrNull()
            if (matches != true) throw failure
        }
    }

    suspend fun saveMessage(userId: String, messageId: String) = savedMessageMutex.withLock {
        val alreadySaved = db["saved_messages"].select(columns = Columns.raw("user_id,message_id,saved_at")) {
            filter { eq("user_id", userId); eq("message_id", messageId) }
            limit(1)
        }.decodeList<SavedMessageRow>().isNotEmpty()
        if (alreadySaved) return@withLock
        try {
            db["saved_messages"].insert(buildJsonObject {
                put("user_id", userId); put("message_id", messageId)
            })
        } catch (failure: Throwable) {
            val nowSaved = runCatching {
                db["saved_messages"].select(columns = Columns.raw("user_id,message_id,saved_at")) {
                    filter { eq("user_id", userId); eq("message_id", messageId) }
                    limit(1)
                }.decodeList<SavedMessageRow>().isNotEmpty()
            }.getOrDefault(false)
            if (!nowSaved) throw failure
        }
    }

    suspend fun getSavedMessages(userId: String): List<ChatMessage> {
        // The RPC scopes results to auth.uid() on the server and returns the
        // saved message rows in one request instead of silently swallowing
        // per-message RLS failures in a mapNotNull loop.
        require(userId.isNotBlank()) { "شناسه حساب معتبر نیست." }
        return client.postgrest.rpc("get_my_saved_messages").decodeList<ChatMessage>()
    }

    suspend fun deleteSavedMessage(userId: String, messageId: String) {
        require(userId.isNotBlank() && messageId.isNotBlank()) { "شناسه پیام معتبر نیست." }
        db["saved_messages"].delete {
            filter { eq("user_id", userId); eq("message_id", messageId) }
        }
    }

    suspend fun deleteAllSavedMessages(userId: String) {
        require(userId.isNotBlank()) { "شناسه حساب معتبر نیست." }
        db["saved_messages"].delete { filter { eq("user_id", userId) } }
    }

    suspend fun toggleReaction(messageId: String, userId: String, emoji: String) {
        val existing = runCatching {
            db["message_reactions"].select(columns = Columns.raw("message_id,user_id,emoji,created_at")) {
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
        val rows = db["message_reactions"].select(columns = Columns.raw("message_id,user_id,emoji,created_at")) {
            filter { eq("message_id", messageId) }; limit(200)
        }.decodeList<MessageReactionRow>()
        return rows.groupBy { it.emoji }.map { (emoji, items) ->
            ReactionSummary(emoji, items.size, items.any { it.userId == userId })
        }.sortedByDescending { it.count }
    }

    suspend fun getReactionsForMessages(messageIds: List<String>, userId: String): Map<String, List<ReactionSummary>> {
        if (messageIds.isEmpty()) return emptyMap()
        val rows = db["message_reactions"].select(columns = Columns.raw("message_id,user_id,emoji,created_at")) {
            filter { isIn("message_id", messageIds) }
            limit(2000)
        }.decodeList<MessageReactionRow>()
        return rows.groupBy { it.messageId }.mapValues { (_, messageRows) ->
            messageRows.groupBy { it.emoji }.map { (emoji, reactions) ->
                ReactionSummary(emoji, reactions.size, reactions.any { it.userId == userId })
            }.sortedByDescending { it.count }
        }
    }

    suspend fun markRead(conversationId: String, userId: String) {
        // The server checks conversation membership and the account's receipt
        // preference, advances last_read_at and upserts receipts for every
        // incoming message in the conversation.
        client.postgrest.rpc("mark_conversation_read", buildJsonObject {
            put("p_conversation_id", conversationId)
        })
    }

    /**
     * A device acknowledges delivery as soon as the conversation's messages are
     * fetched. This is separate from markRead so read receipts can be disabled
     * without losing the grey double-check delivery state.
     */
    suspend fun markDelivered(messageIds: List<String>) {
        val ids = messageIds.distinct().take(100)
        if (ids.isEmpty()) return
        client.postgrest.rpc("acknowledge_messages_delivered", buildJsonObject {
            putJsonArray("p_message_ids") {
                ids.forEach { add(JsonPrimitive(it)) }
            }
        })
    }

    suspend fun getDeliveredMessageIds(messageIds: List<String>): Set<String> {
        if (messageIds.isEmpty()) return emptySet()
        val rows = db["message_delivery_receipts"].select(columns = Columns.raw("message_id,user_id,delivered_at")) {
            filter { isIn("message_id", messageIds) }
            limit(500)
        }.decodeList<MessageDeliveryReceiptRow>()
        return rows.map { it.messageId }.toSet()
    }

    /**
     * Single canonical source used by both the conversation list and the open chat.
     * READ implies DELIVERED; a message without either receipt is SENT.
     */
    suspend fun getMessageStatuses(
        messageIds: List<String>
    ): Map<String, MessageDeliveryStatus> {
        val ids = messageIds.distinct()
        if (ids.isEmpty()) return emptyMap()

        val delivered = mutableSetOf<String>()
        val read = mutableSetOf<String>()
        for (batch in ids.chunked(400)) {
            delivered.addAll(getDeliveredMessageIds(batch))
            read.addAll(getReadMessageIds(batch))
        }
        return ids.associateWith { id ->
            when {
                id in read -> MessageDeliveryStatus.READ
                id in delivered -> MessageDeliveryStatus.DELIVERED
                else -> MessageDeliveryStatus.SENT
            }
        }
    }

    suspend fun getReadMessageIds(messageIds: List<String>): Set<String> {
        if (messageIds.isEmpty()) return emptySet()
        val rows = db["message_read_receipts"].select(columns = Columns.raw("message_id,user_id,read_at")) {
            filter { isIn("message_id", messageIds) }; limit(500)
        }.decodeList<MessageReadReceiptRow>()
        return rows.map { it.messageId }.toSet()
    }

    suspend fun setConversationPreference(conversationId: String, userId: String, archived: Boolean? = null, muted: Boolean? = null) {
        try {
            db["conversation_members"].update({
                if (archived != null) set("is_archived", archived)
                if (muted != null) set("is_muted", muted)
            }) { filter { eq("conversation_id", conversationId); eq("user_id", userId) } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val matches = runCatching {
                val row = db["conversation_members"].select(columns = Columns.raw("is_archived,is_muted")) {
                    filter { eq("conversation_id", conversationId); eq("user_id", userId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().firstOrNull()
                row != null &&
                    (archived == null || row["is_archived"]?.toString() == archived.toString()) &&
                    (muted == null || row["is_muted"]?.toString() == muted.toString())
            }.getOrNull()
            if (matches != true) throw failure
        }
    }

    suspend fun searchMessages(conversationId: String, query: String, userId: String): List<ChatMessage> {
        val clean = query.trim()
        if (clean.isBlank() || userId.isBlank()) return emptyList()
        val rows = db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) {
            filter { eq("conversation_id", conversationId); ilike("body", "%$clean%") }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(50)
        }.decodeList<ChatMessage>()
        if (rows.isEmpty()) return emptyList()
        val hiddenIds = db["message_deletions"].select(columns = Columns.raw("message_id,user_id,deleted_at")) {
            filter { eq("user_id", userId); isIn("message_id", rows.map { it.id }) }
            limit(rows.size.toLong())
        }.decodeList<MessageDeletionRow>().map { it.messageId }.toSet()
        return rows.filterNot { it.id in hiddenIds || it.deletedAt != null }
    }

    suspend fun uploadAttachment(
        context: Context,
        uri: Uri,
        conversationId: String,
        userId: String,
        ttlSeconds: Long? = null,
        clientMessageId: String = UUID.randomUUID().toString(),
        displayName: String? = null,
        topicId: String? = null,
        caption: String = "",
        overrideMimeType: String? = null,
        audioWaveform: List<Int>? = null,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): ChatMessage {
        val existing = runCatching { db["messages"].select(columns = Columns.raw("id,conversation_id,sender_id,body,created_at,edited_at,expires_at,deleted_at,message_type,attachment_path,attachment_name,attachment_mime,attachment_size,reply_to,forwarded_from,is_pinned,is_silent,topic_id,audio_waveform")) { filter { eq("id", clientMessageId) } }.decodeList<ChatMessage>().firstOrNull() }.getOrNull()
        if (existing != null) return existing
        val mime = (overrideMimeType ?: context.contentResolver.getType(uri) ?: "application/octet-stream").lowercase()
        val name = displayName?.take(100) ?: runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.take(100) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.take(100) ?: "attachment"
        val originalBytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("فایل قابل خواندن نیست.")
        }
        require(originalBytes.isNotEmpty()) { "فایل خالی است." }
        require(originalBytes.size <= 50 * 1024 * 1024) { "حداکثر حجم پیوست ۵۰ مگابایت است." }
        val bytes = if ((mime.startsWith("image/") && mime != "image/gif")) withContext(Dispatchers.Default) { compressImage(originalBytes) } else originalBytes
        val uploadMime = if (mime.startsWith("image/") && mime != "image/gif") "image/jpeg" else mime
        val type = when {
            mime == "image/gif" -> "gif"
            mime.startsWith("image/") -> "image"
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "voice"
            else -> "file"
        }
        val ext = if (mime.startsWith("image/") && mime != "image/gif") "jpg" else name.substringAfterLast('.', "bin").replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "bin" }
        val path = "$conversationId/$userId/$clientMessageId.$ext"
        uploadAttachmentResumable(
            clientMessageId = clientMessageId,
            storagePath = path,
            bytes = bytes,
            contentType = uploadMime,
            onProgress = onProgress
        )
        return db["messages"].insert(NewMessage(
            id = clientMessageId,
            conversationId = conversationId, senderId = userId,
            body = caption.trim().takeIf { it.isNotEmpty() } ?: when (type) { "image" -> "تصویر"; "video" -> "ویدئو"; "voice" -> "پیام صوتی"; else -> name },
            messageType = type, attachmentPath = path, attachmentName = name,
            attachmentMime = uploadMime, attachmentSize = bytes.size.toLong(),
            expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() },
            topicId = topicId,
            audioWaveform = audioWaveform?.take(64)?.map { it.coerceIn(0, 31) }
        )).decodeSingle()
    }

    private suspend fun uploadAttachmentResumable(
        clientMessageId: String,
        storagePath: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit
    ) {
        require(bytes.isNotEmpty()) { "فایل خالی است." }
        val bucket = client.storage.from("amz-chat-files")
        val source = "amz-attachment-$clientMessageId"
        val upload: ResumableUpload = bucket.resumable.createOrContinueUpload(
            channel = { offset ->
                ByteReadChannel(bytes).also { channel -> channel.discard(offset) }
            },
            source = source,
            size = bytes.size.toLong(),
            path = storagePath
        ) {
            this.contentType = ContentType.parse(contentType)
            upsert = true
        }

        ActiveAttachmentUploads.register(clientMessageId, upload)
        try {
            coroutineScope {
                val progressJob = upload.stateFlow.onEach { state ->
                    val progress = state.status as? UploadStatus.Progress
                    if (progress != null) {
                        onProgress(progress.totalBytesSend, progress.contentLength)
                    } else if (state.isDone) {
                        onProgress(bytes.size.toLong(), bytes.size.toLong())
                    }
                }.launchIn(this)

                try {
                    upload.startOrResumeUploading()
                    upload.stateFlow.first { it.isDone }
                    onProgress(bytes.size.toLong(), bytes.size.toLong())
                } catch (cancelled: CancellationException) {
                    runCatching { upload.pause() }
                    throw cancelled
                } finally {
                    progressJob.cancel()
                }
            }
        } finally {
            ActiveAttachmentUploads.unregister(clientMessageId, upload)
        }
    }

    private fun compressImage(bytes: ByteArray): ByteArray {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        val maxDimension = 2048
        val scale = minOf(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 84, output)
        if (resized !== bitmap) resized.recycle()
        bitmap.recycle()
        return output.toByteArray().takeIf { it.isNotEmpty() } ?: bytes
    }

    suspend fun uploadVoiceFile(
        file: java.io.File,
        conversationId: String,
        userId: String,
        ttlSeconds: Long? = null,
        topicId: String? = null,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): ChatMessage {
        require(file.exists() && file.length() in 1..(50L * 1024 * 1024)) { "فایل پیام صوتی معتبر نیست." }
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
        val messageId = UUID.randomUUID().toString()
        val path = "$conversationId/$userId/$messageId.m4a"
        uploadAttachmentResumable(
            clientMessageId = messageId,
            storagePath = path,
            bytes = bytes,
            contentType = "audio/mp4",
            onProgress = onProgress
        )
        return db["messages"].insert(
            NewMessage(
                id = messageId,
                conversationId = conversationId,
                senderId = userId,
                body = "پیام صوتی",
                messageType = "voice",
                attachmentPath = path,
                attachmentName = "voice.m4a",
                attachmentMime = "audio/mp4",
                attachmentSize = bytes.size.toLong(),
                expiresAt = ttlSeconds?.takeIf { it > 0L }?.let { Instant.now().plusSeconds(it).toString() },
                topicId = topicId
            )
        ).decodeSingle()
    }

    suspend fun getSavedNotes(userId: String): List<SavedNote> {
        require(userId.isNotBlank()) { "شناسه حساب معتبر نیست." }
        val notes = mutableListOf<SavedNote>()
        var offset = 0L
        while (true) {
            val page = db["saved_notes"].select(columns = Columns.raw("id,user_id,body,attachment_path,attachment_name,attachment_mime,attachment_size,created_at")) {
                filter { eq("user_id", userId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
                order("id", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
                range(offset..(offset + 499L))
            }.decodeList<SavedNote>()
            notes += page
            if (page.size < 500) break
            offset += 500L
        }
        return notes.map { note ->
            val signed = note.attachmentPath?.let { path ->
                runCatching { client.storage.from("amz-saved-notes").createSignedUrl(path, 15.minutes) }.getOrNull()
            }
            note.copy(signedUrl = signed)
        }
    }

    suspend fun deleteSavedNote(userId: String, noteId: String) {
        require(userId.isNotBlank() && noteId.isNotBlank()) { "شناسه یادداشت معتبر نیست." }
        val row = db["saved_notes"].select(columns = Columns.raw("id,user_id,attachment_path,created_at")) {
            filter { eq("id", noteId); eq("user_id", userId) }
            limit(1)
        }.decodeList<SavedNote>().firstOrNull()
        db["saved_notes"].delete { filter { eq("id", noteId); eq("user_id", userId) } }
        row?.attachmentPath?.let { path ->
            runCatching { client.storage.from("amz-saved-notes").delete(path) }
        }
    }

    suspend fun deleteAllSavedNotes(userId: String) {
        require(userId.isNotBlank()) { "شناسه حساب معتبر نیست." }
        // Read every attachment path before deleting the rows. A single 500-row
        // page would leave Storage objects orphaned when a user has more notes.
        val rows = mutableListOf<SavedNote>()
        var offset = 0L
        while (true) {
            val page = db["saved_notes"].select(columns = Columns.raw("id,user_id,attachment_path,created_at")) {
                filter { eq("user_id", userId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
                order("id", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
                range(offset..(offset + 499L))
            }.decodeList<SavedNote>()
            rows += page
            if (page.size < 500) break
            offset += 500L
        }
        db["saved_notes"].delete { filter { eq("user_id", userId) } }
        rows.mapNotNull { it.attachmentPath }.forEach { path ->
            runCatching { client.storage.from("amz-saved-notes").delete(path) }
        }
    }

    suspend fun createSavedNote(context: Context, userId: String, body: String, uri: Uri? = null): SavedNote {
        val cleanBody = body.trim()
        require(cleanBody.length <= 10000) { "متن حداکثر ۱۰۰۰۰ نویسه است." }
        require(cleanBody.isNotEmpty() || uri != null) { "متن یا فایلی برای ذخیره وارد کن." }
        var path: String? = null
        var name: String? = null
        var mime: String? = null
        var size: Long? = null
        if (uri != null) {
            mime = context.contentResolver.getType(uri)?.lowercase() ?: "application/octet-stream"
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("فایل قابل خواندن نیست.")
            }
            require(bytes.isNotEmpty()) { "فایل خالی است." }
            require(bytes.size <= 50 * 1024 * 1024) { "حداکثر حجم فایل ۵۰ مگابایت است." }
            name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()?.take(120) ?: uri.lastPathSegment?.substringAfterLast('/')?.take(120) ?: "attachment"
            val ext = name.substringAfterLast('.', "bin").replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "bin" }
            path = "$userId/${UUID.randomUUID()}.$ext"
            client.storage.from("amz-saved-notes").upload(path!!, bytes) {
                contentType = ContentType.parse(mime!!)
            }
            size = bytes.size.toLong()
        }
        val noteId = UUID.randomUUID().toString()
        return try {
            val inserted = db["saved_notes"].insert(
                NewSavedNote(userId, cleanBody, path, name, mime, size, id = noteId)
            ).decodeSingle<SavedNote>()
            val signed = inserted.attachmentPath?.let {
                runCatching { client.storage.from("amz-saved-notes").createSignedUrl(it, 15.minutes) }.getOrNull()
            }
            inserted.copy(signedUrl = signed)
        } catch (failure: Throwable) {
            if (failure is CancellationException) throw failure
            val committed = runCatching {
                db["saved_notes"].select(columns = Columns.raw("id,user_id,body,attachment_path,attachment_name,attachment_mime,attachment_size,created_at")) {
                    filter { eq("id", noteId); eq("user_id", userId) }
                    limit(1)
                }.decodeList<SavedNote>().firstOrNull()
            }.getOrNull()
            if (committed != null) {
                val signed = committed.attachmentPath?.let {
                    runCatching { client.storage.from("amz-saved-notes").createSignedUrl(it, 15.minutes) }.getOrNull()
                }
                return committed.copy(signedUrl = signed)
            }
            path?.let { runCatching { client.storage.from("amz-saved-notes").delete(it) } }
            throw failure
        }
    }

    suspend fun deleteStory(storyId: String, userId: String) {
        val owned = db["stories"].select(columns = Columns.raw("id,user_id,media_path")) {
            filter { eq("id", storyId); eq("user_id", userId) }
            limit(1)
        }.decodeList<kotlinx.serialization.json.JsonObject>().firstOrNull()
            ?: error("این استوری پیدا نشد یا متعلق به شما نیست.")
        val mediaPath = owned["media_path"]?.toString()?.trim('"')?.takeIf { it.isNotBlank() && it != "null" }
        db["stories"].delete { filter { eq("id", storyId); eq("user_id", userId) } }
        if (mediaPath != null) {
            runCatching { client.storage.from("amz-stories").delete(mediaPath) }
                .onFailure { Log.w("AMZ-Story", "Story media cleanup failed after deleting story row", it) }
        }
    }

    suspend fun createStory(context: Context, uri: Uri?, body: String, userId: String, audience: String = "everyone", repliesEnabled: Boolean = true): Story {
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
        return db["stories"].insert(NewStory(userId, body.trim(), path, mime, audience, emptyList(), repliesEnabled)).decodeSingle()
    }

    suspend fun getStoriesFeed(currentUserId: String): List<StoryFeedItem> {
        val stories = db["stories"].select(columns = Columns.raw("id,user_id,body,media_path,media_mime,created_at,expires_at,audience,allowed_user_ids,replies_enabled")) {
            filter { gt("expires_at", Instant.now().toString()) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(100)
        }.decodeList<Story>()
        if (stories.isEmpty()) return emptyList()

        val userIds = stories.map { it.userId }.distinct()
        val profiles = resolveAvatars(db["profiles"].select(columns = Columns.raw("id,username,display_name,avatar_url,bio,last_seen_visibility,profile_photo_visibility,typing_visibility,read_receipts_enabled,public_key")) {
            filter { isIn("id", userIds) }
            limit(userIds.size.toLong())
        }.decodeList<Profile>()).associateBy { it.id }

        val viewed = runCatching {
            db["story_views"].select(columns = Columns.raw("story_id,viewer_id,viewed_at")) {
                filter { eq("viewer_id", currentUserId) }; limit(500)
            }.decodeList<StoryViewRow>().map { it.storyId }.toSet()
        }.getOrDefault(emptySet())

        return stories.mapNotNull { story ->
            val owner = profiles[story.userId] ?: return@mapNotNull null
            val mediaUrl = story.mediaPath?.let { path ->
                runCatching { getStoryMediaUrl(path) }.getOrNull()
            }
            StoryFeedItem(story, owner, mediaUrl, story.id in viewed)
        }
    }

    suspend fun getStoryCloseFriends(ownerId: String): List<Profile> {
        val rows = db["story_close_friends"].select(columns = Columns.raw("owner_id,friend_id")) { filter { eq("owner_id", ownerId) }; limit(500) }
            .decodeList<kotlinx.serialization.json.JsonObject>()
        val ids = rows.mapNotNull { it["friend_id"]?.toString()?.trim('"') }
        return getProfilesByIds(ids)
    }

    suspend fun addStoryCloseFriend(ownerId: String, friendId: String) {
        require(ownerId != friendId)
        db["story_close_friends"].insert(buildJsonObject { put("owner_id", ownerId); put("friend_id", friendId) })
    }

    suspend fun removeStoryCloseFriend(ownerId: String, friendId: String) {
        db["story_close_friends"].delete { filter { eq("owner_id", ownerId); eq("friend_id", friendId) } }
    }

    suspend fun replyToStory(storyId: String, userId: String, body: String) {
        require(body.trim().length in 1..1000)
        db["story_replies"].insert(buildJsonObject {
            put("story_id", storyId)
            put("body", body.trim())
            put("sender_id", userId)
        })
    }

    suspend fun getStoryReplies(storyId: String): List<StoryReply> =
        db["story_replies"].select(columns = Columns.raw("id,story_id,sender_id,body,created_at")) {
            filter { eq("story_id", storyId) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(100)
        }.decodeList()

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
        val exists = db["user_blocks"].select(columns = Columns.raw("blocker_id,blocked_id")) {
            filter { eq("blocker_id", blockerId); eq("blocked_id", blockedId) }
            limit(1)
        }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
        if (exists) return
        try {
            db["user_blocks"].insert(buildJsonObject {
                put("blocker_id", blockerId); put("blocked_id", blockedId)
            })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val nowBlocked = runCatching {
                db["user_blocks"].select(columns = Columns.raw("blocker_id,blocked_id")) {
                    filter { eq("blocker_id", blockerId); eq("blocked_id", blockedId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            }.getOrNull()
            if (nowBlocked != true) throw failure
        }
    }

    suspend fun unblockUser(blockerId: String, blockedId: String) {
        try {
            db["user_blocks"].delete {
                filter { eq("blocker_id", blockerId); eq("blocked_id", blockedId) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val stillBlocked = runCatching {
                db["user_blocks"].select(columns = Columns.raw("blocker_id,blocked_id")) {
                    filter { eq("blocker_id", blockerId); eq("blocked_id", blockedId) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().isNotEmpty()
            }.getOrNull()
            if (stillBlocked != false) throw failure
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
