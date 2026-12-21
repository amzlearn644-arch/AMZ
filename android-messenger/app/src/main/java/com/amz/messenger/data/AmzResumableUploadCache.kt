package com.amz.messenger.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.jan.supabase.storage.resumable.CachePair
import io.github.jan.supabase.storage.resumable.Fingerprint
import io.github.jan.supabase.storage.resumable.ResumableCache
import io.github.jan.supabase.storage.resumable.ResumableCacheEntry
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted durable cache for Supabase TUS upload URLs.
 * The URL is treated as sensitive: values are AES-GCM encrypted before disk storage.
 */
class AmzResumableUploadCache(context: Context) : ResumableCache {
    private val preferences = context.applicationContext.getSharedPreferences(
        "amz_resumable_upload_cache",
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun set(fingerprint: Fingerprint, entry: ResumableCacheEntry) {
        val encoded = json.encodeToString(entry)
        preferences.edit().putString(fingerprint.value, encrypt(encoded)).apply()
    }

    override suspend fun get(fingerprint: Fingerprint): ResumableCacheEntry? =
        preferences.getString(fingerprint.value, null)?.let { packed ->
            runCatching { json.decodeFromString<ResumableCacheEntry>(decrypt(packed)) }.getOrNull()
        }

    override suspend fun remove(fingerprint: Fingerprint) {
        preferences.edit().remove(fingerprint.value).apply()
    }

    override suspend fun clear() {
        preferences.edit().clear().commit()
    }

    override suspend fun entries(): List<CachePair> =
        preferences.all.keys.mapNotNull { key ->
            val fingerprint = Fingerprint(key) ?: return@mapNotNull null
            get(fingerprint)?.let { fingerprint to it }
        }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val packed = Base64.decode(value, Base64.NO_WRAP)
        require(packed.size > IV_LENGTH + TAG_LENGTH_BYTES) { "Invalid upload cache entry" }
        val iv = packed.copyOfRange(0, IV_LENGTH)
        val ciphertext = packed.copyOfRange(IV_LENGTH, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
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
        private const val KEY_ALIAS = "amz.upload.cache.aes.v1"
        private const val IV_LENGTH = 12
        private const val TAG_LENGTH_BITS = 128
        private const val TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8
    }
}
