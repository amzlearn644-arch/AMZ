package com.amz.messenger.telegramport

import android.content.Context
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * RecyclerView-backed chat timeline adapted from Telegram Android's ChatActivity
 * message list lifecycle. Each row hosts the existing Rozhinagram Compose message
 * renderer, preserving rich media, polls, reactions, selection and delete animation
 * while migrating list virtualization and scroll anchoring to the native timeline.
 *
 * Telegram source revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
 */
class TelegramChatRecyclerHost(context: Context) : RecyclerView(context) {

    private val timelineLayout = LinearLayoutManager(context).apply {
        stackFromEnd = true
        reverseLayout = false
    }
    private val timelineAdapter = TelegramComposeMessageAdapter()
    private var lastJumpTarget: String? = null
    private var lastLatestRequest = false

    var onNearTop: ((firstVisiblePosition: Int, offsetPx: Int) -> Unit)? = null

    init {
        layoutManager = timelineLayout
        adapter = timelineAdapter
        itemAnimator = null
        clipToPadding = false
        setHasFixedSize(false)
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        addOnScrollListener(object : OnScrollListener() {
            private var requestedForCurrentTop = false

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val first = timelineLayout.findFirstVisibleItemPosition()
                if (first == RecyclerView.NO_POSITION) return
                if (first > 2) requestedForCurrentTop = false
                if (first <= 1 && !requestedForCurrentTop && timelineAdapter.itemCount > 0) {
                    requestedForCurrentTop = true
                    val child = timelineLayout.findViewByPosition(first)
                    val offset = child?.top ?: 0
                    onNearTop?.invoke(first, offset)
                }
            }
        })
    }

    fun submitMessages(
        messages: List<TelegramPortMessage>,
        renderItem: @Composable (TelegramPortMessage, Int) -> Unit,
        parentCompositionContext: CompositionContext,
        scrollToLatest: Boolean,
        jumpToMessageId: String?,
        restorePosition: Pair<Int, Int>?,
        onRestoreApplied: () -> Unit,
    ) {
        timelineAdapter.updateRenderer(renderItem, parentCompositionContext)
        for (index in 0 until childCount) {
            val holder = getChildViewHolder(getChildAt(index)) as? TelegramComposeMessageAdapter.MessageHolder
            holder?.updateRenderer(renderItem)
        }
        val shouldJump = jumpToMessageId != null && jumpToMessageId != lastJumpTarget
        val shouldScrollLatest = scrollToLatest && !lastLatestRequest && messages.isNotEmpty()
        if (!scrollToLatest) lastLatestRequest = false
        else if (messages.isNotEmpty()) lastLatestRequest = true

        timelineAdapter.submitList(messages) {
            when {
                restorePosition != null -> {
                    timelineLayout.scrollToPositionWithOffset(
                        restorePosition.first.coerceIn(0, (timelineAdapter.itemCount - 1).coerceAtLeast(0)),
                        restorePosition.second
                    )
                    onRestoreApplied()
                }
                shouldJump -> {
                    val target = timelineAdapter.currentList.indexOfFirst { it.id == jumpToMessageId }
                    if (target >= 0) {
                        timelineLayout.scrollToPositionWithOffset(target, 0)
                        lastJumpTarget = jumpToMessageId
                    }
                }
                shouldScrollLatest && timelineAdapter.itemCount > 0 -> {
                    timelineLayout.scrollToPosition(timelineAdapter.itemCount - 1)
                }
            }
        }
    }

    fun shouldFollowLatest(): Boolean {
        val total = timelineAdapter.itemCount
        if (total == 0) return true
        val lastVisible = timelineLayout.findLastVisibleItemPosition()
        return lastVisible == RecyclerView.NO_POSITION || lastVisible >= (total - 3).coerceAtLeast(0)
    }

    fun scrollToLatest() {
        if (timelineAdapter.itemCount > 0) {
            timelineLayout.scrollToPosition(timelineAdapter.itemCount - 1)
        }
    }
}

private class TelegramComposeMessageAdapter :
    ListAdapter<TelegramPortMessage, TelegramComposeMessageAdapter.MessageHolder>(DIFF) {

    private var renderItem: (@Composable (TelegramPortMessage, Int) -> Unit)? = null
    private var parentCompositionContext: CompositionContext? = null

    fun updateRenderer(
        renderer: @Composable (TelegramPortMessage, Int) -> Unit,
        compositionContext: CompositionContext,
    ) {
        renderItem = renderer
        parentCompositionContext = compositionContext
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageHolder {
        val composeView = ComposeView(parent.context)
        parentCompositionContext?.let(composeView::setParentCompositionContext)
        return MessageHolder(composeView)
    }

    override fun onBindViewHolder(holder: MessageHolder, position: Int) {
        holder.bind(getItem(position), position, renderItem)
    }

    class MessageHolder(private val composeView: ComposeView) :
        RecyclerView.ViewHolder(composeView) {

        init {
            composeView.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            composeView.setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
            )
        }

        private var currentMessage by mutableStateOf<TelegramPortMessage?>(null)
        private var currentPosition by mutableIntStateOf(0)
        private var currentRenderer by mutableStateOf<(@Composable (TelegramPortMessage, Int) -> Unit)?>(null)

        init {
            composeView.setContent {
                val message = currentMessage
                val renderer = currentRenderer
                if (message != null && renderer != null) renderer(message, currentPosition)
            }
        }

        fun bind(
            message: TelegramPortMessage,
            position: Int,
            renderer: (@Composable (TelegramPortMessage, Int) -> Unit)?,
        ) {
            currentMessage = message
            currentPosition = position
            currentRenderer = renderer
        }

        fun updateRenderer(renderer: @Composable (TelegramPortMessage, Int) -> Unit) {
            currentRenderer = renderer
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<TelegramPortMessage>() {
            override fun areItemsTheSame(oldItem: TelegramPortMessage, newItem: TelegramPortMessage): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: TelegramPortMessage, newItem: TelegramPortMessage): Boolean =
                oldItem == newItem
        }
    }
}
