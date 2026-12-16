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
import com.amz.messenger.data.ConversationJoinRequest
import com.amz.messenger.data.Profile
import kotlinx.coroutines.launch

@Composable
fun JoinRequestsDialog(repository: ChatRepository, conversationId: String, onDismiss: () -> Unit, onChanged: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var requests by remember { mutableStateOf<List<ConversationJoinRequest>>(emptyList()) }
    var profiles by remember { mutableStateOf<Map<String, Profile>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    fun reload() {
        scope.launch {
            loading = true
            runCatching {
                val rows = repository.getPendingJoinRequests(conversationId)
                requests = rows
                profiles = repository.getProfilesByIds(rows.map { it.userId }).associateBy { it.id }
            }.onFailure { onError(it.message ?: "دریافت درخواست‌ها ناموفق بود.") }
            loading = false
        }
    }
    LaunchedEffect(conversationId) { reload() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("درخواست‌های عضویت") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator()
                else if (requests.isEmpty()) Text("درخواست در انتظار تأییدی وجود ندارد.")
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(requests, key = { it.id }) { request ->
                        val profile = profiles[request.userId]
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            MessengerAvatar(profile?.avatarUrl, profile?.displayName ?: "?", 38)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(profile?.displayName ?: "کاربر", style = MaterialTheme.typography.titleSmall)
                                Text("@" + (profile?.username ?: request.userId.take(8)), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { repository.reviewJoinRequest(request.id, false) }
                                        .onSuccess { requests = requests.filterNot { it.id == request.id }; onError("درخواست رد شد.") }
                                        .onFailure { onError(it.message ?: "رد درخواست ناموفق بود.") }
                                }
                            }) { Text("رد", color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { repository.reviewJoinRequest(request.id, true) }
                                        .onSuccess { requests = requests.filterNot { it.id == request.id }; onChanged(); onError("عضو جدید تأیید شد.") }
                                        .onFailure { onError(it.message ?: "تأیید درخواست ناموفق بود.") }
                                }
                            }) { Text("تأیید") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
        dismissButton = { TextButton(onClick = { reload() }) { Text("تازه‌سازی") } }
    )
}
