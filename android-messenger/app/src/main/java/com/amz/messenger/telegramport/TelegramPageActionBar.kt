package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import com.amz.messenger.R
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.ui.Components.ButtonBounce

/**
 * Native Telegram ActionBar pattern for nested account/settings screens.
 * The page content and callbacks stay in the Rozhinagram app layer.
 */
class TelegramPageActionBar(context: Context) : LinearLayout(context) {
    private val back = FrameLayout(context)
    private val backIcon = ImageView(context)
    private val bounce = ButtonBounce(back)
    private val titleView = TextView(context)
    private var onBack: () -> Unit = {}

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(56))
        setPadding(0, 0, dp(12), 0)
        val dark = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getBoolean("dark_theme", true)
        setBackgroundColor(if (dark) 0xFF17212B.toInt() else Color.WHITE)

        back.isClickable = true
        back.isFocusable = true
        back.contentDescription = "بازگشت"
        backIcon.setImageResource(R.drawable.ic_tg_back)
        backIcon.scaleType = ImageView.ScaleType.CENTER
        ImageViewCompat.setImageTintList(
            backIcon,
            android.content.res.ColorStateList.valueOf(if (dark) Color.WHITE else 0xFF202124.toInt())
        )
        back.addView(backIcon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        back.setOnClickListener { onBack() }
        addView(back, LayoutParams(dp(56), dp(56)))

        titleView.apply {
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (dark) Color.WHITE else 0xFF202124.toInt())
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
        }
        addView(titleView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        layoutDirection = if (LocaleController.isRTL) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
    }

    fun bind(title: String, onBack: () -> Unit) {
        titleView.text = title
        this.onBack = onBack
        back.setOnClickListener { this.onBack() }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && event.x <= dp(56)) bounce.setPressed(true)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) bounce.setPressed(false)
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        val save = canvas.save()
        val scale = bounce.getScale(.15f)
        canvas.scale(scale, scale, dp(28).toFloat(), height / 2f)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    private fun dp(value: Int) = AndroidUtilities.dp(value)
}
