package com.amz.messenger

/** Normalizes PIN digits entered with Persian or Arabic keyboards. */
object AppLockPinRules {
    fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> if (ch in '0'..'9') append(ch)
            }
        }
    }

    fun isValidPin(value: String): Boolean =
        value.length in 6..12 && value.all { it in '0'..'9' }
}
