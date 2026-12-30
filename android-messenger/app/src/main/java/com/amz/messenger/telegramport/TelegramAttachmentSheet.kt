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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TelegramAttachmentSheet(
    onDismiss: () -> Unit,
    onFile: () -> Unit,
    onMultipleFiles: () -> Unit,
    onPhoto: () -> Unit,
    onVideo: () -> Unit,
    onMultipleMedia: () -> Unit,
    onPoll: () -> Unit,
    onStickers: () -> Unit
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
                AttachmentTile(Icons.Outlined.InsertDriveFile, "فایل", onFile, Modifier.weight(1f))
                AttachmentTile(Icons.Outlined.FolderOpen, "چند فایل", onMultipleFiles, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Image, "عکس", onPhoto, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Filled.VideoLibrary, "ویدئو", onVideo, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Collections, "چند رسانه", onMultipleMedia, Modifier.weight(1f))
                AttachmentTile(Icons.Filled.Poll, "نظرسنجی", onPoll, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentTile(Icons.Outlined.Stars, "استیکرها", onStickers, Modifier.weight(1f))
                Spacer(Modifier.weight(2f))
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
