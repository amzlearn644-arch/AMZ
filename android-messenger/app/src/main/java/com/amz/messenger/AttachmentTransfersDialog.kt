package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.AttachmentTransfer
import com.amz.messenger.data.AttachmentTransferStore
import com.amz.messenger.data.DownloadHistoryStore

@Composable
fun AttachmentTransfersDialog(onDismiss: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { AttachmentTransferStore(context) }
    var transfers by remember { mutableStateOf(store.all().sortedByDescending { it.createdAt }) }
    val downloadStore = remember { DownloadHistoryStore(context) }
    var downloads by remember { mutableStateOf(downloadStore.statuses()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مدیریت انتقال فایل‌ها") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("ارسال‌ها", style = MaterialTheme.typography.titleSmall)
                if (transfers.isEmpty()) Text("ارسالی ثبت نشده است.")
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(transfers, key = { it.id }) { transfer ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CloudUpload, null)
                                Spacer(Modifier.width(8.dp))
                                Text(transfer.fileName, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(when (transfer.status) {
                                    "completed" -> "کامل"
                                    "uploading" -> "در حال ارسال"
                                    "retrying" -> "تلاش مجدد"
                                    "failed" -> "ناموفق"
                                    "cancelled" -> "لغو شده"
                                    else -> "در صف"
                                }, style = MaterialTheme.typography.labelSmall)
                            }
                            if (transfer.status == "uploading") LinearProgressIndicator(progress = { transfer.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            if (!transfer.error.isNullOrBlank()) Text(transfer.error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                if (transfer.status == "failed" || transfer.status == "cancelled") {
                                    TextButton(onClick = { store.retry(transfer.id); transfers = store.all().sortedByDescending { it.createdAt } }) { Icon(Icons.Filled.Refresh, null); Text("تلاش مجدد") }
                                }
                                if (transfer.status == "queued" || transfer.status == "uploading" || transfer.status == "retrying") {
                                    TextButton(onClick = { store.cancel(transfer.id); transfers = store.all().sortedByDescending { it.createdAt }; onError("انتقال لغو شد.") }) { Icon(Icons.Filled.Close, null); Text("لغو") }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                HorizontalDivider()
                Text("دریافت‌ها", style = MaterialTheme.typography.titleSmall)
                if (downloads.isEmpty()) Text("دانلودی ثبت نشده است.")
                LazyColumn(Modifier.heightIn(max = 180.dp)) {
                    items(downloads, key = { it.record.id }) { download ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(download.record.fileName, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(download.status, style = MaterialTheme.typography.labelSmall)
                            }
                            if (download.total > 0) {
                                LinearProgressIndicator(progress = { download.downloaded.toFloat() / download.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                                Text((download.downloaded / 1024).toString() + " / " + (download.total / 1024).toString() + " KB", style = MaterialTheme.typography.bodySmall)
                            }
                            if (download.status != "کامل" && download.status != "ناموفق") TextButton(onClick = { downloadStore.cancel(download.record.id); downloads = downloadStore.statuses() }) { Text("لغو دانلود") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { transfers = store.all().sortedByDescending { it.createdAt }; downloads = downloadStore.statuses() }) { Text("تازه‌سازی") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
