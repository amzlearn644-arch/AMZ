package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.CustomChatFolder
import kotlinx.coroutines.launch

@Composable
fun CustomFoldersDialog(userId: String, repository: ChatRepository, onDismiss: () -> Unit, onChanged: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var folders by remember { mutableStateOf<List<CustomChatFolder>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var direct by remember { mutableStateOf(true) }
    var groups by remember { mutableStateOf(true) }
    var channels by remember { mutableStateOf(false) }
    var includeMuted by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(true) }
    fun reload() {
        scope.launch {
            loading = true
            folders = runCatching { repository.getCustomFolders(userId) }.getOrDefault(emptyList())
            loading = false
        }
    }
    LaunchedEffect(userId) { reload() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پوشه‌های سفارشی") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator()
                LazyColumn(Modifier.heightIn(max = 170.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(folder.name, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { repository.deleteCustomFolder(userId, folder.id) }
                                        .onSuccess { reload(); onChanged() }
                                        .onFailure { onError(it.message ?: "حذف پوشه ناموفق بود.") }
                                }
                            }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(name, { name = it.take(32) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام پوشه جدید") })
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(direct, { direct = it }); Text("خصوصی") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(groups, { groups = it }); Text("گروه‌ها") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(channels, { channels = it }); Text("کانال‌ها") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(includeMuted, { includeMuted = it }); Text("نمایش گفتگوهای بی‌صدا") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (direct || groups || channels), onClick = {
                scope.launch {
                    runCatching { repository.createCustomFolder(userId, name, buildList { if (direct) add("direct"); if (groups) add("group"); if (channels) add("channel") }, includeMuted) }
                        .onSuccess { name = ""; reload(); onChanged(); onError("پوشه ساخته شد.") }
                        .onFailure { onError(it.message ?: "ساخت پوشه ناموفق بود.") }
                }
            }) { Text("ساخت پوشه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
