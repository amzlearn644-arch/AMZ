/*
 * Telegram-inspired attachment sheet for Rozhinagram.
 *
 * Adapted from the attachment-category grid and bottom-sheet interaction in
 * Telegram Android ChatAttachAlert / ChatAttachAlertPhotoLayout at pinned
 * revision 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
 * This is a Compose presentation adaptation only; Android Photo Picker and
 * Storage Access Framework remain the media source and no Telegram services
 * or file transport are used.
 */
package com.amz.messenger.telegramport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

enum class TelegramAttachmentAction {
    PHOTO, VIDEO, FILE, AUDIO, POLL, STICKERS, TTL, SCHEDULE, SILENT
}

private data class AttachmentSheetItem(
    val action: TelegramAttachmentAction,
    val title: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val subtitle: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramAttachmentSheet(
    silentEnabled: Boolean,
    canSchedule: Boolean,
    onDismiss: () -> Unit,
    onAction: (TelegramAttachmentAction) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val items = listOf(
        AttachmentSheetItem(TelegramAttachmentAction.PHOTO, "تصویر", Icons.Filled.Collections),
        AttachmentSheetItem(TelegramAttachmentAction.VIDEO, "ویدئو", Icons.Filled.Movie),
        AttachmentSheetItem(TelegramAttachmentAction.FILE, "فایل", Icons.Filled.Description),
        AttachmentSheetItem(TelegramAttachmentAction.AUDIO, "صوت", Icons.Filled.AudioFile),
        AttachmentSheetItem(TelegramAttachmentAction.POLL, "نظرسنجی", Icons.Filled.Poll),
        AttachmentSheetItem(TelegramAttachmentAction.STICKERS, "استیکرها", Icons.Filled.Stars),
        AttachmentSheetItem(TelegramAttachmentAction.TTL, "حذف خودکار", Icons.Filled.Timer),
        AttachmentSheetItem(TelegramAttachmentAction.SCHEDULE, "زمان‌بندی", Icons.Filled.Schedule, canSchedule),
        AttachmentSheetItem(
            TelegramAttachmentAction.SILENT,
            if (silentEnabled) "لغو ارسال بی‌صدا" else "ارسال بی‌صدا",
            Icons.Filled.NotificationsOff
        )
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    Modifier.size(width = 34.dp, height = 4.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f)
                ) {}
                Text(
                    "پیوست و امکانات",
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items, key = { it.action.name }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = item.enabled) { onAction(item.action) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .background(
                                if (item.enabled) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = item.title,
                            tint = if (item.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        item.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
