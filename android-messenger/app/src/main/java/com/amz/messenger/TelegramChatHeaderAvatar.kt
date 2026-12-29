/*
 * Rozhinagram Compose adaptation of Telegram Android chat avatar/status treatment.
 * Upstream reference: ChatActivity / ChatAvatarContainer in
 * https://github.com/TelegramMessenger/Telegram-Android
 * Pinned revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * This standalone Compose component uses Rozhinagram's own avatar loader and
 * privacy-filtered online state. No Telegram account or presence API is used.
 */
package com.amz.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
fun TelegramChatHeaderAvatar(
    url: String?,
    name: String,
    size: Int = 42,
    online: Boolean
) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.BottomEnd) {
        MessengerAvatar(url, name, size)
        if (online) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF4CAF83), CircleShape)
            )
        }
    }
}
