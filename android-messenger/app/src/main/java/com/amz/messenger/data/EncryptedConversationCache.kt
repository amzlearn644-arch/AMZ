package com.amz.messenger.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypted local snapshot of the recent chat list, used to open chats offline. */
class EncryptedConversationCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "rozhinagram_encrypted_conversation_cache",
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(userId: String, conversations: List<ConversationItem>) {
        if (userId.isBlank()) return
        runCatching {
            val plain = json.encodeToString(
                ListSerializer(ConversationItem.serializer()),
                conversations.take(80)
            ).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val packed = cipher.iv + cipher.doFinal(plain)
            preferences.edit()
                .putString(cacheKey(userId), Base64.encodeToString(packed, Base64.NO_WRAP))
                .apply()
        }
    }

    fun read(userId: String): List<ConversationItem> = runCatching {
        require(userId.isNotBlank())
        val encoded = preferences.getString(cacheKey(userId), null) ?: return emptyList()
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, packed.copyOfRange(0, 12))
        )
        val plain = cipher.doFinal(packed.copyOfRange(12, packed.size)).toString(Charsets.UTF_8)
        json.decodeFromString(ListSerializer(ConversationItem.serializer()), plain)
    }.getOrDefault(emptyList())

    fun clear(userId: String) {
        preferences.edit().remove(cacheKey(userId)).apply()
    }

    /** Removes every account's locally cached conversation-list snapshot. */
    fun clearAll(): Boolean = preferences.edit().clear().commit()

    private fun cacheKey(userId: String) = "user:$userId"

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val KEY_ALIAS = "rozhinagram.conversations.cache.aes.v1"
    }
}
