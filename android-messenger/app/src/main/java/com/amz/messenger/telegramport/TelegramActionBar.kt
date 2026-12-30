/*
 * Compose adaptation of Telegram Android ActionBar.java.
 *
 * Upstream: TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java
 * Revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Copyright Nikolai Kudashov, 2013-2018. GNU GPL v. 2 or later.
 *
 * The original ActionBar is coupled to BaseFragment, Theme, AndroidUtilities,
 * and Telegram's navigation stack. This adaptation retains its fixed-height
 * toolbar layout and leading/title/trailing slot contract while accepting
 * Rozhinagram-owned Compose content and actions.
 */
package com.amz.messenger.telegramport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun TelegramActionBar(
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    title: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        navigationIcon()
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, content = title)
        }
        actions()
    }
}
