package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.ConversationTopic
import kotlinx.coroutines.launch

@Composable
fun ConversationTopicsDialog(
    repository: ChatRepository,
    conversationId: String,
    canManage: Boolean,
    onSelect: (ConversationTopic?) -> Unit,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var topics by remember(conversationId) { mutableStateOf<List<ConversationTopic>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            loading = true
            topics = runCatching { repository.getConversationTopics(conversationId) }
                .onFailure { onError(it.message ?: "دریافت موضوعات ناموفق بود.") }
                .getOrDefault(emptyList())
            loading = false
        }
    }
    LaunchedEffect(conversationId) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("موضوعات گروه") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                TextButton(onClick = { onSelect(null) }) { Text("نمایش همه پیام‌ها") }
                if (loading) CircularProgressIndicator()
                else if (topics.isEmpty()) Text("هنوز موضوعی ساخته نشده است.")
                LazyColumn(Modifier.heightIn(max = 230.dp)) {
                    items(topics, key = { it.id }) { topic ->
                        Column(Modifier.fillMaxWidth().clickable { onSelect(topic) }.padding(vertical = 6.dp)) {
                            Text(topic.iconEmoji + "  " + topic.name, style = MaterialTheme.typography.titleSmall)
                            if (topic.description.isNotBlank()) Text(topic.description, style = MaterialTheme.typography.bodySmall)
                            Row {
                                Text(if (topic.isClosed) "بسته" else "فعال", style = MaterialTheme.typography.labelSmall)
                                if (canManage) {
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = {
                                        scope.launch {
                                            runCatching { repository.setConversationTopicClosed(topic.id, !topic.isClosed) }
                                                .onSuccess { reload() }
                                                .onFailure { onError(it.message ?: "تغییر وضعیت موضوع ناموفق بود.") }
                                        }
                                    }) { Text(if (topic.isClosed) "بازکردن" else "بستن") }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                if (canManage) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(name, { name = it.take(80) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام موضوع") })
                    OutlinedTextField(description, { description = it.take(300) }, modifier = Modifier.fillMaxWidth(), label = { Text("توضیحات (اختیاری)") })
                }
            }
        },
        confirmButton = {
            if (canManage) TextButton(enabled = !creating && name.trim().isNotEmpty(), onClick = {
                creating = true
                scope.launch {
                    runCatching { repository.createConversationTopic(conversationId, name, description) }
                        .onSuccess { name = ""; description = ""; reload(); onError("موضوع ساخته شد.") }
                        .onFailure { onError(it.message ?: "ساخت موضوع ناموفق بود.") }
                    creating = false
                }
            }) { Text(if (creating) "در حال ساخت..." else "ساخت موضوع") }
            else TextButton(onClick = onDismiss) { Text("بستن") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )
}
