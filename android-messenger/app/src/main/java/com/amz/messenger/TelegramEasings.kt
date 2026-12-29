/*
 * Adapted from Telegram Android's Easings.java.
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned upstream commit: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * Copyright (C) Telegram contributors.
 * Licensed under the GNU General Public License, version 2 or later.
 * See telegram-port/vendor/Telegram-Android/LICENSE.
 */
package com.amz.messenger

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * Telegram's published cubic-bezier motion curves, adapted to Compose's Easing API.
 * This reuses motion definitions without importing Telegram's native View stack or
 * coupling Rozhinagram to MTProto or Telegram's production services.
 */
internal object TelegramEasings {
    val easeOutSine: Easing = CubicBezierEasing(0.39f, 0.575f, 0.565f, 1f)
    val easeInOutSine: Easing = CubicBezierEasing(0.445f, 0.05f, 0.55f, 0.95f)

    val easeInQuad: Easing = CubicBezierEasing(0.55f, 0.085f, 0.68f, 0.53f)
    val easeOutQuad: Easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)
    val easeInOutQuad: Easing = CubicBezierEasing(0.455f, 0.03f, 0.515f, 0.955f)

    val easeOutBack: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    // Telegram CubicBezierInterpolator.EASE_OUT_QUINT (.23, 1, .32, 1).
    val easeOutQuint: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
}
