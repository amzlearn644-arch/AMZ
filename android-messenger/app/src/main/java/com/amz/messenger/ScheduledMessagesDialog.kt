package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.ScheduledMessage
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ScheduledMessagesDialog(
    repository: ChatRepository,
    conversationId: String,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var messages by remember(conversationId) { mutableStateOf<List<ScheduledMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            loading = true
            messages = runCatching { repository.getScheduledMessages(conversationId) }
                .onFailure { onError(it.message ?: "دریافت پیام‌های زمان‌بندی‌شده ناموفق بود.") }
                .getOrDefault(emptyList())
            loading = false
        }
    }

    LaunchedEffect(conversationId) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پیام‌های زمان‌بندی‌شده") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("در حال دریافت...")
                    }
                } else if (messages.isEmpty()) {
                    Text("پیام زمان‌بندی‌شده‌ای برای این گفتگو وجود ندارد.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(messages, key = { it.id }) { message ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(message.body, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (message.sendWhenOnline) "ارسال هنگام آنلاین‌شدن مخاطب" else runCatching {
                                        DateTimeFormatter.ofPattern("yyyy/MM/dd  HH:mm")
                                            .withZone(ZoneId.systemDefault())
                                            .format(Instant.parse(message.sendAt))
                                    }.getOrDefault(message.sendAt),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { repository.cancelScheduledMessage(message.id) }
                                            .onSuccess { removed ->
                                                if (removed) {
                                                    messages = messages.filterNot { it.id == message.id }
                                                    onError("پیام زمان‌بندی‌شده لغو شد.")
                                                } else onError("این پیام قبلاً ارسال یا لغو شده است.")
                                            }
                                            .onFailure { onError(it.message ?: "لغو پیام ناموفق بود.") }
                                    }
                                }) { Text("لغو ارسال", color = MaterialTheme.colorScheme.error) }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
        dismissButton = { TextButton(onClick = { reload() }) { Text("تازه‌سازی") } }
    )
}
