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

    private fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
        val token = tokens.get("access_token") ?: throw ApiFailure("نشست ورود پیدا نشد؛ دوباره وارد شو.")
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 204) return JSONObject()
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = try { JSONObject(text).optString("message", "درخواست ناموفق بود") }
                    catch (_: Exception) { "درخواست ناموفق بود (HTTP $code)" }
                throw ApiFailure(message)
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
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
                delay(5000)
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
                    isChannel = item.optBoolean("isChannel", false)
                ))
            }
        }
    }

    override suspend fun loadMessages(chatId: String, limit: Int): RepositoryResult<List<ChatMessage>> = io {
        val array = call("GET", "/v1/chats/$chatId/messages?limit=${limit.coerceIn(1, 100)}").getJSONArray("messages")
        parseMessages(array)
    }

    override suspend fun sendMessage(command: SendMessageCommand): RepositoryResult<ChatMessage> = io {
        val response = call("POST", "/v1/chats/${command.chatId}/messages", JSONObject().put("text", command.text))
        parseMessage(response.getJSONObject("message"))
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

    private fun parseMessages(array: JSONArray): List<ChatMessage> = buildList {
        for (i in 0 until array.length()) add(parseMessage(array.getJSONObject(i)))
    }

    private fun parseMessage(item: JSONObject) = ChatMessage(
        id = item.getString("id"),
        chatId = item.getString("chatId"),
        senderId = item.getString("senderId"),
        text = item.getString("text"),
        sentAtEpochMillis = item.getLong("sentAtEpochMillis"),
        outgoing = item.getBoolean("outgoing")
    )

    private class ApiFailure(message: String) : Exception(message)
}
