/*
 * Adapted from Telegram Android's MessageBackgroundDrawable.java and
 * CubicBezierInterpolator.java (GPL-2.0-or-later).
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned upstream commit: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * Copyright (C) Telegram contributors.
 * See telegram-port/vendor/Telegram-Android/LICENSE.
 */
package com.amz.messenger

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

/**
 * Compose adaptation of Telegram's message-selection background.
 *
 * Telegram expands a circle from the touch point (or the bubble center when no
 * point is supplied) over 240 ms using EASE_OUT_QUINT. This version uses the
 * same center-origin reveal so it can be reused by the existing Compose bubble
 * without importing Telegram's tightly-coupled View/Drawable/MTProto stack.
 */
@Composable
internal fun Modifier.telegramMessageSelectionBackground(
    shape: Shape,
    backgroundColor: Color,
    selectedColor: Color,
    selected: Boolean
): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(
            durationMillis = 240,
            easing = TelegramEasings.easeOutQuint
        ),
        label = "telegram-message-selection"
    )

    return this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, backgroundColor)
        if (progress > 0f) {
            val shapePath = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            val radius = kotlin.math.sqrt(
                size.width * size.width + size.height * size.height
            ) * 0.5f * progress
            clipPath(shapePath) {
                drawCircle(
                    color = selectedColor,
                    radius = radius,
                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                )
            }
        }
    }
}
