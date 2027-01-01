package com.amz.messenger.telegramport

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import org.telegram.ui.Components.CubicBezierInterpolator

/**
 * Focused adaptation of Telegram Android's RecyclerItemsEnterAnimator.
 *
 * Upstream: TMessagesProj/src/main/java/org/telegram/ui/Components/RecyclerItemsEnterAnimator.java
 * Pinned revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * Telegram's implementation is coupled to RecyclerListView and FlickerLoadingView.
 * This version keeps the visible-row stagger/alpha behavior but accepts the
 * standard AndroidX RecyclerView used by Rozhinagram.
 */
class TelegramRecyclerItemsEnterAnimator(
    private val recyclerView: RecyclerView
) {
    fun animateVisibleItems(fromPosition: Int = 0) {
        recyclerView.post {
            val measuredHeight = recyclerView.height.coerceAtLeast(1)
            for (index in 0 until recyclerView.childCount) {
                val child = recyclerView.getChildAt(index)
                val position = recyclerView.getChildAdapterPosition(child)
                if (position < fromPosition) continue

                child.animate().cancel()
                child.alpha = 0f
                val visibleTop = child.top.coerceAtLeast(0)
                val delay = ((visibleTop / measuredHeight.toFloat()) * 100f).toLong()
                child.animate()
                    .alpha(1f)
                    .setStartDelay(delay)
                    .setDuration(200L)
                    .setInterpolator(CubicBezierInterpolator.DEFAULT)
                    .start()
            }
        }
    }

    fun cancel() {
        for (index in 0 until recyclerView.childCount) {
            val child: View = recyclerView.getChildAt(index)
            child.animate().cancel()
            child.alpha = 1f
        }
    }
}
