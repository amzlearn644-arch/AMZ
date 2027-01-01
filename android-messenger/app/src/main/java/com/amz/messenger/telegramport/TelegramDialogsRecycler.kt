package com.amz.messenger.telegramport

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.amz.messenger.data.ConversationItem

/**
 * Dialog-list data bridge. Telegram's DialogsActivity/DialogsAdapter use a
 * RecyclerView-backed cell pipeline; this keeps that native recycling and
 * diffing boundary while rendering each Rozhinagram-owned row through Compose.
 *
 * Supabase ConversationItem remains the only conversation model. No TLObject,
 * TLRPC, MessagesController, or Telegram account state crosses this boundary.
 */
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

private class TelegramDialogsViewHolder(
    val composeView: ComposeView
) : RecyclerView.ViewHolder(composeView)

private class TelegramDialogsAdapter(
    private val parentComposition: androidx.compose.runtime.CompositionContext,
    private val render: @Composable (TelegramDialogsEntry) -> Unit
) : ListAdapter<TelegramDialogsEntry, TelegramDialogsViewHolder>(TelegramDialogsDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TelegramDialogsViewHolder {
        val view = ComposeView(parent.context).apply {
            setParentCompositionContext(parentComposition)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return TelegramDialogsViewHolder(view)
    }

    override fun onBindViewHolder(holder: TelegramDialogsViewHolder, position: Int) {
        val entry = getItem(position)
        holder.composeView.setContent { render(entry) }
    }
}

/**
 * Native RecyclerView host for the Telegram-style dialogs screen.
 * The parent composition owns the renderer and the list state; the adapter
 * owns stable diffing and native View recycling.
 */
@Composable
fun TelegramDialogsRecycler(
    entries: List<TelegramDialogsEntry>,
    modifier: Modifier = Modifier,
    content: @Composable (TelegramDialogsEntry) -> Unit
) {
    val parentComposition = rememberCompositionContext()
    val latestContent = rememberUpdatedState(content)
    val hasAnimatedInitialRows = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val adapter = remember(parentComposition) {
        TelegramDialogsAdapter(parentComposition) { entry -> latestContent.value(entry) }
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
                    val firstConversation = entries.indexOfFirst { it is TelegramDialogsEntry.Conversation }
                    if (firstConversation >= 0 && hasAnimatedInitialRows.compareAndSet(false, true)) {
                        TelegramRecyclerItemsEnterAnimator(recyclerView)
                            .animateVisibleItems(firstConversation)
                    }
                }
            }
            if (recyclerView.adapter !== adapter) recyclerView.adapter = adapter
        }
    )
}
