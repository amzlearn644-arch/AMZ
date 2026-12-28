package com.rozhinagram.experimental

import android.content.Context
import com.rozhinagram.port.domain.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HTTP implementation for isolated direct chats and username search. */
internal class ApiMessagingRepository(context: Context, baseUrl: String) : ChatRepository, ContactsRepository {
    private val tokens = AuthTokenStore(context)
    private val base = baseUrl.trim().trimEnd('/')
    private val pollingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class HttpResult(val status: Int, val body: String)

    @Synchronized
    private fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
        var token = tokens.get("access_token") ?: throw ApiFailure("نشست ورود پیدا نشد؛ دوباره وارد شو.")
        var response = perform(method, path, body, token)
        if (response.status == 401 && refreshAccessToken()) {
            token = tokens.get("access_token") ?: throw ApiFailure("نشست ورود منقضی شده است؛ دوباره وارد شو.")
            response = perform(method, path, body, token)
        }
        if (response.status == 204) return JSONObject()
        if (response.status !in 200..299) {
            val message = try { JSONObject(response.body).optString("message", "درخواست ناموفق بود") }
                catch (_: Exception) { "درخواست ناموفق بود (HTTP ${response.status})" }
            throw ApiFailure(message)
        }
        return if (response.body.isBlank()) JSONObject() else JSONObject(response.body)
    }

    private fun perform(method: String, path: String, body: JSONObject?, token: String?): HttpResult {
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpResult(code, text)
        } finally { connection.disconnect() }
    }

    private fun refreshAccessToken(): Boolean {
        val refresh = tokens.get("refresh_token") ?: return false
        return try {
            val response = perform("POST", "/v1/auth/refresh", JSONObject().put("refreshToken", refresh), null)
            if (response.status !in 200..299) {
                if (response.status == 401) tokens.clear()
                false
            } else {
                val json = JSONObject(response.body)
                tokens.put("access_token", json.getString("accessToken"))
                tokens.put("refresh_token", json.getString("refreshToken"))
                val user = json.getJSONObject("user")
                tokens.put("user_id", user.getString("id"))
                true
            }
        } catch (_: Exception) { false }
    }

    private suspend fun <T> io(block: () -> T): RepositoryResult<T> = withContext(Dispatchers.IO) {
        try { RepositoryResult.Success(block()) }
        catch (e: Exception) { RepositoryResult.Failure(e.message ?: "ارتباط با سرور ناموفق بود") }
    }

    override suspend fun observeChats(onChanged: (List<ChatSummary>) -> Unit): AutoCloseable {
        val job = pollingScope.launch {
            var lastSnapshot: List<ChatSummary>? = null
            while (isActive) {
                try {
                    val current = withContext(Dispatchers.IO) { readChats() }
                    if (current != lastSnapshot) {
                        lastSnapshot = current
                        withContext(Dispatchers.Main) { onChanged(current) }
                    }
                } catch (_: Exception) { /* transient network failure; retry on next poll */ }
                delay(2000)
            }
        }
        return AutoCloseable { job.cancel() }
    }

    private fun readChats(): List<ChatSummary> {
        val array = call("GET", "/v1/chats").getJSONArray("chats")
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(ChatSummary(
                    id = item.getString("id"),
                    title = item.optString("title", "گفتگو"),
                    lastMessage = item.optString("lastMessage"),
                    unreadCount = item.optInt("unreadCount"),
                    isChannel = item.optBoolean("isChannel", false),
                    isGroup = item.optBoolean("isGroup", false),
                    username = item.optString("username").takeIf { it.isNotBlank() && it != "null" },
                    isJoined = item.optBoolean("isJoined", true),
                    canPost = item.optBoolean("canPost", !item.optBoolean("isChannel", false)),
                    isOwner = item.optBoolean("isOwner", false)
                ))
            }
        }
    }

    override suspend fun loadMessages(chatId: String, limit: Int): RepositoryResult<List<ChatMessage>> = io {
        val array = call("GET", "/v1/chats/$chatId/messages?limit=${limit.coerceIn(1, 100)}").getJSONArray("messages")
        parseMessages(array)
    }

    override suspend fun sendMessage(command: SendMessageCommand): RepositoryResult<ChatMessage> =
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null
            repeat(3) { attempt ->
                try {
                    val response = call(
                        "POST", "/v1/chats/${command.chatId}/messages",
                        JSONObject().put("text", command.text)
                            .put("replyToMessageId", command.replyToMessageId ?: JSONObject.NULL)
                            .put("clientNonce", command.clientNonce)
                    )
                    return@withContext RepositoryResult.Success(parseMessage(response.getJSONObject("message")))
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    lastError = error
                    if (attempt < 2) delay(350L * (attempt + 1))
                }
            }
            RepositoryResult.Failure(lastError?.message ?: "ارسال پیام پس از چند تلاش ناموفق بود")
        }

    override suspend fun markChatRead(chatId: String): RepositoryResult<Unit> = io {
        call("POST", "/v1/chats/$chatId/read", JSONObject())
        Unit
    }

    suspend fun openDirectChat(userId: String): RepositoryResult<String> = io {
        call("POST", "/v1/chats/direct", JSONObject().put("userId", userId)).getString("chatId")
    }

    override suspend fun search(query: String): RepositoryResult<List<Contact>> = io {
        if (query.trim().length < 3) return@io emptyList()
        val array = call("GET", "/v1/contacts?q=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}").getJSONArray("contacts")
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(Contact(item.getString("id"), item.optString("displayName", item.getString("username")), item.getString("username")))
            }
        }
    }

    suspend fun createGroup(title: String, memberIds: List<String>): RepositoryResult<String> = io {
        call("POST", "/v1/chats/group", JSONObject().put("title", title)
            .put("memberIds", JSONArray(memberIds))).getString("chatId")
    }

    suspend fun createChannel(title: String, description: String, isPublic: Boolean, username: String?): RepositoryResult<String> = io {
        val body = JSONObject().put("title", title).put("description", description).put("isPublic", isPublic)
        if (isPublic && !username.isNullOrBlank()) body.put("username", username)
        call("POST", "/v1/chats/channel", body).getString("chatId")
    }

    suspend fun discoverChannels(query: String): RepositoryResult<List<ChatSummary>> = io {
        val array = call("GET", "/v1/discover?q=" + java.net.URLEncoder.encode(query, "UTF-8")).getJSONArray("chats")
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(ChatSummary(item.getString("id"), item.optString("title"), item.optString("description"),
                    isChannel = true, username = item.optString("username").takeIf { it.isNotBlank() },
                    isJoined = item.optBoolean("joined", false), canPost = item.optBoolean("canPost", false), isOwner = item.optBoolean("isOwner", false)))
            }
        }
    }

    suspend fun createInvite(chatId: String): RepositoryResult<String> = io {
        call("POST", "/v1/chats/$chatId/invites", JSONObject()).getString("code")
    }

    suspend fun previewInvite(code: String): RepositoryResult<JSONObject> = io {
        call("GET", "/v1/invites/" + java.net.URLEncoder.encode(code, "UTF-8"))
    }

    suspend fun joinInvite(code: String): RepositoryResult<String> = io {
        call("POST", "/v1/invites/" + java.net.URLEncoder.encode(code, "UTF-8") + "/join", JSONObject())
            .getString("chatId")
    }

    suspend fun joinChannel(chatId: String): RepositoryResult<Unit> = io {
        call("POST", "/v1/chats/$chatId/join", JSONObject())
        Unit
    }

    suspend fun loadMembers(chatId: String): RepositoryResult<List<ChatMember>> = io {
        val array = call("GET", "/v1/chats/$chatId/members").getJSONArray("members")
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(ChatMember(item.getString("id"), item.optString("username"), item.optString("role")))
            }
        }
    }

    suspend fun addMembers(chatId: String, userIds: List<String>): RepositoryResult<Unit> = io {
        call("POST", "/v1/chats/$chatId/members", JSONObject().put("userIds", JSONArray(userIds)))
        Unit
    }

    suspend fun setMemberRole(chatId: String, memberId: String, role: String): RepositoryResult<Unit> = io {
        call("PATCH", "/v1/chats/$chatId/members/$memberId/role", JSONObject().put("role", role))
        Unit
    }

    suspend fun removeMember(chatId: String, memberId: String): RepositoryResult<Unit> = io {
        call("DELETE", "/v1/chats/$chatId/members/$memberId")
        Unit
    }

    suspend fun editMessage(chatId: String, messageId: String, text: String): RepositoryResult<Unit> = io {
        call("PUT", "/v1/chats/$chatId/messages/$messageId", JSONObject().put("text", text))
        Unit
    }

    suspend fun deleteMessage(chatId: String, messageId: String): RepositoryResult<Unit> = io {
        call("DELETE", "/v1/chats/$chatId/messages/$messageId")
        Unit
    }

    suspend fun isPushEnabled(): RepositoryResult<Boolean> = io {
        call("GET", "/v1/push/status").optBoolean("enabled")
    }

    suspend fun registerPushDevice(token: String): RepositoryResult<Unit> = io {
        call("POST", "/v1/push/devices", JSONObject().put("token", token))
        Unit
    }

    suspend fun unregisterPushDevice(token: String): RepositoryResult<Unit> = io {
        call("DELETE", "/v1/push/devices", JSONObject().put("token", token))
        Unit
    }

    suspend fun updatePushPresence(token: String, activeChatId: String?): RepositoryResult<Unit> = io {
        call(
            "POST",
            "/v1/push/presence",
            JSONObject().put("token", token).put("activeChatId", activeChatId ?: JSONObject.NULL)
        )
        Unit
    }

    private fun parseMessages(array: JSONArray): List<ChatMessage> = buildList {
        for (i in 0 until array.length()) add(parseMessage(array.getJSONObject(i)))
    }

    private fun parseMessage(item: JSONObject) = ChatMessage(
        id = item.getString("id"),
        chatId = item.getString("chatId"),
        senderId = item.getString("senderId"),
        text = item.getString("text"),
        sentAtEpochMillis = item.getLong("sentAtEpochMillis"),
        outgoing = item.getBoolean("outgoing"),
        replyToMessageId = item.optString("replyToMessageId").takeIf { it.isNotBlank() && it != "null" },
        edited = item.optBoolean("edited", false),
        deleted = item.optBoolean("deleted", false),
        deliveryStatus = item.optString("deliveryStatus", "sent")
    )

    private class ApiFailure(message: String) : Exception(message)
}
