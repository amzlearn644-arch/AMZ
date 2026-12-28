package com.rozhinagram.port.data

import android.content.Context
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject

import com.rozhinagram.port.domain.AuthRepository
import com.rozhinagram.port.domain.AuthUser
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
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local prototype repository. No network, Supabase, Telegram or Pushy calls are made.
 * When constructed with an Android Context, demo accounts and chat history are
 * persisted as AES-GCM ciphertext in app-private SharedPreferences, with its key held by Android Keystore, and restored after process recreation.
 * This is device-local demo storage, not a synchronized multi-user backend.
 */
class LocalMockRepositories(
    private val nowMillis: () -> Long = System::currentTimeMillis,
    context: Context? = null
) : AuthRepository, ChatRepository, ContactsRepository, MediaRepository,
    PushRegistrationRepository {
    private val preferences = context?.applicationContext?.getSharedPreferences("rozhinagram_tgport_local", Context.MODE_PRIVATE)

    private val lock = Any()
    private data class Account(val user: AuthUser, val salt: ByteArray, val hash: ByteArray)
    private val byPhone = mutableMapOf<String, Account>()
    private val byUsername = mutableMapOf<String, Account>()
    private var activeUser: AuthUser? = null
    private val secureRandom = SecureRandom()
    private fun passwordHash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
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

    init { restoreFromDisk() }

    /** Persist demo accounts and conversation state across process restarts. */
    private fun persistToDisk() {
        val prefs = preferences ?: return
        runCatching {
            val root = JSONObject()
            val accounts = JSONArray()
            byPhone.values.distinctBy { it.user.id }.forEach { account ->
                accounts.put(JSONObject()
                    .put("id", account.user.id)
                    .put("phone", account.user.phone)
                    .put("username", account.user.username)
                    .put("salt", Base64.encodeToString(account.salt, Base64.NO_WRAP))
                    .put("hash", Base64.encodeToString(account.hash, Base64.NO_WRAP)))
            }
            root.put("accounts", accounts)
            val chatArray = JSONArray()
            chats.forEach { chat ->
                chatArray.put(JSONObject()
                    .put("id", chat.id)
                    .put("title", chat.title)
                    .put("lastMessage", chat.lastMessage)
                    .put("unreadCount", chat.unreadCount)
                    .put("isChannel", chat.isChannel))
            }
            root.put("chats", chatArray)
            val messageObject = JSONObject()
            messages.forEach { (chatId, items) ->
                val array = JSONArray()
                items.forEach { message ->
                    array.put(JSONObject()
                        .put("id", message.id)
                        .put("chatId", message.chatId)
                        .put("senderId", message.senderId)
                        .put("text", message.text)
                        .put("sentAt", message.sentAtEpochMillis)
                        .put("outgoing", message.outgoing)
                        .put("replyToMessageId", message.replyToMessageId ?: JSONObject.NULL))
                }
                messageObject.put(chatId, array)
            }
            root.put("messages", messageObject)
            prefs.edit().putString("state_v2", encryptState(root.toString())).commit()
        }
    }

    private fun encryptState(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateStorageKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decryptState(encoded: String): String {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 12 + 16) { "Invalid local state" }
        val iv = packed.copyOfRange(0, 12)
        val encrypted = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateStorageKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun getOrCreateStorageKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun restoreFromDisk() {
        val encrypted = preferences?.getString("state_v2", null) ?: return
        val raw = runCatching { decryptState(encrypted) }.getOrElse { return }
        runCatching {
            val root = JSONObject(raw)
            byPhone.clear()
            byUsername.clear()
            val accounts = root.optJSONArray("accounts") ?: JSONArray()
            for (i in 0 until accounts.length()) {
                val item = accounts.getJSONObject(i)
                val user = AuthUser(item.getString("id"), item.getString("phone"), item.getString("username"))
                val account = Account(
                    user,
                    Base64.decode(item.getString("salt"), Base64.NO_WRAP),
                    Base64.decode(item.getString("hash"), Base64.NO_WRAP)
                )
                byPhone[user.phone] = account
                byUsername[user.username] = account
            }
            val storedChats = root.optJSONArray("chats")
            if (storedChats != null) {
                chats.clear()
                for (i in 0 until storedChats.length()) {
                    val item = storedChats.getJSONObject(i)
                    chats += ChatSummary(
                        id = item.getString("id"),
                        title = item.getString("title"),
                        lastMessage = item.optString("lastMessage"),
                        unreadCount = item.optInt("unreadCount"),
                        isChannel = item.optBoolean("isChannel")
                    )
                }
            }
            val storedMessages = root.optJSONObject("messages")
            if (storedMessages != null) {
                messages.clear()
                val keys = storedMessages.keys()
                while (keys.hasNext()) {
                    val chatId = keys.next()
                    val array = storedMessages.getJSONArray(chatId)
                    val items = mutableListOf<ChatMessage>()
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        items += ChatMessage(
                            id = item.getString("id"),
                            chatId = item.getString("chatId"),
                            senderId = item.getString("senderId"),
                            text = item.getString("text"),
                            sentAtEpochMillis = item.getLong("sentAt"),
                            outgoing = item.getBoolean("outgoing"),
                            replyToMessageId = item.optString("replyToMessageId").takeIf { it.isNotBlank() && it != "null" }
                        )
                    }
                    messages[chatId] = items
                }
            }
        }
    }

    override suspend fun register(phone: String, username: String, password: String): RepositoryResult<AuthUser> =
        synchronized(lock) {
            val p = phone.trim()
            val u = username.trim().removePrefix("@").lowercase()
            if (!p.matches(Regex("09[0-9]{9}"))) return@synchronized RepositoryResult.Failure("شماره تلفن معتبر نیست")
            if (!u.matches(Regex("[a-z0-9_]{3,32}"))) return@synchronized RepositoryResult.Failure("نام کاربری باید ۳ تا ۳۲ نویسهٔ انگلیسی باشد")
            if (password.length < 8) return@synchronized RepositoryResult.Failure("رمز عبور باید حداقل ۸ نویسه باشد")
            if (byPhone.containsKey(p)) return@synchronized RepositoryResult.Failure("این شماره قبلاً ثبت شده است")
            if (byUsername.containsKey(u)) return@synchronized RepositoryResult.Failure("این نام کاربری قبلاً انتخاب شده است")
            val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
            val user = AuthUser(UUID.randomUUID().toString(), p, u)
            val account = Account(user, salt, passwordHash(password, salt))
            byPhone[p] = account
            byUsername[u] = account
            activeUser = user
            persistToDisk()
            RepositoryResult.Success(user)
        }

    override suspend fun login(identifier: String, password: String): RepositoryResult<AuthUser> =
        synchronized(lock) {
            val key = identifier.trim().removePrefix("@").lowercase()
            val account = if (key.matches(Regex("09[0-9]{9}"))) byPhone[key] else byUsername[key]
            if (account == null) return@synchronized RepositoryResult.Failure("حساب یا رمز عبور اشتباه است")
            val candidate = passwordHash(password, account.salt)
            if (!java.security.MessageDigest.isEqual(candidate, account.hash)) {
                return@synchronized RepositoryResult.Failure("حساب یا رمز عبور اشتباه است")
            }
            activeUser = account.user
            RepositoryResult.Success(account.user)
        }

    override suspend fun currentUserId(): String? = synchronized(lock) { activeUser?.id }

    override suspend fun signOut() { synchronized(lock) { activeUser = null } }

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
                senderId = activeUser?.id ?: "local-user",
                text = text,
                sentAtEpochMillis = nowMillis(),
                outgoing = true,
                replyToMessageId = command.replyToMessageId
            )
            messages.getOrPut(command.chatId) { mutableListOf() }.add(message)
            val index = chats.indexOfFirst { it.id == command.chatId }
            if (index >= 0) chats[index] = chats[index].copy(lastMessage = text)
            persistToDisk()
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
            persistToDisk()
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

    private companion object { const val KEY_ALIAS = "rozhinagram.tgport.local.aes.v1" }
}
