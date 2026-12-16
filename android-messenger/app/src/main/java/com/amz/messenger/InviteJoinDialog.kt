package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import kotlinx.coroutines.launch

@Composable
fun InviteJoinDialog(repository: ChatRepository, onDismiss: () -> Unit, onJoined: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پیوستن با لینک دعوت") },
        text = {
            Column {
                Text("لینک یا کد دعوت گروه را وارد کن.")
                OutlinedTextField(link, { link = it.take(300) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("لینک یا کد دعوت") })
            }
        },
        confirmButton = {
            TextButton(enabled = link.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { repository.requestJoinByInvite(link) }
                        .onSuccess { requestId ->
                            onDismiss()
                            if (requestId == null) {
                                onJoined()
                                onError("به گفتگو پیوستی.")
                            } else onError("درخواست عضویت ارسال شد؛ پس از تأیید مدیر به گروه اضافه می‌شوی.")
                        }
                        .onFailure { onError(it.message ?: "پیوستن به گفتگو ناموفق بود.") }
                    busy = false
                }
            }) { Text(if (busy) "در حال ارسال..." else "ارسال درخواست") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}
