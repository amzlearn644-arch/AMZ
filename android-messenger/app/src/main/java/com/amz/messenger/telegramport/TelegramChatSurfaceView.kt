package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * First native View-based chat-surface cluster for the TGPORT migration.
 *
 * Layout and timeline responsibilities are adapted from Telegram Android's
 * ChatActivity + ChatMessageCell interaction model at pinned revision
 * 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7. This is a clean Rozhinagram
 * implementation; Telegram controllers, MessageObject, TLRPC and networking
 * are intentionally not imported.
 *
 * Copyright and source mapping are recorded in telegram-port/THIRD_PARTY_NOTICES.md.
 */
class TelegramChatSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val titleView = TextView(context)
    private val subtitleView = TextView(context)
    private val recycler = RecyclerView(context)
    private val composer = EditText(context)
    private val sendButton = TextView(context)
    private val adapter = TelegramChatTimelineAdapter { message ->
        onMessageLongPress?.invoke(message)
    }

    private var canSendMessages = true
    private var followLatestAfterSubmit = true

    var onBack: (() -> Unit)? = null
    var onSendText: ((String) -> Unit)? = null
    var onMessageLongPress: ((TelegramPortMessage) -> Unit)? = null

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(resolveThemeColor(android.R.attr.colorBackground, Color.WHITE))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(12), dp(7))
            setBackgroundColor(resolveThemeColor(android.R.attr.colorBackground, Color.WHITE))
        }
        val back = TextView(context).apply {
            text = "‹"
            textSize = 34f
            gravity = Gravity.CENTER
            contentDescription = "بازگشت"
            setTextColor(resolveAccent())
            setOnClickListener { onBack?.invoke() }
        }
        header.addView(back, LayoutParams(dp(42), dp(48)))

        val heading = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titleView.textSize = 16f
        titleView.typeface = Typeface.DEFAULT_BOLD
        titleView.setTextColor(resolveThemeColor(android.R.attr.textColorPrimary, Color.BLACK))
        subtitleView.textSize = 11f
        subtitleView.setTextColor(resolveThemeColor(android.R.attr.textColorSecondary, Color.DKGRAY))
        heading.addView(titleView)
        heading.addView(subtitleView)
        header.addView(heading, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        recycler.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        recycler.adapter = adapter
        recycler.itemAnimator = null
        recycler.setHasFixedSize(false)
        addView(recycler, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val composerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setBackgroundColor(resolveThemeColor(android.R.attr.colorBackground, Color.WHITE))
        }
        composer.setSingleLine(false)
        composer.minLines = 1
        composer.maxLines = 5
        composer.textSize = 15f
        composer.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        composer.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        composer.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        composer.imeOptions = EditorInfo.IME_ACTION_SEND
        composer.hint = "پیام..."
        composer.setPadding(dp(14), dp(10), dp(14), dp(10))
        composer.background = rounded(resolveThemeColor(android.R.attr.colorBackground, Color.WHITE), 24f)
        composerBar.addView(composer, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        sendButton.text = "ارسال"
        sendButton.textSize = 14f
        sendButton.typeface = Typeface.DEFAULT_BOLD
        sendButton.gravity = Gravity.CENTER
        sendButton.setTextColor(resolveAccent())
        sendButton.setPadding(dp(12), dp(10), dp(8), dp(10))
        sendButton.setOnClickListener { dispatchSend() }
        composer.imeOptions = EditorInfo.IME_ACTION_SEND
        composer.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                dispatchSend()
                true
            } else false
        }
        composerBar.addView(sendButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)))
        addView(composerBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun bindConversation(conversation: TelegramPortConversation) {
        titleView.text = conversation.title
        subtitleView.text = conversation.subtitle.orEmpty()
        canSendMessages = conversation.canSendMessages
        composer.isEnabled = canSendMessages
        sendButton.isEnabled = canSendMessages
        sendButton.alpha = if (canSendMessages) 1f else 0.45f
        if (!canSendMessages) composer.hint = "ارسال پیام فقط برای مدیران فعال است"
    }

    fun submitMessages(messages: List<TelegramPortMessage>) {
        val layout = recycler.layoutManager as? LinearLayoutManager
        val last = adapter.itemCount - 1
        val wasNearBottom = last < 0 || layout?.findLastVisibleItemPosition()?.let { it >= last - 2 } != false
        followLatestAfterSubmit = wasNearBottom
        adapter.submitList(messages) {
            if (followLatestAfterSubmit && adapter.itemCount > 0) {
                recycler.scrollToPosition(adapter.itemCount - 1)
            }
        }
    }

    fun setComposerText(text: String) {
        composer.setText(text)
        composer.setSelection(composer.text.length)
    }

    private fun dispatchSend() {
        if (!canSendMessages) return
        val text = composer.text?.toString().orEmpty()
        if (text.isBlank()) return
        onSendText?.invoke(text)
        composer.text?.clear()
    }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp.toInt()).toFloat()
    }

    private fun resolveAccent(): Int = resolveThemeColor(android.R.attr.colorAccent, Color.rgb(45, 135, 235))

    private fun resolveThemeColor(attribute: Int, fallback: Int): Int {
        val value = TypedValue()
        return if (context.theme.resolveAttribute(attribute, value, true)) {
            if (value.resourceId != 0) runCatching { context.getColor(value.resourceId) }.getOrDefault(value.data)
            else value.data
        } else fallback
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}

private class TelegramChatTimelineAdapter(
    private val onLongPress: (TelegramPortMessage) -> Unit
) : ListAdapter<TelegramPortMessage, TelegramChatTimelineAdapter.MessageHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageHolder =
        MessageHolder(parent.context, onLongPress)

    override fun onBindViewHolder(holder: MessageHolder, position: Int) =
        holder.bind(getItem(position))

    class MessageHolder(
        context: Context,
        private val onLongPress: (TelegramPortMessage) -> Unit
    ) : RecyclerView.ViewHolder(FrameLayout(context)) {
        private val root = itemView as FrameLayout
        private val bubble = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 6))
        }
        private val sender = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        private val body = TextView(context).apply {
            textSize = 15f
            setTextColor(resolveColor(context, android.R.attr.textColorPrimary, Color.BLACK))
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        private val footer = TextView(context).apply {
            textSize = 10f
            gravity = Gravity.RIGHT
            setTextColor(resolveColor(context, android.R.attr.textColorSecondary, Color.DKGRAY))
        }
        private val reactions = TextView(context).apply {
            textSize = 11f
            visibility = View.GONE
        }

        init {
            bubble.addView(sender)
            bubble.addView(body)
            bubble.addView(footer)
            bubble.addView(reactions)
            root.addView(bubble, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT
            ))
            root.setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3))
            root.setOnLongClickListener {
                val message = root.tag as? TelegramPortMessage ?: return@setOnLongClickListener false
                onLongPress(message)
                true
            }
        }

        fun bind(message: TelegramPortMessage) {
            root.tag = message
            val outgoing = message.isOutgoing
            val accent = resolveColor(root.context, android.R.attr.colorAccent, Color.rgb(45, 135, 235))
            val surface = resolveColor(root.context, android.R.attr.colorBackground, Color.WHITE)
            val bubbleColor = if (outgoing) blend(accent, Color.WHITE, 0.84f) else blend(surface, Color.BLACK, 0.06f)
            bubble.background = GradientDrawable().apply {
                setColor(bubbleColor)
                cornerRadius = dp(root.context, 17).toFloat()
            }
            (bubble.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.gravity = if (outgoing) Gravity.RIGHT else Gravity.LEFT
                params.width = ViewGroup.LayoutParams.WRAP_CONTENT
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT
                bubble.layoutParams = params
            }
            sender.visibility = if (!outgoing && message.senderName.isNotBlank()) View.VISIBLE else View.GONE
            sender.text = message.senderName
            sender.setTextColor(accent)
            body.text = message.text.ifBlank { message.attachments.firstOrNull()?.displayName ?: "پیوست" }
            body.gravity = if (outgoing) Gravity.RIGHT else Gravity.LEFT
            body.textAlignment = View.TEXT_ALIGNMENT_GRAVITY
            val time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(message.createdAtEpochMs))
            val ticks = when (message.deliveryState) {
                TelegramPortDeliveryState.READ -> "  ✓✓"
                TelegramPortDeliveryState.DELIVERED -> "  ✓✓"
                TelegramPortDeliveryState.SENT -> "  ✓"
                TelegramPortDeliveryState.SENDING -> "  ◷"
                TelegramPortDeliveryState.FAILED -> "  !"
                null -> ""
            }
            footer.text = time + ticks + if (message.edited) "  ویرایش‌شده" else ""
            footer.setTextColor(if (message.deliveryState == TelegramPortDeliveryState.READ) accent else
                resolveColor(root.context, android.R.attr.textColorSecondary, Color.DKGRAY))
            val reactionText = message.reactionCounts.entries.joinToString("   ") { "${it.key} ${it.value}" }
            reactions.text = reactionText
            reactions.visibility = if (reactionText.isBlank()) View.GONE else View.VISIBLE
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TelegramPortMessage>() {
            override fun areItemsTheSame(oldItem: TelegramPortMessage, newItem: TelegramPortMessage) =
                oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: TelegramPortMessage, newItem: TelegramPortMessage) =
                oldItem == newItem
        }
    }
}

private fun dp(context: Context, value: Int): Int =
    (value * context.resources.displayMetrics.density + 0.5f).toInt()

private fun resolveColor(context: Context, attribute: Int, fallback: Int): Int {
    val value = TypedValue()
    return if (context.theme.resolveAttribute(attribute, value, true)) {
        if (value.resourceId != 0) runCatching { context.getColor(value.resourceId) }.getOrDefault(value.data)
        else value.data
    } else fallback
}

private fun blend(foreground: Int, background: Int, amount: Float): Int {
    val inverse = 1f - amount
    val red = (Color.red(foreground) * inverse + Color.red(background) * amount).toInt()
    val green = (Color.green(foreground) * inverse + Color.green(background) * amount).toInt()
    val blue = (Color.blue(foreground) * inverse + Color.blue(background) * amount).toInt()
    return Color.rgb(red, green, blue)
}
