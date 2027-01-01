/*
 * Compose port of the text-bubble path generation in Telegram Android's
 * MessageDrawable.generatePath(...), pinned to:
 * https://github.com/TelegramMessenger/Telegram-Android
 * Revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * Copyright (C) Telegram contributors.
 * Licensed under GPL-2.0-or-later. See telegram-port/vendor/Telegram-Android/LICENSE
 * and telegram-port/THIRD_PARTY_NOTICES.md.
 */
package com.amz.messenger

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Telegram's original MessageDrawable text-bubble silhouette, adapted to Compose.
 *
 * This ports the upstream text-message path (including Telegram's 2dp inset,
 * 8dp tail shoulder, 2.6dp tail tip, 6dp connected-corner radius and 17dp
 * standalone radius). Group adjacency controls the compact top/bottom corners.
 * Media bubbles intentionally omit the text tail at the call site.
 *
 * Theme shaders, wallpaper blur, NinePatch caching and animated backgrounds remain
 * in Telegram's full Drawable and are not represented by this geometry-only port.
 */
internal data class TelegramMessageBubbleShape(
    val outgoing: Boolean,
    val firstInGroup: Boolean,
    val lastInGroup: Boolean,
    val hasTail: Boolean
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        if (size.width <= 0f || size.height <= 0f) return Outline.Generic(path)

        val px: (Float) -> Float = { with(density) { it.dp.toPx() } }
        val left = 0f
        val top = 0f
        val right = size.width
        val bottom = size.height
        val padding = px(2f)
        val radius = minOf(px(17f), ((size.height - padding) / 2f).coerceAtLeast(0f))
        val nearRadius = px(6f).coerceAtMost(radius)
        val smallRadius = px(6f)
        val tailShoulder = px(8f)
        val tailTip = px(2.6f)
        val tailEnabled = hasTail && lastInGroup
        val topRadius = if (firstInGroup) radius else nearRadius
        val bottomRadius = if (lastInGroup) radius else nearRadius

        fun arc(rect: Rect, start: Float, sweep: Float) {
            path.arcTo(rect, start, sweep, false)
        }

        if (outgoing) {
            // Port of MessageDrawable.generatePath() for isOut == true,
            // TYPE_TEXT, full bubble, normal (non-media) rendering.
            path.moveTo(if (tailEnabled) right - tailTip else right - padding - bottomRadius, bottom - padding)
            path.lineTo(left + padding + radius, bottom - padding)
            arc(
                Rect(left + padding, bottom - padding - radius * 2f,
                    left + padding + radius * 2f, bottom - padding),
                90f, 90f
            )

            path.lineTo(left + padding, top + padding + radius)
            arc(
                Rect(left + padding, top + padding,
                    left + padding + radius * 2f, top + padding + radius * 2f),
                180f, 90f
            )

            val topRightInset = if (tailEnabled) tailShoulder else padding
            path.lineTo(right - topRightInset - topRadius, top + padding)
            arc(
                Rect(right - topRightInset - topRadius * 2f, top + padding,
                    right - topRightInset, top + padding + topRadius * 2f),
                270f, 90f
            )

            if (tailEnabled) {
                path.lineTo(right - tailShoulder, bottom - padding - smallRadius - px(3f))
                arc(
                    Rect(
                        right - tailShoulder,
                        bottom - padding - smallRadius * 2f - px(9f),
                        right - px(7f) + smallRadius * 2f,
                        bottom - padding - px(1f)
                    ),
                    180f, -83f
                )
            } else {
                path.lineTo(right - padding, bottom - padding - bottomRadius)
                arc(
                    Rect(right - padding - bottomRadius * 2f, bottom - padding - bottomRadius * 2f,
                        right - padding, bottom - padding),
                    0f, 90f
                )
                path.lineTo(left + padding + bottomRadius, bottom - padding)
            }
        } else {
            // Mirrored Telegram incoming text-bubble path.
            path.moveTo(if (tailEnabled) left + tailTip else left + padding + bottomRadius, bottom - padding)
            path.lineTo(right - padding - radius, bottom - padding)
            arc(
                Rect(right - padding - radius * 2f, bottom - padding - radius * 2f,
                    right - padding, bottom - padding),
                90f, -90f
            )

            path.lineTo(right - padding, top + padding + radius)
            arc(
                Rect(right - padding - radius * 2f, top + padding,
                    right - padding, top + padding + radius * 2f),
                0f, -90f
            )

            val topLeftInset = if (tailEnabled) tailShoulder else padding
            path.lineTo(left + topLeftInset + topRadius, top + padding)
            arc(
                Rect(left + topLeftInset, top + padding,
                    left + topLeftInset + topRadius * 2f, top + padding + topRadius * 2f),
                270f, -90f
            )

            if (tailEnabled) {
                path.lineTo(left + tailShoulder, bottom - padding - smallRadius - px(3f))
                arc(
                    Rect(
                        left + px(7f) - smallRadius * 2f,
                        bottom - padding - smallRadius * 2f - px(9f),
                        left + tailShoulder,
                        bottom - padding - px(1f)
                    ),
                    0f, 83f
                )
            } else {
                path.lineTo(left + padding, bottom - padding - bottomRadius)
                arc(
                    Rect(left + padding, bottom - padding - bottomRadius * 2f,
                        left + padding + bottomRadius * 2f, bottom - padding),
                    180f, -90f
                )
                path.lineTo(right - padding - bottomRadius, bottom - padding)
            }
        }

        path.close()
        return Outline.Generic(path)
    }
}
