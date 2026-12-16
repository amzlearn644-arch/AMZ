package com.amz.messenger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.data.*
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AMZMessengerTheme { MessengerRoot() } }
    }
}

private val BrandBlue = Color(0xFF229ED9)
private val NightBackground = Color(0xFF101A24)
private val NightSurface = Color(0xFF172431)
private object ThemeBridge {
    var dark = true
    var setDark: (Boolean) -> Unit = {}
}

@Composable
private fun AMZMessengerTheme(content: @Composable () -> Unit) {
    var dark by remember { mutableStateOf(true) }
    ThemeBridge.dark = dark
    ThemeBridge.setDark = { dark = it }
    val scheme = if (dark) darkColorScheme(
        primary = BrandBlue, secondary = Color(0xFF74C7E8),
        background = NightBackground, surface = NightSurface,
        onBackground = Color(0xFFEAF2F7), onSurface = Color(0xFFEAF2F7)
    ) else lightColorScheme(
        primary = Color(0xFF168CC5), secondary = Color(0xFF64B7D9),
        background = Color(0xFFF4F7FA), surface = Color.White
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
    }
}

@Composable
private fun MessengerRoot() {
    val auth = remember { AuthRepository() }
    val chats = remember { ChatRepository() }
    val scope = rememberCoroutineScope()
    var userId by remember { mutableStateOf(auth.currentUserId()) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userId) {
        if (userId != null) {
            runCatching {
                profile = chats.getProfile(userId!!)
                chats.updateLastSeen(userId!!)
            }.onFailure { notice = it.message ?: "دریافت پروفایل ناموفق بود." }
        } else profile = null
    }

    if (userId == null) {
        AuthScreen(
            busy, notice, { notice = null },
            onLogin = { username, password ->
                busy = true
                scope.launch {
                    runCatching { auth.signIn(username, password) }
                        .onSuccess { userId = auth.currentUserId(); notice = null }
                        .onFailure { notice = it.message ?: "ورود ناموفق بود." }
                    busy = false
                }
            },
            onRegister = { username, displayName, password ->
                busy = true
                scope.launch {
                    runCatching { auth.register(username, displayName, password) }
                        .onSuccess { userId = auth.currentUserId(); notice = null }
                        .onFailure { notice = it.message ?: "ثبت‌نام ناموفق بود." }
                    busy = false
                }
            }
        )
    } else {
        MainShell(
            userId = userId!!, profile = profile, chats = chats, auth = auth, notice = notice,
            onNotice = { notice = it }, onClearNotice = { notice = null },
            onSignOut = {
                scope.launch {
                    runCatching { auth.signOut() }
                    userId = null
                }
            }
        )
    }
}

@Composable
private fun AuthScreen(
    busy: Boolean,
    notice: String?,
    onClear: () -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var registering by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = RoundedCornerShape(28.dp), color = BrandBlue, modifier = Modifier.size(82.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Chat, null, tint = Color.White, modifier = Modifier.size(42.dp)) }
            }
            Spacer(Modifier.height(18.dp))
            Text("AMZ Messenger", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("پیام‌رسان سریع و ساده", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(username, { username = it.trim() }, label = { Text("نام کاربری") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (registering) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(displayName, { displayName = it }, label = { Text("نام نمایشی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                password, { password = it }, label = { Text("رمز عبور") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            if (registering) Text("حداقل ۸ کاراکتر", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
            if (!notice.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(notice, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                TextButton(onClick = onClear) { Text("بستن") }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { if (registering) onRegister(username, displayName, password) else onLogin(username, password) },
                enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(if (busy) "در حال انجام..." else if (registering) "ساخت حساب" else "ورود") }
            TextButton(onClick = { registering = !registering; onClear() }) {
                Text(if (registering) "حساب داری؟ وارد شو" else "حساب نداری؟ ثبت‌نام کن")
            }
            Text("برای ثبت‌نام فقط نام کاربری و رمز عبور لازم است.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
        }
    }
}

private enum class MainTab { CHATS, CONTACTS, SAVED, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(
    userId: String,
    profile: Profile?,
    chats: ChatRepository,
    auth: AuthRepository,
    notice: String?,
    onNotice: (String) -> Unit,
    onClearNotice: () -> Unit,
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(MainTab.CHATS) }
    var conversations by remember { mutableStateOf<List<ConversationItem>>(emptyList()) }
    var selected by remember { mutableStateOf<ConversationItem?>(null) }
    var showNewChat by remember { mutableStateOf(false) }
    var showNewChannel by remember { mutableStateOf(false) }
    var includeArchived by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            runCatching { chats.getConversations(userId, includeArchived) }
                .onSuccess { conversations = it }
                .onFailure { onNotice(it.message ?: "گفتگوها بارگذاری نشدند.") }
        }
    }
    LaunchedEffect(userId, includeArchived) { reload() }

    if (selected != null) {
        ChatScreen(selected!!, userId, chats, auth, { selected = null; reload() }, onNotice)
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            when (tab) {
                                MainTab.CHATS -> if (includeArchived) "بایگانی" else "AMZ Chat"
                                MainTab.CONTACTS -> "مخاطبین"
                                MainTab.SAVED -> "پیام‌های ذخیره‌شده"
                                MainTab.SETTINGS -> "تنظیمات"
                            },
                            fontWeight = FontWeight.Bold
                        )
                        if (tab == MainTab.CHATS) Text("پیام‌رسان خصوصی", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
                    }
                },
                actions = {
                    if (tab == MainTab.CHATS || tab == MainTab.CONTACTS) {
                        IconButton(onClick = { showNewChat = true }) { Icon(Icons.Filled.Search, "جستجو") }
                        IconButton(onClick = { showNewChannel = true }) { Icon(Icons.Filled.Add, "ساخت کانال") }
                    }
                    if (tab == MainTab.CHATS) IconButton(onClick = { includeArchived = !includeArchived }) {
                        Icon(Icons.Filled.Archive, "بایگانی")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == MainTab.CHATS, { tab = MainTab.CHATS; includeArchived = false }, { Icon(Icons.Filled.Chat, null) }, label = { Text("گفتگوها") })
                NavigationBarItem(tab == MainTab.CONTACTS, { tab = MainTab.CONTACTS }, { Icon(Icons.Filled.Person, null) }, label = { Text("مخاطبین") })
                NavigationBarItem(tab == MainTab.SAVED, { tab = MainTab.SAVED }, { Icon(Icons.Filled.Check, null) }, label = { Text("ذخیره‌ها") })
                NavigationBarItem(tab == MainTab.SETTINGS, { tab = MainTab.SETTINGS }, { Icon(Icons.Filled.Settings, null) }, label = { Text("تنظیمات") })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!notice.isNullOrBlank()) {
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(notice, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                    IconButton(onClick = onClearNotice) { Icon(Icons.Filled.Close, "بستن") }
                }
            }
            when (tab) {
                MainTab.CHATS -> {
                    if (conversations.isEmpty()) EmptyState("هنوز گفتگویی نداری", "با علامت جستجو یک نفر را پیدا کن.")
                    else LazyColumn {
                        items(conversations, key = { it.conversation.id }) { item -> ConversationRow(item) { selected = item } }
                    }
                }
                MainTab.CONTACTS -> ContactsScreen(chats, onOpen = { peer ->
                    scope.launch {
                        runCatching {
                            val id = chats.createDirect(peer.id)
                            val fresh = chats.getConversations(userId)
                            conversations = fresh
                            selected = fresh.firstOrNull { it.conversation.id == id }
                        }.onFailure { onNotice(it.message ?: "ساخت گفتگو ناموفق بود.") }
                    }
                })
                MainTab.SAVED -> SavedScreen(userId, chats)
                MainTab.SETTINGS -> SettingsScreen(
                    profile, includeArchived,
                    onArchived = { includeArchived = it; tab = MainTab.CHATS },
                    onSignOut = onSignOut,
                    onCreateChannel = { showNewChannel = true }
                )
            }
        }
    }

    if (showNewChat) {
        NewChatDialog(chats, onDismiss = { showNewChat = false }, onSelect = { peer ->
            showNewChat = false
            scope.launch {
                runCatching {
                    val id = chats.createDirect(peer.id)
                    reload()
                    val found = chats.getConversations(userId).firstOrNull { it.conversation.id == id }
                    if (found != null) selected = found
                }.onFailure { onNotice(it.message ?: "ساخت گفتگو ناموفق بود.") }
            }
        }, onCreateGroup = { title, selectedUsers ->
            showNewChat = false
            scope.launch {
                runCatching { chats.createGroup(title, selectedUsers.map { it.id }) }
                    .onSuccess { reload() }
                    .onFailure { onNotice(it.message ?: "ساخت گروه ناموفق بود.") }
            }
        })
    }

    if (showNewChannel) {
        NewChannelDialog({ showNewChannel = false }) { title, desc ->
            showNewChannel = false
            scope.launch {
                runCatching { chats.createChannel(title, desc) }
                    .onSuccess { reload(); onNotice("کانال ساخته شد.") }
                    .onFailure { onNotice(it.message ?: "ساخت کانال ناموفق بود.") }
            }
        }
    }
}

@Composable
private fun ConversationRow(item: ConversationItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(item.title)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.muted) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.NotificationsOff, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(item.subtitle, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f), fontSize = 12.sp)
        }
        Text(when (item.conversation.conversationType) { "group" -> "گروه"; "channel" -> "کانال"; else -> "" }, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
    }
    Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .06f), modifier = Modifier.padding(start = 80.dp))
}

@Composable
private fun ContactsScreen(chats: ChatRepository, onOpen: (Profile) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = query, onValueChange = {
                query = it
                scope.launch { results = runCatching { chats.searchUsers(it) }.getOrDefault(emptyList()) }
            },
            modifier = Modifier.fillMaxWidth(), label = { Text("جستجوی نام کاربری") },
            leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn {
            items(results, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.displayName)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(p.displayName, fontWeight = FontWeight.SemiBold)
                        Text("@${p.username}", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewChatDialog(
    chats: ChatRepository,
    onDismiss: () -> Unit,
    onSelect: (Profile) -> Unit,
    onCreateGroup: (String, List<Profile>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var groupTitle by remember { mutableStateOf("") }
    var groupMode by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var selectedUsers by remember { mutableStateOf<List<Profile>>(emptyList()) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (groupMode) "ساخت گروه" else "گفتگوی جدید") },
        text = {
            Column {
                if (groupMode) {
                    OutlinedTextField(groupTitle, { groupTitle = it }, label = { Text("نام گروه") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text("اعضا: ${selectedUsers.joinToString { it.username }}", fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = query, onValueChange = {
                        query = it
                        scope.launch { results = runCatching { chats.searchUsers(it) }.getOrDefault(emptyList()) }
                    },
                    label = { Text("جستجوی نام کاربری") }, singleLine = true
                )
                LazyColumn(Modifier.height(180.dp)) {
                    items(results, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (!groupMode) onSelect(p)
                            else if (selectedUsers.none { it.id == p.id }) selectedUsers = selectedUsers + p
                        }.padding(9.dp)) { Text("${p.displayName}  @${p.username}") }
                    }
                }
            }
        },
        confirmButton = {
            if (groupMode) TextButton(
                enabled = groupTitle.isNotBlank() && selectedUsers.isNotEmpty(),
                onClick = { onCreateGroup(groupTitle, selectedUsers) }
            ) { Text("ساخت گروه") }
            else TextButton(onClick = { groupMode = true }) { Text("ساخت گروه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun NewChannelDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت کانال عمومی") },
        text = {
            Column {
                OutlinedTextField(title, { title = it }, label = { Text("نام کانال") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(description, { description = it }, label = { Text("توضیحات") }, minLines = 2)
            }
        },
        confirmButton = { TextButton(enabled = title.length >= 2, onClick = { onCreate(title, description) }) { Text("ساخت") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun SavedScreen(userId: String, chats: ChatRepository) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    LaunchedEffect(userId) { messages = runCatching { chats.getSavedMessages(userId) }.getOrDefault(emptyList()) }
    if (messages.isEmpty()) EmptyState("پیام ذخیره‌شده‌ای نیست", "از منوی هر پیام می‌توانی آن را ذخیره کنی.")
    else LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        items(messages, key = { it.id }) { MessageBubble(it, userId, onLongClick = {}) }
    }
}

@Composable
private fun SettingsScreen(
    profile: Profile?,
    includeArchived: Boolean,
    onArchived: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onCreateChannel: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile?.displayName ?: "A", 58)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(profile?.displayName ?: "حساب کاربری", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("@${profile?.username ?: ""}", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f))
            }
        }
        Divider()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("نمایش پیام‌های بایگانی‌شده")
            Switch(checked = includeArchived, onCheckedChange = onArchived)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DarkMode, null)
            Spacer(Modifier.width(10.dp))
            Text("پوسته")
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { ThemeBridge.setDark(!ThemeBridge.dark) }) { Text(if (ThemeBridge.dark) "تیره" else "روشن") }
        }
        OutlinedButton(onClick = onCreateChannel, modifier = Modifier.fillMaxWidth()) { Text("ساخت کانال عمومی") }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("خروج از حساب") }
        Text("AMZ Messenger • نسخه ۰٫۱", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f), fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(
    item: ConversationItem,
    userId: String,
    chats: ChatRepository,
    auth: AuthRepository,
    onBack: () -> Unit,
    onNotice: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var messageText by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching { chats.uploadFile(context, uri, item.conversation.id, userId) }
                .onFailure { onNotice(it.message ?: "ارسال فایل ناموفق بود.") }
        }
    }

    suspend fun refresh() {
        messages = runCatching { chats.getMessages(item.conversation.id) }.getOrDefault(emptyList())
        runCatching { chats.markRead(item.conversation.id, userId) }
    }

    LaunchedEffect(item.conversation.id) {
        refresh()
        val token = auth.accessToken()
        if (!token.isNullOrBlank()) {
            val channel = SupabaseProvider.client.channel("messages-${item.conversation.id}")
            channel.updateAuth(token)
            val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "messages"
                filter("conversation_id", FilterOperator.EQ, item.conversation.id)
            }
            channel.subscribe()
            try { changes.collect { refresh() } }
            finally { SupabaseProvider.client.realtime.removeAllChannels() }
        }
    }

    if (editMessage != null) {
        var editedText by remember(editMessage?.id) { mutableStateOf(editMessage?.body.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editMessage = null },
            title = { Text("ویرایش پیام") },
            text = { OutlinedTextField(editedText, { editedText = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    val target = editMessage ?: return@TextButton
                    scope.launch {
                        runCatching { chats.editMessage(target.id, editedText) }
                            .onFailure { onNotice(it.message ?: "ویرایش انجام نشد.") }
                        refresh()
                        editMessage = null
                    }
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { editMessage = null }) { Text("لغو") } }
        )
    }

    if (selectedMessage != null) {
        val target = selectedMessage!!
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            title = { Text("مدیریت پیام") },
            text = { Text(target.body, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                Column {
                    TextButton(onClick = { replyTo = target; selectedMessage = null }) { Text("پاسخ به پیام") }
                    TextButton(onClick = {
                        scope.launch { runCatching { chats.saveMessage(userId, target.id) }.onFailure { onNotice(it.message ?: "ذخیره نشد.") } }
                        selectedMessage = null
                    }) { Text("ذخیره در پیام‌های ذخیره‌شده") }
                    TextButton(onClick = {
                        scope.launch { runCatching { chats.react(target.id, userId, "👍") }.onFailure { onNotice(it.message ?: "واکنش ثبت نشد.") } }
                        selectedMessage = null
                    }) { Text("واکنش 👍") }
                    if (target.senderId == userId && target.deletedAt == null) {
                        TextButton(onClick = { editMessage = target; selectedMessage = null }) { Text("ویرایش") }
                        TextButton(onClick = {
                            scope.launch { runCatching { chats.deleteMessage(target.id) }; refresh() }
                            selectedMessage = null
                        }) { Text("حذف برای همه") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { selectedMessage = null }) { Text("بستن") } }
        )
    }

    if (showSearch) {
        AlertDialog(
            onDismissRequest = { showSearch = false },
            title = { Text("جستجو در گفتگو") },
            text = {
                Column {
                    OutlinedTextField(searchText, { searchText = it }, label = { Text("عبارت جستجو") })
                    TextButton(onClick = {
                        scope.launch {
                            searchResults = runCatching { chats.searchMessages(item.conversation.id, searchText) }.getOrDefault(emptyList())
                        }
                    }) { Text("جستجو") }
                    LazyColumn(Modifier.height(220.dp)) {
                        items(searchResults, key = { it.id }) { Text(it.body, Modifier.padding(6.dp)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearch = false }) { Text("تمام") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(item.title, fontWeight = FontWeight.Bold)
                        Text(item.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f))
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") } },
                actions = {
                    IconButton(onClick = { showSearch = true }) { Icon(Icons.Filled.Search, "جستجو در گفتگو") }
                    IconButton(onClick = { onNotice("تماس صوتی در این نسخه هنوز فعال نشده است.") }) { Icon(Icons.Filled.Call, "تماس صوتی") }
                    IconButton(onClick = { onNotice("تماس تصویری در این نسخه هنوز فعال نشده است.") }) { Icon(Icons.Filled.VideoCall, "تماس تصویری") }
                }
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 9.dp, vertical = 7.dp)) {
                if (replyTo != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("پاسخ به: ${replyTo?.body}", modifier = Modifier.weight(1f), maxLines = 1, fontSize = 12.sp)
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Filled.Close, "لغو پاسخ") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { filePicker.launch("*/*") }) { Icon(Icons.Filled.AttachFile, "ارسال فایل") }
                    OutlinedTextField(
                        messageText, { messageText = it }, modifier = Modifier.weight(1f),
                        placeholder = { Text("پیام...", fontSize = 14.sp) },
                        maxLines = 4, shape = RoundedCornerShape(24.dp)
                    )
                    IconButton(
                        enabled = messageText.isNotBlank() && !busy,
                        onClick = {
                            val text = messageText
                            messageText = ""
                            busy = true
                            scope.launch {
                                runCatching { chats.sendText(item.conversation.id, userId, text, replyTo?.id) }
                                    .onFailure { onNotice(it.message ?: "ارسال پیام ناموفق بود."); messageText = text }
                                replyTo = null
                                refresh()
                                busy = false
                            }
                        }
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "ارسال", tint = BrandBlue) }
                }
                Text("عکس و ویدئو قابل ارسال نیستند؛ فایل و فایل صوتی مجاز است.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f), modifier = Modifier.padding(start = 46.dp, top = 2.dp))
            }
        }
    ) { padding ->
        if (messages.isEmpty()) EmptyState("گفتگو شروع نشده", "اولین پیام را بفرست.")
        else LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp, vertical = 8.dp)) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(message, userId, onLongClick = { selectedMessage = message })
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(message: ChatMessage, userId: String, onLongClick: () -> Unit) {
    val mine = message.senderId == userId
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            modifier = Modifier.padding(vertical = 4.dp).fillMaxWidth(.86f).combinedClickable(onClick = {}, onLongClick = onLongClick),
            shape = RoundedCornerShape(
                topStart = 17.dp, topEnd = 17.dp,
                bottomStart = if (mine) 17.dp else 5.dp,
                bottomEnd = if (mine) 5.dp else 17.dp
            ),
            color = if (mine) BrandBlue.copy(alpha = if (ThemeBridge.dark) .25f else .12f) else MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (message.replyTo != null) Text("پاسخ به پیام قبلی", color = BrandBlue, fontSize = 10.sp)
                Text(if (message.deletedAt != null) "این پیام حذف شد" else message.body)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (message.editedAt != null) Text("ویرایش‌شده ", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f))
                    Text(message.createdAt.take(16).replace("T", " "), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f))
                    if (mine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Check, null, tint = BrandBlue, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int = 48) {
    Surface(shape = CircleShape, color = BrandBlue.copy(alpha = .16f), modifier = Modifier.size(size.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = BrandBlue, fontWeight = FontWeight.Bold, fontSize = (size / 2.4).sp)
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(26.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = BrandBlue.copy(alpha = .12f), modifier = Modifier.size(70.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Chat, null, tint = BrandBlue, modifier = Modifier.size(32.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f), fontSize = 13.sp)
        }
    }
}
