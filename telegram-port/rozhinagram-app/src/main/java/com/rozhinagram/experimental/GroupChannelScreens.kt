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
import kotlinx.coroutines.launch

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
    onOpen: (ChatSummary) -> Unit,
    onInviteJoined: (ChatSummary) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ChatSummary>()) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var invitePreview by remember { mutableStateOf<ChatSummary?>(null) }
    var inviteDescription by remember { mutableStateOf("") }
    var inviteLastMessages by remember { mutableStateOf(emptyList<String>()) }
    var inviteStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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
        Spacer(Modifier.height(12.dp))
        Text("ورود با کد دعوت خصوصی", fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(inviteCode, { inviteCode = it.trim() }, modifier = Modifier.weight(1f),
                label = { Text("کد دعوت") }, singleLine = true)
            Spacer(Modifier.width(8.dp))
            Button(enabled = repository != null && inviteCode.length >= 12, onClick = {
                scope.launch {
                    when (val result = repository?.previewInvite(inviteCode)) {
                        is RepositoryResult.Success -> {
                            val json = result.value
                            val channel = ChatSummary(
                                id = json.getString("chatId"),
                                title = json.optString("title", "گفتگو"),
                                lastMessage = "",
                                isChannel = json.optString("kind") == "channel",
                                isGroup = json.optString("kind") == "group",
                                username = json.optString("username").takeIf { it.isNotBlank() },
                                isJoined = json.optBoolean("joined", false),
                                canPost = json.optBoolean("canPost", false),
                                isOwner = json.optBoolean("isOwner", false)
                            )
                            invitePreview = channel
                            inviteDescription = json.optString("description")
                            inviteLastMessages = buildList {
                                val messages = json.optJSONArray("messages")
                                if (messages != null) for (i in 0 until messages.length()) {
                                    val body = messages.optJSONObject(i)?.optString("text").orEmpty()
                                    if (body.isNotBlank()) add(body)
                                }
                            }.takeLast(3)
                            inviteStatus = null
                        }
                        is RepositoryResult.Failure -> { invitePreview = null; inviteStatus = result.reason }
                        null -> inviteStatus = "سرور در دسترس نیست."
                    }
                }
            }) { Text("بررسی") }
        }
        invitePreview?.let { preview ->
            Card(colors = CardDefaults.cardColors(containerColor = ScreenPanel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(preview.title, fontWeight = FontWeight.Bold)
                    if (inviteDescription.isNotBlank()) Text(inviteDescription, color = ScreenMuted, fontSize = 12.sp)
                    inviteLastMessages.forEach { Text(it, color = ScreenMuted, maxLines = 2, fontSize = 11.sp) }
                    Button(onClick = {
                        if (preview.isJoined) {
                            onInviteJoined(preview.copy(canPost = preview.canPost, isOwner = preview.isOwner))
                        } else {
                            scope.launch {
                                when (val result = repository?.joinInvite(inviteCode)) {
                                    is RepositoryResult.Success -> onInviteJoined(preview.copy(isJoined = true))
                                    is RepositoryResult.Failure -> inviteStatus = result.reason
                                    null -> inviteStatus = "سرور در دسترس نیست."
                                }
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (preview.isJoined) "باز کردن گفتگو" else "عضویت و ورود")
                    }
                }
            }
        }
        inviteStatus?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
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


@Composable
internal fun ChatManagementDialog(
    chat: ChatSummary,
    repository: ApiMessagingRepository,
    contactsRepository: ContactsRepository,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var members by remember { mutableStateOf(emptyList<ChatMember>()) }
    var query by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    suspend fun refreshMembers() {
        loading = true
        when (val result = repository.loadMembers(chat.id)) {
            is RepositoryResult.Success -> { members = result.value; status = null }
            is RepositoryResult.Failure -> status = result.reason
        }
        loading = false
    }

    LaunchedEffect(chat.id) { refreshMembers() }
    LaunchedEffect(query) {
        if (query.trim().length < 3) {
            contacts = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        when (val result = contactsRepository.search(query.trim())) {
            is RepositoryResult.Success -> contacts = result.value.filter { candidate -> members.none { it.id == candidate.id } }
            is RepositoryResult.Failure -> contacts = emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (chat.isChannel) "مدیریت کانال" else "مدیریت گروه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("اعضا: ${members.size}", color = ScreenMuted, fontSize = 12.sp)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(members, key = { it.id }) { member ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("@${member.username}", fontWeight = FontWeight.Medium)
                                Text(member.role, color = ScreenMuted, fontSize = 11.sp)
                            }
                            if (chat.isOwner && member.role != "owner") {
                                TextButton(onClick = {
                                    scope.launch {
                                        val nextRole = if (member.role == "admin") {
                                            if (chat.isChannel) "subscriber" else "member"
                                        } else "admin"
                                        when (val result = repository.setMemberRole(chat.id, member.id, nextRole)) {
                                            is RepositoryResult.Success -> refreshMembers()
                                            is RepositoryResult.Failure -> status = result.reason
                                        }
                                    }
                                }) { Text(if (member.role == "admin") "لغو مدیریت" else "مدیر") }
                            }
                            if ((chat.isOwner || chat.canPost) && member.role != "owner") {
                                TextButton(onClick = {
                                    scope.launch {
                                        when (val result = repository.removeMember(chat.id, member.id)) {
                                            is RepositoryResult.Success -> refreshMembers()
                                            is RepositoryResult.Failure -> status = result.reason
                                        }
                                    }
                                }) { Text("حذف") }
                            }
                        }
                    }
                }
                if (chat.isOwner || chat.canPost) {
                    HorizontalDivider(color = ScreenMuted.copy(alpha = .3f))
                    OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("افزودن عضو با نام کاربری") }, singleLine = true)
                    LazyColumn(Modifier.heightIn(max = 140.dp)) {
                        items(contacts, key = { it.id }) { contact ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(contact.displayName)
                                    Text("@${contact.username.orEmpty()}", color = ScreenMuted, fontSize = 11.sp)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        when (val result = repository.addMembers(chat.id, listOf(contact.id))) {
                                            is RepositoryResult.Success -> { query = ""; refreshMembers() }
                                            is RepositoryResult.Failure -> status = result.reason
                                        }
                                    }
                                }) { Text("افزودن") }
                            }
                        }
                    }
                }
                status?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )
}
