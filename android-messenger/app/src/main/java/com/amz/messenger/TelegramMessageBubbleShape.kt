/*
 * Compose adaptation of Telegram Android's message bubble path geometry.
 *
 * Upstream: TMessagesProj/src/main/java/org/telegram/ui/ActionBar/MessageDrawable.java
 * https://github.com/TelegramMessenger/Telegram-Android
 * Pinned upstream commit: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Copyright (C) Telegram contributors.
 * Licensed under GPL-2.0-or-later; see telegram-port/vendor/Telegram-Android/LICENSE.
 */
package com.amz.messenger

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Reproduces Telegram's asymmetric grouped-message silhouette in Compose:
 * large outer corners, compact corners where adjacent messages touch, and
 * a small curved tail on the final text bubble in a message group.
 *
 * Telegram's original MessageDrawable also supports cached backgrounds,
 * animated gradients, wallpaper shaders and partial list-cell clipping.
 * Those View-specific features intentionally remain in Telegram; this shape
 * ports only the independent path geometry used by Rozhinagram's Compose UI.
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
        val left = with(density) { 2.dp.toPx() }
        val right = size.width - left
        val top = with(density) { 2.dp.toPx() }
        val bottom = size.height - top
        val outerRadius = with(density) { 17.dp.toPx() }
        val nearRadius = with(density) { 6.dp.toPx() }
        val tailInset = if (hasTail && lastInGroup) with(density) { 8.dp.toPx() } else 0f
        val tailTipInset = with(density) { 2.dp.toPx() }
        val tailHeight = with(density) { 11.dp.toPx() }

        val topNearRadius = if (firstInGroup) outerRadius else nearRadius
        val bottomNearRadius = if (lastInGroup) outerRadius else nearRadius
        val topLeftRadius = if (outgoing) outerRadius else topNearRadius
        val topRightRadius = if (outgoing) topNearRadius else outerRadius
        val bottomLeftRadius = if (outgoing) outerRadius else bottomNearRadius
        val bottomRightRadius = if (outgoing) bottomNearRadius else outerRadius

        val maxRadius = minOf(size.width / 2f, size.height / 2f)
        val tl = topLeftRadius.coerceAtMost(maxRadius)
        val tr = topRightRadius.coerceAtMost(maxRadius)
        val bl = bottomLeftRadius.coerceAtMost(maxRadius)
        val br = bottomRightRadius.coerceAtMost(maxRadius)

        if (outgoing) {
            path.moveTo(left + bl, bottom)
            if (hasTail && lastInGroup) {
                val baseX = (right - tailInset).coerceAtLeast(left + bl)
                path.lineTo(baseX, bottom)
                path.cubicTo(
                    right - with(density) { 5.dp.toPx() }, bottom,
                    right - tailTipInset, bottom,
                    right - tailTipInset, bottom
                )
                path.cubicTo(
                    right - with(density) { 1.dp.toPx() }, bottom - with(density) { 4.dp.toPx() },
                    right - tailInset, bottom - with(density) { 7.dp.toPx() },
                    right - tailInset, bottom - tailHeight
                )
                path.lineTo(right - tailInset, top + tr)
            } else {
                path.lineTo(right - br, bottom)
                path.quadraticTo(right, bottom, right, bottom - br)
                path.lineTo(right, top + tr)
            }
            path.quadraticTo(right - tailInset, top, right - tailInset - tr, top)
            path.lineTo(left + tl, top)
            path.quadraticTo(left, top, left, top + tl)
            path.lineTo(left, bottom - bl)
            path.quadraticTo(left, bottom, left + bl, bottom)
        } else {
            path.moveTo(left + (if (hasTail && lastInGroup) tailInset else 0f), bottom)
            path.lineTo(right - br, bottom)
            path.quadraticTo(right, bottom, right, bottom - br)
            path.lineTo(right, top + tr)
            path.quadraticTo(right, top, right - tr, top)
            val bubbleLeft = left + tailInset
            path.lineTo(bubbleLeft + tl, top)
            path.quadraticTo(bubbleLeft, top, bubbleLeft, top + tl)
            if (hasTail && lastInGroup) {
                path.lineTo(left + tailInset, bottom - tailHeight)
                path.cubicTo(
                    left + tailInset, bottom - with(density) { 7.dp.toPx() },
                    left + with(density) { 1.dp.toPx() }, bottom - with(density) { 4.dp.toPx() },
                    left + tailTipInset, bottom
                )
                path.cubicTo(
                    left + with(density) { 5.dp.toPx() }, bottom,
                    left + tailInset - with(density) { 1.dp.toPx() }, bottom,
                    left + tailInset, bottom
                )
            } else {
                path.lineTo(left, bottom - bl)
                path.quadraticTo(left, bottom, left + bl, bottom)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}
