package com.amz.messenger.telegramport

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import org.telegram.ui.Components.ButtonBounce

/**
 * Native Android action button. Its press/release animation is the upstream
 * Telegram Android ButtonBounce implementation; Compose only hosts the View.
 */
@Composable
fun TelegramBounceIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    @ColorInt tint: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val currentClick = rememberUpdatedState(onClick)
    AndroidView(
        modifier = modifier,
        factory = {
            TelegramBounceIconButtonView(it).apply {
                setOnClickListener { currentClick.value.invoke() }
                bind(iconRes, contentDescription, tint)
            }
        },
        update = {
            it.bind(iconRes, contentDescription, tint)
            it.setOnClickListener { currentClick.value.invoke() }
        }
    )
}

private class TelegramBounceIconButtonView(context: Context) : FrameLayout(context) {
    private val icon = ImageView(context)
    private val bounce = ButtonBounce(this)

    init {
        val size = (24f * resources.displayMetrics.density + .5f).toInt()
        addView(icon, LayoutParams(size, size, Gravity.CENTER))
        isClickable = true
        isFocusable = true
        val value = TypedValue()
        if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
            foreground = ContextCompat.getDrawable(context, value.resourceId)
        }
        contentDescription = null
    }

    fun bind(@DrawableRes iconRes: Int, description: String, @ColorInt tint: Int) {
        icon.setImageResource(iconRes)
        ImageViewCompat.setImageTintList(icon, android.content.res.ColorStateList.valueOf(tint))
        contentDescription = description
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> bounce.setPressed(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> bounce.setPressed(false)
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        val scale = bounce.getScale(.15f)
        val save = canvas.save()
        canvas.scale(scale, scale, width / 2f, height / 2f)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }
}
