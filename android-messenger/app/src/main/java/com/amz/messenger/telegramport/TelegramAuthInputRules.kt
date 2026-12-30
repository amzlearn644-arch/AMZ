/*
 * Authentication input normalization adapted to Rozhinagram's username + phone
 * registration policy. The UI flow and input-control presentation are informed
 * by Telegram Android LoginActivity; the validation rules remain product-owned.
 */
package com.amz.messenger.telegramport

object TelegramAuthInputRules {
    fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            append(
                when (ch) {
                    in '۰'..'۹' -> ('0'.code + ch.code - '۰'.code).toChar()
                    in '٠'..'٩' -> ('0'.code + ch.code - '٠'.code).toChar()
                    else -> ch
                }
            )
        }
    }

    fun isValidUsername(value: String): Boolean =
        value.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))

    fun isValidPhone(value: String): Boolean =
        normalizeDigits(value).matches(Regex("^09[0-9]{9}$"))

    fun isValidDisplayName(value: String): Boolean =
        value.trim().length in 2..40

    fun isValidPassword(value: String): Boolean = value.length >= 8
}
