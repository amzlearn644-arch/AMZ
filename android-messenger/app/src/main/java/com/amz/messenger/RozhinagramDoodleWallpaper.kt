package com.amz.messenger

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Telegram-inspired chat doodle wallpaper: light hand-drawn everyday objects,
 * arranged as a repeating pattern. This is an original vector pattern, not a
 * copied Telegram wallpaper file.
 */
fun Modifier.rozhinagramDoodleWallpaper(baseColor: Color): Modifier = drawBehind {
    drawRect(baseColor)
    val luminance = baseColor.red * .2126f + baseColor.green * .7152f + baseColor.blue * .0722f
    val ink = if (luminance > .48f) Color(0xFF263746).copy(alpha = .105f)
        else Color(0xFFDCEAF4).copy(alpha = .12f)
    val stepX = 124.dp.toPx()
    val stepY = 112.dp.toPx()
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
        var y = -stepY
        while (y < size.height + stepY) {
            var col = 0
            var x = -stepX
            while (x < size.width + stepX) {
                val type = Math.floorMod(row * 7 + col * 11, 16)
                val cx = x + stepX * .5f
                val cy = y + stepY * .5f
                val rotation = ((row * 13 + col * 17) % 25 - 12).toFloat()
                val cell = canvas.save()
                canvas.rotate(rotation, cx, cy)
                canvas.translate(cx, cy)
                drawDoodle(canvas, type, 30.dp.toPx(), line)
                canvas.restoreToCount(cell)

                // Small secondary marks give the pattern the loose, playful density
                // of a messenger wallpaper without making the chat hard to read.
                val small = canvas.save()
                canvas.rotate(-rotation * .65f, x + stepX * .18f, y + stepY * .78f)
                canvas.translate(x + stepX * .18f, y + stepY * .78f)
                drawDoodle(canvas, (type + 5) % 16, 15.dp.toPx(), line)
                canvas.restoreToCount(small)

                x += stepX
                col++
            }
            y += stepY
            row++
        }
        canvas.restoreToCount(outer)
    }
}

private fun drawDoodle(canvas: Canvas, type: Int, s: Float, paint: Paint) {
    val r = s * .42f
    val rect = RectF(-r, -r, r, r)
    when (type) {
        0 -> { // smiling face
            canvas.drawCircle(0f, 0f, r, paint)
            canvas.drawCircle(-s * .15f, -s * .10f, s * .035f, paint)
            canvas.drawCircle(s * .15f, -s * .10f, s * .035f, paint)
            canvas.drawArc(RectF(-s * .20f, -s * .04f, s * .20f, s * .25f), 12f, 156f, false, paint)
        }
        1 -> { // heart
            val p = Path().apply {
                moveTo(0f, s * .34f)
                cubicTo(-s * .18f, s * .14f, -s * .52f, -s * .06f, -s * .39f, -s * .31f)
                cubicTo(-s * .28f, -s * .52f, -s * .06f, -s * .45f, 0f, -s * .27f)
                cubicTo(s * .08f, -s * .48f, s * .32f, -s * .50f, s * .42f, -s * .29f)
                cubicTo(s * .55f, -s * .02f, s * .18f, s * .17f, 0f, s * .34f)
            }
            canvas.drawPath(p, paint)
        }
        2 -> { // star
            val p = Path()
            for (i in 0 until 10) {
                val angle = (-Math.PI / 2.0) + i * Math.PI / 5.0
                val radius = if (i % 2 == 0) r else r * .43f
                val px = (kotlin.math.cos(angle) * radius).toFloat()
                val py = (kotlin.math.sin(angle) * radius).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            canvas.drawPath(p, paint)
        }
        3 -> { // chat bubble
            canvas.drawRoundRect(RectF(-r, -s * .30f, r, s * .22f), s * .10f, s * .10f, paint)
            val p = Path().apply { moveTo(-s * .12f, s * .22f); lineTo(-s * .25f, s * .39f); lineTo(s * .10f, s * .22f) }
            canvas.drawPath(p, paint)
            canvas.drawCircle(-s * .18f, -s * .04f, s * .025f, paint)
            canvas.drawCircle(0f, -s * .04f, s * .025f, paint)
            canvas.drawCircle(s * .18f, -s * .04f, s * .025f, paint)
        }
        4 -> { // headphones
            canvas.drawArc(RectF(-s * .34f, -s * .39f, s * .34f, s * .36f), 180f, 180f, false, paint)
            canvas.drawRoundRect(RectF(-s * .40f, -s * .02f, -s * .22f, s * .30f), s * .07f, s * .07f, paint)
            canvas.drawRoundRect(RectF(s * .22f, -s * .02f, s * .40f, s * .30f), s * .07f, s * .07f, paint)
        }
        5 -> { // camera
            canvas.drawRoundRect(RectF(-s * .43f, -s * .25f, s * .43f, s * .30f), s * .09f, s * .09f, paint)
            canvas.drawRoundRect(RectF(-s * .22f, -s * .36f, s * .02f, -s * .23f), s * .04f, s * .04f, paint)
            canvas.drawCircle(s * .08f, s * .02f, s * .16f, paint)
            canvas.drawCircle(s * .08f, s * .02f, s * .07f, paint)
        }
        6 -> { // coffee cup
            canvas.drawRoundRect(RectF(-s * .30f, -s * .12f, s * .23f, s * .30f), s * .04f, s * .04f, paint)
            canvas.drawArc(RectF(s * .12f, -s * .08f, s * .43f, s * .23f), -90f, 180f, false, paint)
            canvas.drawLine(-s * .38f, s * .34f, s * .34f, s * .34f, paint)
            canvas.drawArc(RectF(-s * .18f, -s * .43f, -s * .02f, -s * .17f), 190f, 150f, false, paint)
            canvas.drawArc(RectF(s * .02f, -s * .45f, s * .18f, -s * .17f), 190f, 150f, false, paint)
        }
        7 -> { // music note
            canvas.drawLine(s * .16f, -s * .36f, s * .16f, s * .18f, paint)
            canvas.drawLine(s * .16f, -s * .36f, s * .40f, -s * .28f, paint)
            canvas.drawCircle(-s * .02f, s * .22f, s * .15f, paint)
            canvas.drawCircle(s * .31f, s * .08f, s * .15f, paint)
        }
        8 -> { // sun
            canvas.drawCircle(0f, 0f, s * .20f, paint)
            for (i in 0 until 8) {
                val a = i * (Math.PI / 4.0)
                val x1 = (kotlin.math.cos(a) * s * .30).toFloat()
                val y1 = (kotlin.math.sin(a) * s * .30).toFloat()
                val x2 = (kotlin.math.cos(a) * s * .43).toFloat()
                val y2 = (kotlin.math.sin(a) * s * .43).toFloat()
                canvas.drawLine(x1, y1, x2, y2, paint)
            }
        }
        9 -> { // cloud
            canvas.drawArc(RectF(-s * .40f, -s * .06f, -s * .02f, s * .30f), 180f, 180f, false, paint)
            canvas.drawArc(RectF(-s * .18f, -s * .34f, s * .24f, s * .20f), 190f, 160f, false, paint)
            canvas.drawArc(RectF(s * .02f, -s * .08f, s * .42f, s * .30f), 180f, 180f, false, paint)
            canvas.drawLine(-s * .22f, s * .29f, s * .25f, s * .29f, paint)
        }
        10 -> { // envelope
            canvas.drawRoundRect(rect, s * .05f, s * .05f, paint)
            val p = Path().apply { moveTo(-r, -r * .7f); lineTo(0f, s * .05f); lineTo(r, -r * .7f) }
            canvas.drawPath(p, paint)
        }
        11 -> { // flower
            for (i in 0 until 5) {
                val a = i * (Math.PI * 2.0 / 5.0)
                canvas.drawCircle(
                    (kotlin.math.cos(a) * s * .20).toFloat(),
                    (kotlin.math.sin(a) * s * .20).toFloat(),
                    s * .14f,
                    paint
                )
            }
            canvas.drawCircle(0f, 0f, s * .08f, paint)
        }
        12 -> { // open book
            canvas.drawRoundRect(RectF(-s * .42f, -s * .28f, 0f, s * .31f), s * .04f, s * .04f, paint)
            canvas.drawRoundRect(RectF(0f, -s * .28f, s * .42f, s * .31f), s * .04f, s * .04f, paint)
            canvas.drawLine(0f, -s * .25f, 0f, s * .28f, paint)
            canvas.drawLine(-s * .31f, -s * .08f, -s * .09f, -s * .08f, paint)
            canvas.drawLine(s * .09f, -s * .08f, s * .31f, -s * .08f, paint)
        }
        13 -> { // balloon
            canvas.drawOval(RectF(-s * .28f, -s * .42f, s * .28f, s * .20f), paint)
            canvas.drawLine(0f, s * .20f, s * .06f, s * .36f, paint)
            canvas.drawLine(s * .06f, s * .36f, -s * .02f, s * .43f, paint)
        }
        14 -> { // cat face
            val p = Path().apply {
                moveTo(-s * .34f, -s * .12f); lineTo(-s * .34f, -s * .40f); lineTo(-s * .08f, -s * .27f)
                lineTo(s * .08f, -s * .27f); lineTo(s * .34f, -s * .40f); lineTo(s * .34f, -s * .12f)
                cubicTo(s * .34f, s * .22f, -s * .34f, s * .22f, -s * .34f, -s * .12f)
            }
            canvas.drawPath(p, paint)
            canvas.drawCircle(-s * .13f, -s * .03f, s * .025f, paint)
            canvas.drawCircle(s * .13f, -s * .03f, s * .025f, paint)
            canvas.drawCircle(0f, s * .08f, s * .035f, paint)
            canvas.drawLine(-s * .06f, s * .15f, -s * .25f, s * .18f, paint)
            canvas.drawLine(s * .06f, s * .15f, s * .25f, s * .18f, paint)
        }
        else -> { // phone
            canvas.drawRoundRect(RectF(-s * .25f, -s * .43f, s * .25f, s * .43f), s * .08f, s * .08f, paint)
            canvas.drawLine(-s * .10f, -s * .31f, s * .10f, -s * .31f, paint)
            canvas.drawCircle(0f, s * .32f, s * .035f, paint)
        }
    }
}
