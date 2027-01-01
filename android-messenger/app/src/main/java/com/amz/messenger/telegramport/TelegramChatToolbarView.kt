package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.target.ImageViewTarget
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.ui.Components.ButtonBounce

/**
 * Native Telegram-like chat toolbar hosted by the Supabase-backed chat screen.
 * The action bar is a real Android View hierarchy; its callbacks continue to
 * invoke Rozhinagram's existing chat/profile/search/menu actions.
 */
class TelegramChatToolbarView(context: Context) : LinearLayout(context) {
    private val back = BounceToolbarButton(context, android.R.drawable.ic_media_previous, "بازگشت")
    private val avatar = ImageView(context)
    private val avatarFallback = TextView(context)
    private val avatarFrame = FrameLayout(context)
    private val title = TextView(context)
    private val subtitle = TextView(context)
    private val titleColumn = LinearLayout(context)
    private val actions = LinearLayout(context)
    private var boundAvatarUrl: String? = null
    private var callbacks = Callbacks()

    data class Callbacks(
        val onBack: () -> Unit = {},
        val onOpenProfile: () -> Unit = {},
        val onMembers: () -> Unit = {},
        val onSearch: () -> Unit = {},
        val onMore: () -> Unit = {},
        val onCopy: () -> Unit = {},
        val onReply: () -> Unit = {},
        val onForward: () -> Unit = {},
        val onDelete: () -> Unit = {},
        val onClearSelection: () -> Unit = {}
    )

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(64))
        setPadding(0, dp(3), 0, dp(3))
        setBackgroundColor(backgroundColor(context))
        layoutDirection = if (LocaleController.isRTL) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        back.setOnClickListener { callbacks.onBack() }
        addView(back, LayoutParams(dp(52), dp(56)))

        avatarFrame.layoutParams = LayoutParams(dp(42), dp(42))
        avatar.scaleType = ImageView.ScaleType.CENTER_CROP
        avatar.background = circle(0xFF5288C1.toInt())
        avatar.clipToOutline = true
        avatar.layoutParams = FrameLayout.LayoutParams(dp(42), dp(42))
        avatarFallback.apply {
            gravity = Gravity.CENTER
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = circle(0xFF5288C1.toInt())
            layoutParams = FrameLayout.LayoutParams(dp(42), dp(42))
        }
        avatarFrame.addView(avatar)
        avatarFrame.addView(avatarFallback)
        avatarFrame.setOnClickListener { callbacks.onOpenProfile() }
        addView(avatarFrame, LayoutParams(dp(42), dp(42)))

        titleColumn.apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(10)
                marginEnd = dp(4)
            }
            setOnClickListener { callbacks.onOpenProfile() }
        }
        title.apply {
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(textColor(context))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        subtitle.apply {
            textSize = 11f
            setTextColor(0xFF8FA3B5.toInt())
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        titleColumn.addView(title)
        titleColumn.addView(subtitle)
        addView(titleColumn)

        actions.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addView(actions, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(View(context).apply { setBackgroundColor(0x22888888) },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1)).apply { gravity = Gravity.BOTTOM })
    }

    fun bind(
        titleText: String,
        subtitleText: String,
        avatarUrl: String?,
        statusColor: Int,
        selectedCount: Int,
        showMembers: Boolean,
        callbacks: Callbacks
    ) {
        this.callbacks = callbacks
        back.bindIcon(android.R.drawable.ic_media_previous, if (selectedCount > 0) "لغو انتخاب" else "بازگشت")
        back.setOnClickListener {
            if (selectedCount > 0) callbacks.onClearSelection() else callbacks.onBack()
        }

        if (selectedCount > 0) {
            avatarFrame.visibility = GONE
            titleColumn.layoutParams = (titleColumn.layoutParams as LayoutParams).apply {
                marginStart = dp(8)
            }
            title.text = "$selectedCount پیام انتخاب‌شده"
            subtitle.text = ""
            subtitle.visibility = GONE
            titleColumn.setOnClickListener(null)
            actions.removeAllViews()
            addAction(R.drawable.ic_tg_copy, "کپی", callbacks.onCopy)
            addAction(R.drawable.ic_tg_reply, "پاسخ", callbacks.onReply)
            addAction(R.drawable.ic_tg_forward, "فوروارد", callbacks.onForward)
            addAction(R.drawable.ic_tg_delete, "حذف", callbacks.onDelete)
            addAction(R.drawable.ic_tg_close, "لغو انتخاب", callbacks.onClearSelection)
            return
        }

        avatarFrame.visibility = VISIBLE
        subtitle.visibility = VISIBLE
        title.text = titleText
        subtitle.text = subtitleText
        subtitle.setTextColor(statusColor)
        title.setTextColor(textColor(context))
        titleColumn.setOnClickListener { callbacks.onOpenProfile() }
        avatarFallback.text = titleText.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "R"

        if (avatarUrl != boundAvatarUrl) {
            boundAvatarUrl = avatarUrl
            avatar.setImageDrawable(null)
            if (avatarUrl.isNullOrBlank()) {
                avatar.visibility = INVISIBLE
                avatarFallback.visibility = VISIBLE
            } else {
                avatar.visibility = VISIBLE
                avatarFallback.visibility = INVISIBLE
                SingletonImageLoader.get(context).enqueue(
                    ImageRequest.Builder(context).data(avatarUrl).target(ImageViewTarget(avatar)).build()
                )
            }
        }

        actions.removeAllViews()
        if (showMembers) addAction(R.drawable.ic_tg_members, "اعضا", callbacks.onMembers)
        addAction(R.drawable.ic_tg_search, "جستجو", callbacks.onSearch)
        addAction(R.drawable.ic_tg_more, "بیشتر", callbacks.onMore)
    }

    private fun addAction(icon: Int, description: String, onClick: () -> Unit) {
        val button = BounceToolbarButton(context, icon, description)
        button.setOnClickListener { onClick() }
        actions.addView(button, LayoutParams(dp(44), dp(52)))
    }

    private class BounceToolbarButton(context: Context, icon: Int, description: String) : FrameLayout(context) {
        private val image = ImageView(context)
        private val bounce = ButtonBounce(this)
        init {
            isClickable = true
            isFocusable = true
            image.scaleType = ImageView.ScaleType.CENTER
            image.layoutParams = LayoutParams(dp(context, 24), dp(context, 24), Gravity.CENTER)
            addView(image)
            contentDescription = description
            bindIcon(icon, description)
        }
        fun bindIcon(icon: Int, description: String) {
            image.setImageResource(icon)
            ImageViewCompat.setImageTintList(image, android.content.res.ColorStateList.valueOf(textColor(context)))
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
            val save = canvas.save()
            val scale = bounce.getScale(.15f)
            canvas.scale(scale, scale, width / 2f, height / 2f)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)
        }
    }

    private fun circle(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    private fun dp(v: Int) = AndroidUtilities.dp(v)

    companion object {
        private fun dp(context: Context, v: Int) = AndroidUtilities.dp(v)
        private fun backgroundColor(context: Context): Int {
            val dark = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE).getBoolean("dark_theme", true)
            return if (dark) 0xFF17212B.toInt() else Color.WHITE
        }
        private fun textColor(context: Context): Int {
            val dark = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE).getBoolean("dark_theme", true)
            return if (dark) Color.WHITE else 0xFF222222.toInt()
        }
    }
}
