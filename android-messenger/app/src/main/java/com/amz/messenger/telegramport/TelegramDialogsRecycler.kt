package com.amz.messenger.telegramport

import android.view.ViewGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.amz.messenger.data.ConversationItem

sealed interface TelegramDialogsEntry {
    val key: String

    data object Folders : TelegramDialogsEntry { override val key = "folders" }
    data object Stories : TelegramDialogsEntry { override val key = "stories" }
    data object Loading : TelegramDialogsEntry { override val key = "loading" }
    data class Empty(val title: String, val subtitle: String) : TelegramDialogsEntry {
        override val key = "empty"
    }
    data class Conversation(val item: ConversationItem) : TelegramDialogsEntry {
        override val key: String = "conversation:${item.conversation.id}"
    }
}

object TelegramDialogsDiffRules {
    fun areItemsTheSame(oldItem: TelegramDialogsEntry, newItem: TelegramDialogsEntry): Boolean =
        oldItem.key == newItem.key

    fun areContentsTheSame(oldItem: TelegramDialogsEntry, newItem: TelegramDialogsEntry): Boolean =
        oldItem == newItem
}

private object TelegramDialogsDiff : DiffUtil.ItemCallback<TelegramDialogsEntry>() {
    override fun areItemsTheSame(oldItem: TelegramDialogsEntry, newItem: TelegramDialogsEntry): Boolean =
        TelegramDialogsDiffRules.areItemsTheSame(oldItem, newItem)

    override fun areContentsTheSame(oldItem: TelegramDialogsEntry, newItem: TelegramDialogsEntry): Boolean =
        TelegramDialogsDiffRules.areContentsTheSame(oldItem, newItem)
}

private class TelegramDialogsComposeHolder(
    val composeView: ComposeView
) : RecyclerView.ViewHolder(composeView)

private class TelegramDialogsCellHolder(
    val cellView: TelegramDialogCellView
) : RecyclerView.ViewHolder(cellView)

private class TelegramDialogsAdapter(
    private val parentComposition: androidx.compose.runtime.CompositionContext,
    private val render: @Composable (TelegramDialogsEntry) -> Unit,
    private val bindConversation: (TelegramDialogCellView, ConversationItem) -> Unit
) : ListAdapter<TelegramDialogsEntry, RecyclerView.ViewHolder>(TelegramDialogsDiff) {

    override fun getItemViewType(position: Int): Int =
        if (getItem(position) is TelegramDialogsEntry.Conversation) TYPE_DIALOG else TYPE_COMPOSE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType == TYPE_DIALOG) {
            return TelegramDialogsCellHolder(TelegramDialogCellView(parent.context))
        }
        val view = ComposeView(parent.context).apply {
            setParentCompositionContext(parentComposition)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return TelegramDialogsComposeHolder(view)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val entry = getItem(position)) {
            is TelegramDialogsEntry.Conversation -> {
                (holder as TelegramDialogsCellHolder).cellView.let { bindConversation(it, entry.item) }
            }
            else -> (holder as TelegramDialogsComposeHolder).composeView.setContent { render(entry) }
        }
    }

    companion object {
        private const val TYPE_COMPOSE = 0
        private const val TYPE_DIALOG = 1
    }
}

@Composable
fun TelegramDialogsRecycler(
    entries: List<TelegramDialogsEntry>,
    userId: String,
    selectedConversationIds: Set<String>,
    modifier: Modifier = Modifier,
    onConversationClick: (ConversationItem) -> Unit,
    onConversationLongClick: (ConversationItem) -> Unit,
    content: @Composable (TelegramDialogsEntry) -> Unit
) {
    val parentComposition = rememberCompositionContext()
    val latestContent = rememberUpdatedState(content)
    val latestUserId = rememberUpdatedState(userId)
    val latestSelectedIds = rememberUpdatedState(selectedConversationIds)
    val latestOnClick = rememberUpdatedState(onConversationClick)
    val latestOnLongClick = rememberUpdatedState(onConversationLongClick)
    val scheme = MaterialTheme.colorScheme
    val cellColors = TelegramDialogCellColors(
        primaryText = scheme.onSurface.toArgb(),
        secondaryText = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.primary.toArgb(),
        selectedBackground = scheme.primary.copy(alpha = .13f).toArgb(),
        background = scheme.surface.toArgb()
    )
    val latestColors = rememberUpdatedState(cellColors)
    val hasAnimatedInitialRows = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val lastBoundSelection = remember { mutableStateOf<Set<String>>(emptySet()) }
    val lastBoundColors = remember { mutableStateOf(cellColors) }

    val adapter = remember(parentComposition) {
        TelegramDialogsAdapter(
            parentComposition = parentComposition,
            render = { entry -> latestContent.value(entry) },
            bindConversation = { view, item ->
                view.bind(
                    item = item,
                    userId = latestUserId.value,
                    selected = item.conversation.id in latestSelectedIds.value,
                    colors = latestColors.value,
                    onClick = { latestOnClick.value(item) },
                    onLongClick = { latestOnLongClick.value(item) }
                )
            }
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                this.adapter = adapter
                itemAnimator = androidx.recyclerview.widget.DefaultItemAnimator().apply {
                    supportsChangeAnimations = false
                }
                overScrollMode = RecyclerView.OVER_SCROLL_NEVER
                clipToPadding = false
                setHasFixedSize(false)
            }
        },
        update = { recyclerView ->
            if (adapter.currentList != entries) {
                adapter.submitList(entries) {
                    lastBoundSelection.value = latestSelectedIds.value
                    lastBoundColors.value = latestColors.value
                    val firstConversation = entries.indexOfFirst { it is TelegramDialogsEntry.Conversation }
                    if (firstConversation >= 0 && hasAnimatedInitialRows.compareAndSet(false, true)) {
                        TelegramRecyclerItemsEnterAnimator(recyclerView)
                            .animateVisibleItems(firstConversation)
                    }
                }
            } else if (
                lastBoundSelection.value != latestSelectedIds.value ||
                lastBoundColors.value != latestColors.value
            ) {
                if (adapter.itemCount > 0) adapter.notifyItemRangeChanged(0, adapter.itemCount)
                lastBoundSelection.value = latestSelectedIds.value
                lastBoundColors.value = latestColors.value
            }
            if (recyclerView.adapter !== adapter) recyclerView.adapter = adapter
        }
    )
}
