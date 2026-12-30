package com.amz.messenger

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AppLockStore {
    private const val PREFS = "amz_app_lock"
    private const val SALT = "pin_salt"
    private const val HASH = "pin_hash"
    private const val ITERATIONS = 180_000
    private const val KEY_BITS = 256

    fun isEnabled(context: Context): Boolean =
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(HASH, null).isNullOrBlank()

    fun setPin(context: Context, pin: String) {
        val normalizedPin = AppLockPinRules.normalizeDigits(pin)
        require(AppLockPinRules.isValidPin(normalizedPin)) { "رمز قفل باید ۶ تا ۱۲ رقم باشد." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(normalizedPin, salt)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(SALT, salt.joinToString("") { "%02x".format(it) })
            .putString(HASH, hash.joinToString("") { "%02x".format(it) })
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val salt = prefs.getString(SALT, null)?.hexToBytes() ?: return false
        val expected = prefs.getString(HASH, null)?.hexToBytes() ?: return false
        val normalizedPin = AppLockPinRules.normalizeDigits(pin)
        return MessageDigest.isEqual(expected, derive(normalizedPin, salt))
    }

    fun remove(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
