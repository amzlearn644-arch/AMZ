package com.amz.messenger

import android.graphics.Paint
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * A light, repeating mathematical chat wallpaper inspired by classic messenger
 * doodle backgrounds. It deliberately contains equations and abstract geometry
 * only (no rockets, astronauts, people, or character illustrations).
 */
fun Modifier.rozhinagramDoodleWallpaper(baseColor: Color): Modifier = drawBehind {
    drawRect(baseColor)
    val luminance = baseColor.red * .2126f + baseColor.green * .7152f + baseColor.blue * .0722f
    val ink = if (luminance > .48f) {
        Color(0xFF263746).copy(alpha = .115f)
    } else {
        Color(0xFFDCEAF4).copy(alpha = .105f)
    }
    val stepX = 174.dp.toPx()
    val stepY = 154.dp.toPx()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink.toArgb()
        textSize = 14.dp.toPx()
        style = Paint.Style.FILL
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    }
    val smallPaint = Paint(textPaint).apply { textSize = 11.dp.toPx() }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 1.15.dp.toPx()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    val equations = arrayOf(
        "π  ∑  √x  E = mc²",
        "∫ f(x) dx",
        "a² + b² = c²",
        "x² + y² = r²",
        "F = ma",
        "Δx · Δp ≥ ℏ/2",
        "eⁱπ + 1 = 0",
        "lim  f(x)",
        "sin²θ + cos²θ = 1",
        "λ = h / p",
        "∂²u / ∂t²",
        "∞  ∇  θ  ∴"
    )

    drawIntoCanvas { composeCanvas ->
        val canvas = composeCanvas.nativeCanvas
        val outer = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        var row = 0
        var y = -stepY
        while (y < size.height + stepY) {
            var col = 0
            var x = -stepX
            while (x < size.width + stepX) {
                val index = Math.floorMod(row * 7 + col * 3, equations.size)
                val cx = x + stepX * .5f
                val cy = y + stepY * .5f
                val cell = canvas.save()
                canvas.rotate(if ((row + col) % 2 == 0) -10f else 8f, cx, cy)

                canvas.drawText(equations[index], x + 10f, y + 27f, textPaint)
                canvas.drawText(equations[(index + 4) % equations.size], x + 22f, y + 57f, smallPaint)
                canvas.drawText(equations[(index + 8) % equations.size], x + 14f, y + 126f, smallPaint)

                when ((row + col) % 6) {
                    0 -> {
                        canvas.drawCircle(x + 126f, y + 91f, 17f, linePaint)
                        canvas.drawLine(x + 105f, y + 91f, x + 147f, y + 91f, linePaint)
                        canvas.drawLine(x + 126f, y + 70f, x + 126f, y + 112f, linePaint)
                    }
                    1 -> {
                        canvas.drawOval(x + 103f, y + 72f, x + 151f, y + 108f, linePaint)
                        canvas.drawLine(x + 103f, y + 90f, x + 151f, y + 90f, linePaint)
                    }
                    2 -> {
                        canvas.drawLine(x + 112f, y + 72f, x + 146f, y + 108f, linePaint)
                        canvas.drawLine(x + 146f, y + 72f, x + 112f, y + 108f, linePaint)
                        canvas.drawCircle(x + 129f, y + 90f, 23f, linePaint)
                    }
                    3 -> {
                        canvas.drawLine(x + 108f, y + 104f, x + 130f, y + 68f, linePaint)
                        canvas.drawLine(x + 130f, y + 68f, x + 151f, y + 104f, linePaint)
                        canvas.drawLine(x + 108f, y + 104f, x + 151f, y + 104f, linePaint)
                    }
                    4 -> {
                        canvas.drawArc(x + 105f, y + 70f, x + 151f, y + 116f, 205f, 270f, false, linePaint)
                        canvas.drawCircle(x + 128f, y + 93f, 2.5f, linePaint)
                    }
                    else -> {
                        canvas.drawRoundRect(x + 105f, y + 73f, x + 151f, y + 107f, 8f, 8f, linePaint)
                        canvas.drawLine(x + 128f, y + 73f, x + 128f, y + 107f, linePaint)
                    }
                }
                canvas.restoreToCount(cell)
                x += stepX
                col++
            }
            y += stepY
            row++
        }
        canvas.restoreToCount(outer)
    }
}
