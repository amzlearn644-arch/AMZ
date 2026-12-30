/*
 * Navigation-stack adaptation based on Telegram Android ActionBarLayout.java.
 *
 * Upstream: TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBarLayout.java
 * Revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Copyright Nikolai Kudashov, 2013-2018. GNU GPL v. 2 or later.
 *
 * This is a focused port of the ordered screen-stack behavior only. Telegram
 * BaseFragment, MessagesController, TLRPC, account/session, and animation
 * dependencies are intentionally replaced by lightweight route keys owned by
 * Rozhinagram. The app's Supabase repositories remain the source of data.
 */
package com.amz.messenger.telegramport

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * Small state holder for Telegram-style push/pop navigation.
 *
 * The visible screen remains owned by the existing Compose destinations;
 * this class owns only navigation history and can be saved across recreation.
 */
@Stable
class TelegramNavigationStack private constructor(
    private val entries: SnapshotStateList<String>
) {
    constructor(rootRoute: String = "tab:CHATS") : this(mutableStateListOf(rootRoute))

    val currentRoute: String
        get() = entries.lastOrNull() ?: "tab:CHATS"

    val depth: Int
        get() = entries.size

    fun push(route: String) {
        require(route.isNotBlank())
        if (currentRoute != route) entries.add(route)
    }

    fun pop(): String {
        if (entries.size > 1) entries.removeAt(entries.lastIndex)
        return currentRoute
    }

    fun replaceRoot(route: String) {
        require(route.isNotBlank())
        entries.clear()
        entries.add(route)
    }

    fun popToRoot(): String {
        val root = entries.firstOrNull() ?: "tab:CHATS"
        entries.clear()
        entries.add(root)
        return root
    }

    fun contains(route: String): Boolean = route in entries

    companion object {
        val Saver: Saver<TelegramNavigationStack, *> = listSaver(
            save = { it.entries.toList() },
            restore = { saved ->
                TelegramNavigationStack(mutableStateListOf<String>().apply {
                    addAll(saved.ifEmpty { listOf("tab:CHATS") })
                })
            }
        )
    }
}
