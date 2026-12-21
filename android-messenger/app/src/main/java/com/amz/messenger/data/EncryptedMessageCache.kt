package com.amz.messenger.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small encrypted offline window for each conversation. AES-256-GCM keys are
 * generated and retained by Android Keystore; plaintext is never written to disk.
 */
class EncryptedMessageCache(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("amz_encrypted_message_cache", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(userId: String, conversationId: String, messages: List<ChatMessage>) {
        runCatching {
            val plain = json.encodeToString(ListSerializer(ChatMessage.serializer()), messages.takeLast(250))
                .toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plain)
            val packed = cipher.iv + encrypted
            preferences.edit().putString(cacheKey(userId, conversationId), Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
        }
    }

    fun read(userId: String, conversationId: String): List<ChatMessage> = runCatching {
        val packed = Base64.decode(preferences.getString(cacheKey(userId, conversationId), null), Base64.NO_WRAP)
        require(packed.size > 12 + 16) { "Invalid encrypted cache" }
        val iv = packed.copyOfRange(0, 12)
        val ciphertext = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        json.decodeFromString(ListSerializer(ChatMessage.serializer()), plain)
    }.getOrDefault(emptyList())

    fun clearAll(): Boolean = preferences.edit().clear().commit()

    fun clear(userId: String, conversationId: String) {
        preferences.edit().remove(cacheKey(userId, conversationId)).apply()
    }

    private fun cacheKey(userId: String, conversationId: String) =
        "user:$userId:conversation:$conversationId"

    private fun getOrCreateKey(): SecretKey {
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

    companion object {
        private const val KEY_ALIAS = "amz.message.cache.aes.v1"
    }
}
