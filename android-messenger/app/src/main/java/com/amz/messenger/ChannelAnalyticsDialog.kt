package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.ConversationAnalytics
import kotlinx.coroutines.launch

@Composable
fun ChannelAnalyticsDialog(repository: ChatRepository, conversationId: String, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<ConversationAnalytics?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(conversationId) {
        data = runCatching { repository.getConversationAnalytics(conversationId) }
            .onFailure { onError(it.message ?: "دریافت آمار کانال ناموفق بود.") }
            .getOrNull()
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("آمار کانال") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator()
                else if (data == null) Text("آمار در دسترس نیست.")
                else {
                    AnalyticsRow("اعضای کانال", data!!.members)
                    AnalyticsRow("پیام‌های ثبت‌شده", data!!.messages)
                    AnalyticsRow("بازدید/رسید خواندن ثبت‌شده", data!!.readReceipts)
                    AnalyticsRow("خوانندگان منحصربه‌فرد", data!!.uniqueReaders)
                    AnalyticsRow("اعضای فعال در ۷ روز اخیر", data!!.activeMembers7d)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
        dismissButton = { TextButton(onClick = {
            scope.launch { loading = true; data = runCatching { repository.getConversationAnalytics(conversationId) }.getOrNull(); loading = false }
        }) { Text("تازه‌سازی") } }
    )
}

@Composable
private fun AnalyticsRow(label: String, value: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
    }
}
