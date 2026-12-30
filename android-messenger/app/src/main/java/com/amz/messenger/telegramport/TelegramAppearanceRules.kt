package com.amz.messenger.telegramport

/** Pure validation helpers for Rozhinagram's Telegram-inspired appearance controls. */
object TelegramAppearanceRules {
    fun normalizeAccentIndex(index: Int, paletteSize: Int): Int {
        if (paletteSize <= 0) return 0
        return index.coerceIn(0, paletteSize - 1)
    }
}
