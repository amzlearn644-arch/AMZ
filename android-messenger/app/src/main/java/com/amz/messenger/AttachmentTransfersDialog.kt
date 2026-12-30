package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amz.messenger.telegramport.RozhinagramTelegramMediaGateway
import com.amz.messenger.telegramport.TelegramPortTransferState
import com.amz.messenger.data.DownloadHistoryStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

@Composable
fun AttachmentTransfersDialog(onDismiss: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaGateway = remember { RozhinagramTelegramMediaGateway(context) }
    var transfers by remember { mutableStateOf(mediaGateway.transfers()) }
    val downloadStore = remember { DownloadHistoryStore(context) }
    var downloads by remember { mutableStateOf(downloadStore.statuses()) }
    LaunchedEffect(mediaGateway, downloadStore) {
        while (true) {
            delay(900)
            transfers = mediaGateway.transfers()
            downloads = downloadStore.statuses()
        }
    }
    MessengerFullScreenPage("مدیریت انتقال فایل‌ها", onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Text("ارسال‌ها", style = MaterialTheme.typography.titleSmall)
            if (transfers.isEmpty()) Text("ارسالی ثبت نشده است.")
            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(transfers, key = { it.id }) { transfer ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CloudUpload, null)
                            Spacer(Modifier.width(8.dp))
                            Text(transfer.fileName, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(when (transfer.state) {
                                TelegramPortTransferState.COMPLETED -> "کامل"
                                TelegramPortTransferState.UPLOADING -> "در حال ارسال"
                                TelegramPortTransferState.PAUSED -> "متوقف‌شده"
                                TelegramPortTransferState.RETRYING -> "تلاش مجدد"
                                TelegramPortTransferState.FAILED -> "ناموفق"
                                TelegramPortTransferState.CANCELLED -> "لغو شده"
                                else -> "در صف"
                            }, style = MaterialTheme.typography.labelSmall)
                        }
                        if (transfer.state == TelegramPortTransferState.UPLOADING || transfer.state == TelegramPortTransferState.PAUSED) {
                            LinearProgressIndicator(
                                progress = { transfer.progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (transfer.totalBytes > 0L) {
                                Text(
                                    "${transfer.uploadedBytes / 1024} / ${transfer.totalBytes / 1024} KB  •  ${transfer.progress}%",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        if (!transfer.error.isNullOrBlank()) Text(transfer.error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            if (transfer.state == TelegramPortTransferState.FAILED || transfer.state == TelegramPortTransferState.CANCELLED) {
                                TextButton(onClick = {
                                    mediaGateway.retry(transfer.id)
                                    transfers = mediaGateway.transfers()
                                }) { Icon(Icons.Filled.Refresh, null); Text("تلاش مجدد") }
                            }
                            if (transfer.state == TelegramPortTransferState.PAUSED) {
                                TextButton(onClick = {
                                    scope.launch {
                                        mediaGateway.resume(transfer.id)
                                        transfers = mediaGateway.transfers()
                                    }
                                }) { Icon(Icons.Filled.PlayArrow, null); Text("ادامه") }
                            }
                            if (transfer.state == TelegramPortTransferState.UPLOADING) {
                                TextButton(onClick = {
                                    scope.launch {
                                        mediaGateway.pause(transfer.id)
                                        transfers = mediaGateway.transfers()
                                    }
                                }) { Icon(Icons.Filled.Pause, null); Text("مکث") }
                            }
                            if (transfer.state in setOf(TelegramPortTransferState.QUEUED, TelegramPortTransferState.UPLOADING, TelegramPortTransferState.PAUSED, TelegramPortTransferState.RETRYING)) {
                                TextButton(onClick = {
                                    scope.launch {
                                        mediaGateway.cancel(transfer.id)
                                        transfers = mediaGateway.transfers()
                                        onError("انتقال لغو شد.")
                                    }
                                }) { Icon(Icons.Filled.Close, null); Text("لغو") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            HorizontalDivider()
            Text("دریافت‌ها", style = MaterialTheme.typography.titleSmall)
            if (downloads.isEmpty()) Text("دانلودی ثبت نشده است.")
            LazyColumn(Modifier.heightIn(max = 220.dp)) {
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
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (download.status == "ناموفق" || download.status == "پیدا نشد") {
                                TextButton(
                                    enabled = !download.record.url.isNullOrBlank(),
                                    onClick = {
                                        downloadStore.retry(download.record.id)
                                        downloads = downloadStore.statuses()
                                    }
                                ) { Icon(Icons.Filled.Refresh, null); Text("تلاش مجدد") }
                            }
                            if (download.status != "کامل" && download.status != "ناموفق" && download.status != "پیدا نشد") {
                                TextButton(onClick = {
                                    downloadStore.cancel(download.record.id)
                                    downloads = downloadStore.statuses()
                                }) { Text("لغو دانلود") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { transfers = mediaGateway.transfers(); downloads = downloadStore.statuses() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("تازه‌سازی") }
        }
    }
}
