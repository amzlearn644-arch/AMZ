/*
 * Telegram-derived attachment sheet presentation.
 *
 * Adapted from Telegram Android ChatAttachAlert / ChatAttachAlertPhotoLayout
 * at upstream revision 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
 * Uses Android Photo Picker and SAF callbacks supplied by Rozhinagram; no
 * Telegram media controller, camera pipeline, account state or FileLoader.
 */
package com.amz.messenger.telegramport

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Stars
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
import androidx.compose.ui.unit.dp

enum class TelegramAttachmentAction {
    PHOTO, VIDEO, GIF, FILE, AUDIO, MULTIPLE_FILES, MULTIPLE_MEDIA,
    POLL, STICKERS, TTL, SCHEDULE, SILENT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TelegramAttachmentSheet(
    silentEnabled: Boolean,
    canSchedule: Boolean,
    onDismiss: () -> Unit,
    onAction: (TelegramAttachmentAction) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("پیوست و امکانات", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Filled.Image, "عکس", { onAction(TelegramAttachmentAction.PHOTO) }, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.VideoLibrary, "ویدئو", { onAction(TelegramAttachmentAction.VIDEO) }, Modifier.weight(1f))
                AttachmentTile(Icons.Outlined.InsertDriveFile, "فایل", { onAction(TelegramAttachmentAction.FILE) }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Filled.Image, "GIF", { onAction(TelegramAttachmentAction.GIF) }, Modifier.weight(1f))
                AttachmentTile(Icons.Outlined.FolderOpen, "چند فایل", { onAction(TelegramAttachmentAction.MULTIPLE_FILES) }, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Collections, "چند رسانه", { onAction(TelegramAttachmentAction.MULTIPLE_MEDIA) }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Outlined.AudioFile, "صوت", { onAction(TelegramAttachmentAction.AUDIO) }, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Poll, "نظرسنجی", { onAction(TelegramAttachmentAction.POLL) }, Modifier.weight(1f))
                AttachmentTile(Icons.Outlined.Stars, "استیکرها", { onAction(TelegramAttachmentAction.STICKERS) }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Outlined.LockClock, "زمان‌دار", { onAction(TelegramAttachmentAction.TTL) }, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Schedule, "زمان‌بندی", { onAction(TelegramAttachmentAction.SCHEDULE) }, Modifier.weight(1f), enabled = canSchedule)
                AttachmentTile(
                    Icons.Outlined.NotificationsOff,
                    if (silentEnabled) "ارسال عادی" else "ارسال بی‌صدا",
                    { onAction(TelegramAttachmentAction.SILENT) },
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@Composable
private fun AttachmentTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(25.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
