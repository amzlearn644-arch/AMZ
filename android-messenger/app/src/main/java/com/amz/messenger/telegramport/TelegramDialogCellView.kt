package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.target.ImageViewTarget
import com.amz.messenger.MessageStatusStore
import com.amz.messenger.data.ConversationItem
import com.amz.messenger.data.MessageDeliveryStatus
import com.amz.messenger.messengerTime

/**
 * Native View dialog cell for the RecyclerView adapter.
 *
 * Layout measurements and information hierarchy follow Telegram Android's
 * DialogCell (avatar start=11dp, message start=72dp, default row=70dp).
 * Telegram's full DialogCell is intentionally not imported because it is
 * coupled to MessagesController/TLRPC/Theme and MTProto account objects.
 * This view consumes only Rozhinagram's Supabase ConversationItem.
 */
class TelegramDialogCellView(context: Context) : LinearLayout(context) {
    private val avatarSize = dp(55)
    private val avatarFrame = FrameLayout(context)
    private val avatar = ImageView(context)
    private val initials = TextView(context)
    private val selectedMark = TextView(context)
    private val title = TextView(context)
    private val verified = TextView(context)
    private val muted = TextView(context)
    private val delivery = TextView(context)
    private val preview = TextView(context)
    private val time = TextView(context)
    private val unread = TextView(context)
    private val contentColumn = LinearLayout(context)
    private val nameRow = LinearLayout(context)
    private val previewRow = LinearLayout(context)
    private val trailingColumn = LinearLayout(context)
    private val divider = View(context)
    private var boundItem: ConversationItem? = null
    private var boundUserId: String = ""
    private var boundColors: TelegramDialogCellColors? = null
    private val statusListener: (String) -> Unit = { messageId ->
        if (boundItem?.lastMessage?.id == messageId) post { updateDeliveryIndicator() }
    }

    init {
        orientation = VERTICAL
        ViewCompat.setLayoutDirection(this, ViewCompat.LAYOUT_DIRECTION_LOCALE)
        isClickable = true
        isFocusable = true

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(5), dp(11), dp(5))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(70))
            ViewCompat.setLayoutDirection(this, ViewCompat.LAYOUT_DIRECTION_LOCALE)
        }

        avatarFrame.layoutParams = LayoutParams(avatarSize, avatarSize)
        avatar.scaleType = ImageView.ScaleType.CENTER_CROP
        avatar.background = circle(Color.rgb(55, 105, 139))
        avatar.clipToOutline = true
        avatar.layoutParams = FrameLayout.LayoutParams(avatarSize, avatarSize)
        initials.apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(avatarSize, avatarSize)
        }
        selectedMark.apply {
            gravity = Gravity.CENTER
            text = "✓"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = circle(0xFF3390EC.toInt())
            visibility = GONE
            layoutParams = FrameLayout.LayoutParams(avatarSize, avatarSize)
        }
        avatarFrame.addView(avatar)
        avatarFrame.addView(initials)
        avatarFrame.addView(selectedMark)
        row.addView(avatarFrame)

        contentColumn.apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(11)
            }
        }
        nameRow.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        title.apply {
            textSize = 16f
            setTextColor(Color.BLACK)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        verified.apply {
            text = "✓"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            visibility = GONE
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(3)
            }
        }
        muted.apply {
            text = "🔕"
            textSize = 11f
            visibility = GONE
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4)
            }
        }
        nameRow.addView(title)
        nameRow.addView(verified)
        nameRow.addView(muted)

        previewRow.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        delivery.apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            visibility = GONE
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(3)
            }
        }
        preview.apply {
            textSize = 14f
            setTextColor(0xFF8A8A8A.toInt())
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        previewRow.addView(delivery)
        previewRow.addView(preview)
        contentColumn.addView(nameRow)
        contentColumn.addView(previewRow)
        row.addView(contentColumn)

        trailingColumn.apply {
            minimumWidth = dp(34)
            orientation = VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(8)
            }
        }
        time.apply {
            textSize = 11f
            setTextColor(0xFF8A8A8A.toInt())
            maxLines = 1
        }
        unread.apply {
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = GONE
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        trailingColumn.addView(time)
        trailingColumn.addView(unread)
        row.addView(trailingColumn)
        addView(row)

        divider.apply {
            setBackgroundColor(0x1F888888)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(72)
                marginEnd = dp(11)
            }
        }
        addView(divider)
    }

    fun bind(
        item: ConversationItem,
        userId: String,
        selected: Boolean,
        colors: TelegramDialogCellColors,
        onClick: () -> Unit,
        onLongClick: () -> Unit
    ) {
        boundItem = item
        boundUserId = userId
        boundColors = colors
        val message = item.lastMessage

        title.text = item.title
        title.setTextColor(colors.primaryText)
        verified.visibility = if (item.conversation.isVerified) VISIBLE else GONE
        verified.setTextColor(colors.accent)
        muted.visibility = if (item.muted) VISIBLE else GONE

        preview.text = message?.let(::previewText) ?: item.subtitle
        preview.setTextColor(colors.secondaryText)

        updateDeliveryIndicator()

        time.text = message?.createdAt?.let(::messengerTime).orEmpty()
        time.setTextColor(if (item.unreadCount > 0) colors.accent else colors.secondaryText)

        if (item.unreadCount > 0) {
            unread.visibility = VISIBLE
            unread.text = if (item.unreadCount > 999) "999+" else persianDigits(item.unreadCount.toString())
            unread.background = circle(if (item.muted) 0xFF78838D.toInt() else colors.accent)
        } else {
            unread.visibility = GONE
        }

        val palette = intArrayOf(
            0xFF5797D1.toInt(), 0xFF48A6A7.toInt(), 0xFF8E85D5.toInt(),
            0xFFCB8B55.toInt(), 0xFFCF6E87.toInt(), 0xFF5DAD83.toInt()
        )
        val initial = item.title.trim().firstOrNull()?.toString().orEmpty()
        initials.text = initial
        initials.background = circle(palette[Math.floorMod(item.title.hashCode(), palette.size)])
        if (selected) {
            avatar.visibility = INVISIBLE
            initials.visibility = INVISIBLE
            selectedMark.visibility = VISIBLE
        } else {
            selectedMark.visibility = GONE
            val url = item.avatarUrl
            if (url.isNullOrBlank()) {
                avatar.visibility = INVISIBLE
                initials.visibility = VISIBLE
            } else {
                avatar.visibility = VISIBLE
                initials.visibility = INVISIBLE
                avatar.setImageDrawable(null)
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .target(ImageViewTarget(avatar))
                    .build()
                SingletonImageLoader.get(context).enqueue(request)
            }
        }

        setBackgroundColor(if (selected) colors.selectedBackground else colors.background)
        contentDescription = buildString {
            append(item.title)
            append(", ")
            append(preview.text)
            if (item.unreadCount > 0) append(", ${item.unreadCount} unread")
        }
        setOnClickListener { onClick() }
        setOnLongClickListener {
            onLongClick()
            true
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        MessageStatusStore.addListener(statusListener)
        updateDeliveryIndicator()
    }

    override fun onDetachedFromWindow() {
        MessageStatusStore.removeListener(statusListener)
        super.onDetachedFromWindow()
    }

    private fun updateDeliveryIndicator() {
        val item = boundItem ?: return
        val colors = boundColors ?: return
        val message = item.lastMessage
        val outgoing = message?.senderId == boundUserId
        delivery.visibility = if (outgoing) VISIBLE else GONE
        if (outgoing && message != null) {
            val status = MessageStatusStore.status(message.id, item.lastMessageStatus)
            delivery.text = when (status) {
                MessageDeliveryStatus.SENDING -> "◷"
                MessageDeliveryStatus.SENT -> "✓"
                MessageDeliveryStatus.DELIVERED, MessageDeliveryStatus.READ -> "✓✓"
            }
            delivery.setTextColor(if (status == MessageDeliveryStatus.READ) 0xFF4DA6E8.toInt() else colors.secondaryText)
        }
    }

    private fun previewText(message: com.amz.messenger.data.ChatMessage): String = when {
        message.deletedAt != null -> "این پیام حذف شد"
        message.messageType == "image" -> "تصویر"
        message.messageType == "gif" -> "GIF"
        message.messageType == "video" -> "ویدئو"
        message.messageType == "voice" -> "پیام صوتی"
        message.messageType == "file" -> message.attachmentName ?: "فایل"
        message.messageType == "poll" -> "نظرسنجی: " + message.body
        else -> message.body
    }

    private fun persianDigits(value: String): String = value.map { ch ->
        if (ch in '0'..'9') ('۰'.code + (ch.code - '0'.code)).toChar() else ch
    }.joinToString("")

    private fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}

data class TelegramDialogCellColors(
    val primaryText: Int,
    val secondaryText: Int,
    val accent: Int,
    val selectedBackground: Int,
    val background: Int
)
