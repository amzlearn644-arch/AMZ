package com.rozhinagram.experimental

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rozhinagram.port.domain.*
import kotlinx.coroutines.delay

private val ScreenAccent = Color(0xFF229ED9)
private val ScreenPanel = Color(0xFF17212B)
private val ScreenMuted = Color(0xFF9EAFBE)

@Composable
internal fun GroupCreationDialog(
    contactsRepository: ContactsRepository,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Contact>()) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (query.trim().length < 3) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        searching = true
        when (val result = contactsRepository.search(query.trim())) {
            is RepositoryResult.Success -> results = result.value
            is RepositoryResult.Failure -> results = emptyList()
        }
        searching = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت گروه جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it.take(128) },
                    label = { Text("نام گروه") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = query, onValueChange = { query = it },
                    label = { Text("جستجوی اعضا (حداقل ۳ حرف)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("اعضای انتخاب‌شده: ${selectedIds.size}", color = ScreenMuted, fontSize = 12.sp)
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(results, key = { it.id }) { contact ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (contact.id in selectedIds) selectedIds.remove(contact.id) else selectedIds.add(contact.id)
                        }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = contact.id in selectedIds, onCheckedChange = {
                                if (it) selectedIds.add(contact.id) else selectedIds.remove(contact.id)
                            })
                            Column {
                                Text(contact.displayName)
                                Text("@${contact.username.orEmpty()}", color = ScreenMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.trim().length >= 2 && selectedIds.isNotEmpty(),
                onClick = { onCreate(title.trim(), selectedIds.toList()) }) { Text("ساخت گروه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
internal fun ChannelCreationDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean, String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت کانال جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(128) }, label = { Text("نام کانال") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(500) }, label = { Text("توضیحات") }, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = isPublic, onClick = { isPublic = true })
                    Text("عمومی")
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = !isPublic, onClick = { isPublic = false })
                    Text("خصوصی")
                }
                if (isPublic) OutlinedTextField(
                    username, { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' }.take(32) },
                    label = { Text("شناسه عمومی (حداقل ۴ حرف)") }, singleLine = true,
                    prefix = { Text("@") }
                )
                Text("در کانال فقط مدیر و مالک اجازه ارسال پیام دارند.", color = ScreenMuted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = title.trim().length >= 2 && (!isPublic || username.length >= 4),
                onClick = { onCreate(title.trim(), description.trim(), isPublic, username.takeIf { isPublic }) }) {
                Text("ساخت کانال")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
internal fun ChannelDiscoveryScreen(
    repository: ApiMessagingRepository?,
    onOpen: (ChatSummary) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ChatSummary>()) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(query, repository) {
        if (query.trim().length < 2 || repository == null) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        loading = true
        when (val result = repository.discoverChannels(query.trim())) {
            is RepositoryResult.Success -> { results = result.value; message = null }
            is RepositoryResult.Failure -> { results = emptyList(); message = result.reason }
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text("کشف کانال‌ها", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("قبل از عضویت می‌توانی محتوای کانال عمومی را ببینی.", color = ScreenMuted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("نام کانال یا شناسه عمومی") }, singleLine = true)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        if (query.length < 2) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("برای جستجو حداقل ۲ حرف وارد کن", color = ScreenMuted)
            }
        } else if (results.isEmpty() && !loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("کانال عمومی پیدا نشد", color = ScreenMuted)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(results, key = { it.id }) { channel ->
                    Row(Modifier.fillMaxWidth().background(ScreenPanel, RoundedCornerShape(14.dp))
                        .clickable { onOpen(channel) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(channel.title, fontWeight = FontWeight.SemiBold)
                            Text(channel.username?.let { "@$it" } ?: "کانال عمومی",
                                color = ScreenMuted, fontSize = 11.sp)
                        }
                        Text(if (channel.isJoined) "عضو هستی" else "مشاهده",
                            color = ScreenAccent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
