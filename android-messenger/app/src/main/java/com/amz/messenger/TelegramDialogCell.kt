/*
 * Rozhinagram Compose adaptation of Telegram Android DialogCell.
 *
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Upstream component: TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java
 *
 * This is a focused visual/interaction adaptation, not a copy of the complete
 * Telegram View class. It keeps Rozhinagram ConversationItem, repository,
 * delivery-state and avatar-loading implementations.
 *
 * Telegram Android is licensed under GNU GPL v2 or later. See
 * telegram-port/vendor/Telegram-Android/LICENSE and THIRD_PARTY_NOTICES.md.
 */
package com.amz.messenger

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.amz.messenger.data.ConversationItem
import com.amz.messenger.data.MessageDeliveryStatus
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TelegramDialogCell(
    item: ConversationItem,
    userId: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val lastMessage = item.lastMessage
    val delivery = lastMessage?.let {
        MessageStatusStore.status(it.id, item.lastMessageStatus)
    } ?: item.lastMessageStatus
    val typeIcon = when (item.conversation.conversationType) {
        "group" -> Icons.Filled.Groups
        "channel" -> Icons.Filled.Campaign
        else -> Icons.Filled.Person
    }
    val typeLabel = when (item.conversation.conversationType) {
        "group" -> "گروه"
        "channel" -> "کانال"
        else -> "خصوصی"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.primary.copy(alpha = .13f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .animateContentSize()
    ) {
        Row(
            Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (selected) {
                    Surface(
                        modifier = Modifier.size(54.dp),
                        shape = CircleShape,
                        color = colors.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Done,
                                contentDescription = "انتخاب‌شده",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                } else {
                    MessengerAvatar(item.avatarUrl, item.title, 54)
                }
            }

            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        modifier = Modifier.weight(1f, fill = false),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.conversation.isVerified) {
                        Icon(
                            Icons.Filled.Verified,
                            contentDescription = "تأییدشده",
                            tint = colors.primary,
                            modifier = Modifier.padding(start = 3.dp).size(15.dp)
                        )
                    }
                    if (item.muted) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = "بی‌صدا",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp).size(14.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        typeIcon,
                        contentDescription = typeLabel,
                        tint = colors.onSurfaceVariant.copy(alpha = .8f),
                        modifier = Modifier.size(13.dp)
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastMessage?.senderId == userId) {
                        val (statusIcon, statusTint) = when (delivery) {
                            MessageDeliveryStatus.SENDING -> Icons.Filled.Schedule to colors.onSurfaceVariant
                            MessageDeliveryStatus.SENT -> Icons.Filled.Done to colors.onSurfaceVariant
                            MessageDeliveryStatus.DELIVERED -> Icons.Filled.DoneAll to colors.onSurfaceVariant
                            MessageDeliveryStatus.READ -> Icons.Filled.DoneAll to Color(0xFF4DA6E8)
                        }
                        Icon(
                            statusIcon,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = lastMessage?.let { telegramDialogPreview(it) } ?: item.subtitle,
                        modifier = Modifier.weight(1f),
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))
            Column(
                modifier = Modifier.widthIn(min = 34.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = lastMessage?.createdAt?.let { messengerTime(it) }.orEmpty(),
                    color = if (item.unreadCount > 0) colors.primary else colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(6.dp))
                if (item.unreadCount > 0) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (item.muted) Color(0xFF78838D) else colors.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = telegramDialogDigits(if (item.unreadCount > 999) "999+" else item.unreadCount.toString()),
                            color = colors.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        androidx.compose.material3.HorizontalDivider(
            modifier = Modifier.padding(start = 77.dp, end = 12.dp),
            color = colors.outlineVariant.copy(alpha = .45f),
            thickness = .5.dp
        )
    }
}


private fun telegramDialogPreview(message: com.amz.messenger.data.ChatMessage): String = when {
    message.deletedAt != null -> "این پیام حذف شد"
    message.messageType == "image" -> "تصویر"
    message.messageType == "gif" -> "GIF"
    message.messageType == "video" -> "ویدئو"
    message.messageType == "voice" -> "پیام صوتی"
    message.messageType == "file" -> message.attachmentName ?: "فایل"
    message.messageType == "poll" -> "نظرسنجی: " + message.body
    else -> message.body
}

private fun telegramDialogDigits(value: String): String = value.map { ch ->
    if (ch in '0'..'9') ('۰'.code + (ch.code - '0'.code)).toChar() else ch
}.joinToString("")
