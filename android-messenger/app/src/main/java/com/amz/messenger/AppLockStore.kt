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
        require(pin.matches(Regex("^[0-9]{6,12}$"))) { "رمز قفل باید ۶ تا ۱۲ رقم باشد." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(SALT, salt.joinToString("") { "%02x".format(it) })
            .putString(HASH, hash.joinToString("") { "%02x".format(it) })
            .commit()
        check(saved) { "ذخیره رمز قفل برنامه ناموفق بود." }
        check(verifyPin(context, pin)) { "رمز ذخیره شد اما تأیید آن ناموفق بود؛ دوباره تلاش کن." }
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val salt = prefs.getString(SALT, null)?.hexToBytes() ?: return false
        val expected = prefs.getString(HASH, null)?.hexToBytes() ?: return false
        return MessageDigest.isEqual(expected, derive(pin, salt))
    }

    fun remove(context: Context) {
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()) {
            "غیرفعال‌کردن قفل برنامه ناموفق بود."
        }
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
