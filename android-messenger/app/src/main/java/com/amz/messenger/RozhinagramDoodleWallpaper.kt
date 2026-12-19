package com.amz.messenger

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Telegram-inspired repeating chat doodle wallpaper.
 * Draws a subtle, lightweight pattern directly on the canvas (no network images).
 */
fun Modifier.rozhinagramDoodleWallpaper(baseColor: Color): Modifier = drawBehind {
    drawRect(baseColor)
    val ink = if (baseColor.red * .2126f + baseColor.green * .7152f + baseColor.blue * .0722f > .48f) {
        Color(0xFF263746).copy(alpha = .15f)
    } else {
        Color(0xFFDCEAF4).copy(alpha = .13f)
    }
    val step = 164.dp.toPx()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink.toArgb()
        textSize = 15.dp.toPx()
        style = Paint.Style.FILL
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 1.35.dp.toPx()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    drawIntoCanvas { composeCanvas ->
        val canvas = composeCanvas.nativeCanvas
        val outer = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        var row = 0
        var y = -step
        while (y < size.height + step) {
            var col = 0
            var x = -step
            while (x < size.width + step) {
                val save = canvas.save()
                val cx = x + step * .5f
                val cy = y + step * .5f
                canvas.rotate(if ((row + col) % 2 == 0) -13f else 11f, cx, cy)
                canvas.drawText(if ((row + col) % 2 == 0) "π  ∑  √x  E=mc²" else "∫ dx  •  F=ma", x + 12f, y + 25f, textPaint)

                when ((row * 3 + col) % 5) {
                    0 -> {
                        canvas.drawText("a² + b² = c²", x + 24f, y + 52f, textPaint)
                        canvas.drawText("x² + y²", x + 32f, y + 72f, textPaint)
                        canvas.drawCircle(x + 105f, y + 105f, 17f, linePaint)
                        canvas.drawLine(x + 84f, y + 105f, x + 126f, y + 105f, linePaint)
                    }
                    1 -> {
                        canvas.drawCircle(x + 82f, y + 86f, 19f, linePaint)
                        canvas.drawOval(RectF(x + 53f, y + 75f, x + 111f, y + 97f), linePaint)
                        canvas.drawCircle(x + 82f, y + 86f, 3f, linePaint)
                        canvas.drawText("∞", x + 22f, y + 42f, textPaint)
                    }
                    2 -> {
                        // Small hand-drawn rocket.
                        val rocket = android.graphics.Path().apply {
                            moveTo(x + 82f, y + 48f)
                            quadTo(x + 112f, y + 73f, x + 91f, y + 112f)
                            lineTo(x + 72f, y + 112f)
                            quadTo(x + 52f, y + 73f, x + 82f, y + 48f)
                        }
                        canvas.drawPath(rocket, linePaint)
                        canvas.drawCircle(x + 82f, y + 77f, 7f, linePaint)
                        canvas.drawLine(x + 72f, y + 105f, x + 59f, y + 121f, linePaint)
                        canvas.drawLine(x + 91f, y + 105f, x + 104f, y + 121f, linePaint)
                        canvas.drawLine(x + 76f, y + 115f, x + 82f, y + 132f, linePaint)
                        canvas.drawLine(x + 88f, y + 115f, x + 82f, y + 132f, linePaint)
                    }
                    3 -> {
                        // Astronaut helmet and shoulders.
                        canvas.drawCircle(x + 82f, y + 72f, 23f, linePaint)
                        canvas.drawRoundRect(RectF(x + 68f, y + 63f, x + 96f, y + 81f), 7f, 7f, linePaint)
                        canvas.drawArc(RectF(x + 53f, y + 91f, x + 111f, y + 139f), 190f, 160f, false, linePaint)
                        canvas.drawText("✦", x + 20f, y + 47f, textPaint)
                    }
                    else -> {
                        canvas.drawLine(x + 82f, y + 38f, x + 82f, y + 66f, linePaint)
                        canvas.drawLine(x + 68f, y + 52f, x + 96f, y + 52f, linePaint)
                        canvas.drawLine(x + 72f, y + 42f, x + 92f, y + 62f, linePaint)
                        canvas.drawLine(x + 92f, y + 42f, x + 72f, y + 62f, linePaint)
                        canvas.drawText("x²  •  Δ  •  θ", x + 20f, y + 113f, textPaint)
                    }
                }
                canvas.restoreToCount(save)
                x += step
                col++
            }
            y += step
            row++
        }
        canvas.restoreToCount(outer)
    }
}
