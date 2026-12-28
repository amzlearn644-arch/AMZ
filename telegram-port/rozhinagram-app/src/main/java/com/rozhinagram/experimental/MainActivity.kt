package com.rozhinagram.experimental

import android.os.Bundle
import android.app.Activity
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import me.pushy.sdk.Pushy
import com.rozhinagram.port.data.LocalMockRepositories
import com.rozhinagram.port.domain.AuthRepository
import com.rozhinagram.port.domain.ChatRepository
import com.rozhinagram.port.domain.ContactsRepository
import com.rozhinagram.port.domain.ChatMessage
import com.rozhinagram.port.domain.ChatSummary
import com.rozhinagram.port.domain.Contact
import com.rozhinagram.port.domain.RepositoryResult
import com.rozhinagram.port.domain.SendMessageCommand
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

private val Navy = Color(0xFF0E1621)
private val Panel = Color(0xFF17212B)
private val Accent = Color(0xFF229ED9)
private val Incoming = Color(0xFF182533)
private val Outgoing = Color(0xFF24435A)
private val Muted = Color(0xFF9EAFBE)

private enum class HomeTab { CHATS, CONTACTS, CHANNELS, SETTINGS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.PUSHY_APP_ID.isNotBlank()) Pushy.setAppId(BuildConfig.PUSHY_APP_ID, this)
        Pushy.listen(this)
        window.statusBarColor = android.graphics.Color.rgb(14, 22, 33)
        window.navigationBarColor = android.graphics.Color.rgb(14, 22, 33)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Accent, background = Navy, surface = Panel,
                    onBackground = Color(0xFFE7EEF5), onSurface = Color(0xFFE7EEF5)
                )) { RozhinagramPrototype() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val state = getSharedPreferences(PushReceiver.PUSH_STATE, MODE_PRIVATE)
        state.edit().putBoolean("foreground", true).apply()
        val activeChatId = state.getString("active_chat_id", null)
        val token = AuthTokenStore(this).get("pushy_device_token")
        if (!token.isNullOrBlank() && BuildConfig.API_BASE_URL.isNotBlank()) {
            lifecycleScope.launch(Dispatchers.IO) {
                ApiMessagingRepository(this@MainActivity, BuildConfig.API_BASE_URL)
                    .updatePushPresence(token, activeChatId)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        getSharedPreferences(PushReceiver.PUSH_STATE, MODE_PRIVATE).edit()
            .putBoolean("foreground", false).apply()
        val token = AuthTokenStore(this).get("pushy_device_token")
        if (!token.isNullOrBlank() && BuildConfig.API_BASE_URL.isNotBlank()) {
            lifecycleScope.launch(Dispatchers.IO) {
                ApiMessagingRepository(this@MainActivity, BuildConfig.API_BASE_URL).updatePushPresence(token, null)
            }
        }
    }
}

@Composable
private fun RozhinagramPrototype() {
    val context = LocalContext.current
    val repository = remember(context) { LocalMockRepositories(context = context) }
    val authRepository: AuthRepository = remember {
        if (BuildConfig.API_BASE_URL.isBlank()) repository
        else ApiAuthRepository(context, BuildConfig.API_BASE_URL)
    }
    val remoteAuthEnabled = BuildConfig.API_BASE_URL.isNotBlank()
    val apiMessaging = remember { if (remoteAuthEnabled) ApiMessagingRepository(context, BuildConfig.API_BASE_URL) else null }
    val chatRepository: ChatRepository = apiMessaging ?: repository
    val contactsRepository: ContactsRepository = apiMessaging ?: repository
    val activity = context as? Activity
    val pushyRepository = remember(activity, apiMessaging) {
        if (activity != null && apiMessaging != null) PushyDeviceRepository(activity, apiMessaging) else null
    }
    val scope = rememberCoroutineScope()
    var pushStatus by remember { mutableStateOf<String?>(null) }
    val pushPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            scope.launch {
                when (val result = pushyRepository?.registerCurrentDevice()) {
                    is RepositoryResult.Success -> pushStatus = "اعلان‌های Pushy فعال شدند."
                    is RepositoryResult.Failure -> pushStatus = result.reason
                    null -> pushStatus = "سرور مستقل در دسترس نیست."
                }
            }
        } else {
            pushStatus = "اجازه نمایش اعلان داده نشد."
        }
    }
    fun enablePushNotifications() {
        val pushRepository = pushyRepository
        if (pushRepository == null) {
            pushStatus = "ابتدا باید سرور مستقل تنظیم شود."
            return
        }
        scope.launch {
            when (val ready = pushRepository.isPushEnabled()) {
                is RepositoryResult.Failure -> pushStatus = ready.reason
                is RepositoryResult.Success -> {
                    if (!ready.value) {
                        pushStatus = "کلید Pushy روی سرور تنظیم نشده؛ هنوز دستگاهی ثبت نمی‌شود."
                    } else if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        pushPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        when (val result = pushRepository.registerCurrentDevice()) {
                            is RepositoryResult.Success -> pushStatus = "اعلان‌های Pushy فعال شدند."
                            is RepositoryResult.Failure -> pushStatus = result.reason
                        }
                    }
                }
            }
        }
    }

    var chats by remember { mutableStateOf(emptyList<ChatSummary>()) }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var selected by remember { mutableStateOf<ChatSummary?>(null) }
    var pendingOpenChatId by remember { mutableStateOf((activity?.intent?.getStringExtra("open_chat_id"))) }
    var messages by remember { mutableStateOf(emptyList<ChatMessage>()) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var draft by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(HomeTab.CHATS) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val messageListState = rememberLazyListState()
    var registeredPhone by remember { mutableStateOf<String?>(null) }
    var registeredUsername by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }
    var authChecking by remember { mutableStateOf(remoteAuthEnabled) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showChannelDialog by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editDraft by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var privateInviteCode by remember { mutableStateOf<String?>(null) }
    var showManagementDialog by remember { mutableStateOf(false) }

    LaunchedEffect(registeredPhone, remoteAuthEnabled, pushyRepository) {
        if (registeredPhone != null && remoteAuthEnabled && pushyRepository != null) {
            val prefs = context.getSharedPreferences(PushReceiver.PUSH_STATE, android.content.Context.MODE_PRIVATE)
            val alreadyPrompted = prefs.getBoolean("push_permission_prompted", false)
            val existingToken = AuthTokenStore(context).get("pushy_device_token").orEmpty()
            if (!alreadyPrompted && existingToken.isBlank()) {
                when (val ready = pushyRepository.isPushEnabled()) {
                    is RepositoryResult.Success -> if (ready.value) {
                        prefs.edit().putBoolean("push_permission_prompted", true).apply()
                        enablePushNotifications()
                    } else {
                        pushStatus = "اعلان Pushy تا تنظیم کلید سرور غیرفعال می‌ماند."
                    }
                    is RepositoryResult.Failure -> pushStatus = ready.reason
                }
            }
        }
    }


    LaunchedEffect(authRepository) {
        val remote = authRepository as? ApiAuthRepository
        if (remote != null) {
            when (val restored = remote.restoreSession()) {
                is RepositoryResult.Success -> {
                    registeredPhone = restored.value.phone
                    registeredUsername = restored.value.username
                }
                is RepositoryResult.Failure -> Unit
            }
        }
        authChecking = false
    }

    if (authChecking) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Accent)
        }
        return
    }

    if (registeredPhone == null || registeredUsername == null) {
        RegistrationScreen(authError = authError, onSubmit = { login, identifier, username, password ->
            scope.launch {
                val result = if (login) authRepository.login(identifier, password)
                    else authRepository.register(identifier, username, password)
                when (result) {
                    is RepositoryResult.Success -> {
                        registeredPhone = result.value.phone
                        registeredUsername = result.value.username
                        authError = null
                    }
                    is RepositoryResult.Failure -> authError = result.reason
                }
            }
        })
        return
    }

    LaunchedEffect(pendingOpenChatId, chats) {
        val requestedId = pendingOpenChatId ?: return@LaunchedEffect
        val chat = chats.firstOrNull { it.id == requestedId } ?: return@LaunchedEffect
        selected = chat
        tab = HomeTab.CHATS
        pendingOpenChatId = null
    }

    LaunchedEffect(repository) {
        val subscription = chatRepository.observeChats { chats = it }
        try { kotlinx.coroutines.awaitCancellation() }
        finally { subscription.close() }
    }

    LaunchedEffect(tab, search) {
        if (tab == HomeTab.CONTACTS) {
            when (val result = contactsRepository.search(search)) {
                is RepositoryResult.Success -> contacts = result.value
                is RepositoryResult.Failure -> { contacts = emptyList(); error = result.reason }
            }
        }
    }

    LaunchedEffect(selected?.id) {
        context.getSharedPreferences(PushReceiver.PUSH_STATE, android.content.Context.MODE_PRIVATE)
            .edit().putString("active_chat_id", selected?.id).apply()
        if (registeredPhone != null) pushyRepository?.updateActiveChat(selected?.id)
        val chat = selected ?: return@LaunchedEffect
        replyTo = null
        loading = true
        error = null
        var firstLoad = true
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            when (val result = chatRepository.loadMessages(chat.id, 100)) {
                is RepositoryResult.Success -> {
                    messages = result.value
                    chatRepository.markChatRead(chat.id)
                    if (firstLoad) loading = false
                }
                is RepositoryResult.Failure -> {
                    if (firstLoad) {
                        messages = emptyList()
                        error = result.reason
                        loading = false
                    }
                }
            }
            firstLoad = false
            kotlinx.coroutines.delay(2000)
        }
    }

    LaunchedEffect(pushyRepository, selected?.id, registeredPhone) {
        if (pushyRepository != null && registeredPhone != null) {
            while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                val isForeground = context.getSharedPreferences(
                    PushReceiver.PUSH_STATE, android.content.Context.MODE_PRIVATE
                ).getBoolean("foreground", false)
                pushyRepository.updateActiveChat(if (isForeground) selected?.id else null)
                kotlinx.coroutines.delay(3000)
            }
        }
    }

    LaunchedEffect(messages.size, selected?.id) {
        if (messages.isNotEmpty()) messageListState.animateScrollToItem(messages.lastIndex)
    }

    fun sendCurrentMessage() {
        val chat = selected ?: return
        val value = draft.trim()
        if (value.isEmpty() || (chat.isChannel && !chat.canPost)) return
        val replyTarget = replyTo
        draft = ""
        scope.launch {
            when (val result = chatRepository.sendMessage(
                SendMessageCommand(chat.id, value, replyTarget?.id)
            )) {
                is RepositoryResult.Success -> {
                    messages = (messages.filterNot { it.id == result.value.id } + result.value)
                    replyTo = null
                    error = null
                }
                is RepositoryResult.Failure -> { draft = value; error = result.reason }
            }
        }
    }

    val visibleChats = remember(chats, search) {
        if (search.isBlank()) chats else chats.filter {
            it.title.contains(search.trim(), ignoreCase = true) ||
                it.lastMessage.contains(search.trim(), ignoreCase = true)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Panel).padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected != null) {
                    IconButton(onClick = { selected = null; messages = emptyList(); draft = ""; error = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                } else {
                    Icon(Icons.Default.Chat, contentDescription = null, tint = Accent, modifier = Modifier.padding(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(selected?.title ?: "Rozhinagram", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            selected?.isChannel == true && selected?.isJoined == false -> "پیش‌نمایش کانال · هنوز عضو نیستی"
                            selected?.isChannel == true && selected?.canPost == true -> "مدیریت کانال · امکان ارسال پیام"
                            selected?.isChannel == true -> "کانال · فقط مدیران می‌توانند ارسال کنند"
                            selected?.isGroup == true -> "گروه · گفتگو با اعضا"
                            selected != null -> if (remoteAuthEnabled) "گفتگوی آنلاین · همگام‌سازی هر ۲ ثانیه" else "گفتگوی آزمایشی محلی"
                            tab == HomeTab.CHATS -> "گفتگوها · نسخهٔ آزمایشی مستقل"
                            tab == HomeTab.CONTACTS -> if (remoteAuthEnabled) "جستجوی کاربران" else "مخاطبان نمونه"
                            tab == HomeTab.CHANNELS -> "کشف کانال‌های عمومی"
                            else -> "تنظیمات نسخهٔ آزمایشی"
                        }, color = Muted, fontSize = 12.sp
                    )
                }
                if (selected != null && apiMessaging != null && (selected?.isGroup == true || selected?.isChannel == true)) {
                    TextButton(onClick = { showManagementDialog = true }) { Text("اعضا", fontSize = 11.sp) }
                }
                if (selected == null && tab == HomeTab.CHATS && apiMessaging != null) {
                    TextButton(onClick = { showGroupDialog = true }) { Text("گروه +", fontSize = 11.sp) }
                    TextButton(onClick = { showChannelDialog = true }) { Text("کانال +", fontSize = 11.sp) }
                }
                if (selected == null && tab != HomeTab.SETTINGS && tab != HomeTab.CHANNELS) {
                    IconButton(onClick = { searchOpen = !searchOpen; search = "" }) {
                        Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "جستجو", tint = Color.LightGray)
                    }
                }
            }

            if (selected != null) {
                LazyColumn(
                    state = messageListState, modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (loading) item { Text("در حال بارگذاری...", color = Muted) }
                    items(messages.filterNot { it.deleted }, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            replyPreview = message.replyToMessageId?.let { replyId ->
                                messages.firstOrNull { it.id == replyId }?.text
                            },
                            onReply = { replyTo = message },
                            onLongPress = { actionMessage = message }
                        )
                    }
                }
                if (selected?.isChannel == true && selected?.isJoined == false) {
                    Button(onClick = {
                        val chat = selected ?: return@Button
                        scope.launch {
                            when (val joined = apiMessaging?.joinChannel(chat.id)) {
                                is RepositoryResult.Success -> {
                                    val updated = chat.copy(isJoined = true, canPost = false)
                                    selected = updated
                                    chats = chats.filterNot { it.id == updated.id } + updated
                                    error = null
                                }
                                is RepositoryResult.Failure -> error = joined.reason
                                null -> error = "اتصال به سرور در دسترس نیست."
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth().padding(12.dp)) { Text("عضویت در کانال") }
                } else if (selected?.isChannel == true && selected?.canPost == false) {
                    Text("فقط مدیران کانال می‌توانند پیام ارسال کنند.",
                        color = Muted, modifier = Modifier.fillMaxWidth().background(Panel).padding(14.dp),
                        textAlign = TextAlign.Center, fontSize = 12.sp)
                } else {
                    replyTo?.let { target ->
                        Row(
                            Modifier.fillMaxWidth().background(Panel).padding(start = 14.dp, end = 6.dp, top = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("پاسخ به پیام", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(target.text, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                            IconButton(onClick = { replyTo = null }) {
                                Icon(Icons.Default.Close, contentDescription = "لغو پاسخ", tint = Muted)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().imePadding().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = draft, onValueChange = { draft = it },
                            modifier = Modifier.weight(1f).background(Color(0xFF243342), RoundedCornerShape(22.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Start),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrentMessage() }),
                            decorationBox = { inner -> if (draft.isEmpty()) Text("پیام...", color = Muted); inner() }
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { sendCurrentMessage() }, enabled = draft.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال", tint = Accent)
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
            } else {
                if (searchOpen) {
                    BasicTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                            .background(Incoming, RoundedCornerShape(20.dp)).padding(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        decorationBox = { inner -> if (search.isEmpty()) Text(
                            if (tab == HomeTab.CONTACTS) "جستجوی مخاطب (حداقل ۳ حرف)" else "جستجوی گفتگوها", color = Muted
                        ); inner() }
                    )
                }
                when (tab) {
                    HomeTab.CHATS -> {
                        if (visibleChats.isEmpty()) EmptyState("گفتگویی پیدا نشد")
                        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(visibleChats, key = { it.id }) { chat ->
                                Row(Modifier.fillMaxWidth().clickable { selected = chat }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(chat.title)
                                    Spacer(Modifier.width(13.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(chat.title, fontWeight = FontWeight.SemiBold)
                                        Text(chat.lastMessage, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                    }
                                    if (chat.unreadCount > 0) {
                                        Box(Modifier.background(Accent, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                            Text(chat.unreadCount.toString(), color = Color.White, fontSize = 11.sp)
                                        }
                                    }
                                }
                                HorizontalDivider(color = Color(0xFF263543), thickness = .5.dp)
                            }
                        }
                    }
                    HomeTab.CONTACTS -> {
                        if (search.trim().length < 3) EmptyState("برای جستجو حداقل ۳ حرف وارد کن")
                        else if (contacts.isEmpty()) EmptyState("مخاطبی پیدا نشد")
                        else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(contacts, key = { it.id }) { contact ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    scope.launch {
                                        if (apiMessaging != null) {
                                            when (val opened = apiMessaging.openDirectChat(contact.id)) {
                                                is RepositoryResult.Success -> {
                                                    val chat = ChatSummary(opened.value, contact.displayName, "")
                                                    if (chats.none { it.id == chat.id }) chats = chats + chat
                                                    selected = chat
                                                    tab = HomeTab.CHATS
                                                }
                                                is RepositoryResult.Failure -> error = opened.reason
                                            }
                                        } else {
                                            error = "برای شروع گفتگوی واقعی، سرور مستقل باید راه‌اندازی شود."
                                        }
                                    }
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(contact.displayName)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(contact.displayName, fontWeight = FontWeight.SemiBold)
                                        Text("@${contact.username.orEmpty()}", color = Muted, fontSize = 12.sp)
                                    }
                                }
                                HorizontalDivider(color = Color(0xFF263543), thickness = .5.dp)
                            }
                        }
                    }
                    HomeTab.CHANNELS -> ChannelDiscoveryScreen(
                        repository = apiMessaging,
                        onOpen = { channel ->
                            selected = channel
                            tab = HomeTab.CHATS
                        },
                        onInviteJoined = { chat ->
                            chats = chats.filterNot { it.id == chat.id } + chat
                            selected = chat
                            tab = HomeTab.CHATS
                        }
                    )
                    HomeTab.SETTINGS -> SettingsPanel(registeredPhone.orEmpty(), registeredUsername.orEmpty(), remoteAuthEnabled, ::enablePushNotifications, pushStatus)
                }
                NavigationBar(containerColor = Panel, contentColor = Color.White) {
                    NavigationBarItem(selected = tab == HomeTab.CHATS, onClick = { tab = HomeTab.CHATS; search = ""; searchOpen = false },
                        icon = { Icon(Icons.Default.Chat, contentDescription = null) }, label = { Text("گفتگوها") })
                    NavigationBarItem(selected = tab == HomeTab.CONTACTS, onClick = { tab = HomeTab.CONTACTS; search = ""; searchOpen = false },
                        icon = { Icon(Icons.Default.Contacts, contentDescription = null) }, label = { Text("مخاطبان") })
                    NavigationBarItem(selected = tab == HomeTab.CHANNELS, onClick = { tab = HomeTab.CHANNELS; searchOpen = false; search = "" },
                        icon = { Icon(Icons.Default.Search, contentDescription = null) }, label = { Text("کانال‌ها") })
                    NavigationBarItem(selected = tab == HomeTab.SETTINGS, onClick = { tab = HomeTab.SETTINGS; searchOpen = false },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) }, label = { Text("تنظیمات") })
                }
            }
        }
    }
    actionMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            title = { Text("مدیریت پیام") },
            text = { Text(target.text.ifBlank { "پیام حذف‌شده" }, maxLines = 3) },
            confirmButton = {
                Row {
                    TextButton(onClick = { replyTo = target; actionMessage = null }) { Text("پاسخ") }
                    if (target.outgoing && !target.deleted) TextButton(onClick = {
                        editingMessage = target; editDraft = target.text; actionMessage = null
                    }) { Text("ویرایش") }
                    if (!target.deleted && (target.outgoing || (selected?.isGroup == false && selected?.isChannel == false) || selected?.isOwner == true || selected?.canPost == true)) TextButton(onClick = {
                        deleteTarget = target; actionMessage = null
                    }) { Text("حذف برای همه") }
                }
            },
            dismissButton = { TextButton(onClick = { actionMessage = null }) { Text("بستن") } }
        )
    }
    editingMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("ویرایش پیام") },
            text = { OutlinedTextField(editDraft, { editDraft = it }, modifier = Modifier.fillMaxWidth(), minLines = 2) },
            confirmButton = { TextButton(enabled = editDraft.isNotBlank(), onClick = {
                editingMessage = null
                scope.launch {
                    when (val result = apiMessaging?.editMessage(target.chatId, target.id, editDraft.trim())) {
                        is RepositoryResult.Success -> when (val refreshed = chatRepository.loadMessages(target.chatId, 100)) {
                            is RepositoryResult.Success -> messages = refreshed.value
                            is RepositoryResult.Failure -> error = refreshed.reason
                        }
                        is RepositoryResult.Failure -> error = result.reason
                        null -> error = "ویرایش پیام به سرور متصل نیست."
                    }
                }
            }) { Text("ذخیره") } },
            dismissButton = { TextButton(onClick = { editingMessage = null }) { Text("انصراف") } }
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف پیام") },
            text = { Text("این پیام برای اعضای گفتگو حذف می‌شود. ادامه می‌دهی؟") },
            confirmButton = { TextButton(onClick = {
                deleteTarget = null
                scope.launch {
                    when (val result = apiMessaging?.deleteMessage(target.chatId, target.id)) {
                        is RepositoryResult.Success -> when (val refreshed = chatRepository.loadMessages(target.chatId, 100)) {
                            is RepositoryResult.Success -> messages = refreshed.value
                            is RepositoryResult.Failure -> error = refreshed.reason
                        }
                        is RepositoryResult.Failure -> error = result.reason
                        null -> error = "حذف پیام به سرور متصل نیست."
                    }
                }
            }) { Text("حذف برای همه") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("انصراف") } }
        )
    }
    if (showManagementDialog && selected != null && apiMessaging != null) {
        ChatManagementDialog(selected!!, apiMessaging, contactsRepository) { showManagementDialog = false }
    }
    privateInviteCode?.let { code ->
        AlertDialog(
            onDismissRequest = { privateInviteCode = null },
            title = { Text("لینک دعوت کانال خصوصی") },
            text = { Text("کد دعوت را برای اعضای موردنظر بفرست. این کد به‌مدت ۷ روز معتبر است.\n\n$code") },
            confirmButton = { TextButton(onClick = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Rozhinagram invite", code))
                android.widget.Toast.makeText(context, "کد دعوت کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                privateInviteCode = null
            }) { Text("کپی کد") } },
            dismissButton = { TextButton(onClick = { privateInviteCode = null }) { Text("بستن") } }
        )
    }
    if (showGroupDialog && apiMessaging != null) {
        GroupCreationDialog(contactsRepository, onDismiss = { showGroupDialog = false }) { title, memberIds ->
            showGroupDialog = false
            scope.launch {
                when (val created = apiMessaging.createGroup(title, memberIds)) {
                    is RepositoryResult.Success -> {
                        val chat = ChatSummary(created.value, title, "", isGroup = true, isOwner = true)
                        chats = chats + chat
                        selected = chat
                        tab = HomeTab.CHATS
                        error = null
                    }
                    is RepositoryResult.Failure -> error = created.reason
                }
            }
        }
    }
    if (showChannelDialog && apiMessaging != null) {
        ChannelCreationDialog(onDismiss = { showChannelDialog = false }) { title, description, isPublic, username ->
            showChannelDialog = false
            scope.launch {
                when (val created = apiMessaging.createChannel(title, description, isPublic, username)) {
                    is RepositoryResult.Success -> {
                        val chat = ChatSummary(created.value, title, "", isChannel = true, username = username,
                            isJoined = true, canPost = true, isOwner = true)
                        chats = chats + chat
                        selected = chat
                        tab = HomeTab.CHATS
                        error = null
                        if (!isPublic) {
                            when (val invite = apiMessaging.createInvite(created.value)) {
                                is RepositoryResult.Success -> privateInviteCode = invite.value
                                is RepositoryResult.Failure -> error = "کانال ساخته شد، اما ساخت لینک دعوت ناموفق بود: ${invite.reason}"
                            }
                        }
                    }
                    is RepositoryResult.Failure -> error = created.reason
                }
            }
        }
    }
}

@Composable
private fun Avatar(label: String) {
    Box(Modifier.size(50.dp).background(Accent.copy(alpha = .22f), CircleShape), contentAlignment = Alignment.Center) {
        Text(label.take(1), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 220.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SettingsPanel(phone: String, username: String, remoteAuthEnabled: Boolean, onEnablePush: () -> Unit, pushStatus: String?) {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (remoteAuthEnabled) "حساب سرور مستقل" else "حساب محلی آزمایشی", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        StatusRow("نام کاربری", "@$username")
        StatusRow("شماره تلفن", phone)
        StatusRow("روش ثبت‌نام", "بدون پیامک؛ فقط شناسه شماره و نام کاربری")
        Text("وضعیت امکانات", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        StatusRow("حساب کاربری", if (remoteAuthEnabled) "ورود و ثبت‌نام از طریق API مستقل" else "دموی محلی؛ ورود واقعی فعال نیست")
        StatusRow("پیام‌رسانی", if (remoteAuthEnabled) "چت مستقیم روی سرور مستقل؛ همگام‌سازی دوره‌ای هر ۲ ثانیه" else "فقط داخل همین دستگاه")
        StatusRow("رسانه و فایل", "تا اتصال بک‌اند مستقل غیرفعال")
        StatusRow("اعلان Pushy", if (remoteAuthEnabled) "آمادهٔ فعال‌سازی با ثبت دستگاه در حساب" else "برای فعال‌سازی به سرور مستقل نیاز دارد")
        Button(onClick = onEnablePush, enabled = remoteAuthEnabled, modifier = Modifier.fillMaxWidth()) {
            Text("فعال‌سازی اعلان‌های Pushy")
        }
        pushStatus?.let { Text(it, color = Muted, fontSize = 12.sp) }
        StatusRow("همگام‌سازی", if (remoteAuthEnabled) "فعال؛ دریافت تغییرات با polling هر ۲ ثانیه" else "غیرفعال؛ حالت محلی")
        Text(if (remoteAuthEnabled) "حساب و پیام‌های متنی از سرور مستقل دریافت می‌شوند؛ اعلان Pushy پس از تنظیم کلید سرور و فعال‌سازی در تنظیمات کار می‌کند." else "این نسخه به تلگرام، Firebase یا Supabase تولیدی متصل نیست.",
            color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun StatusRow(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(detail, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    replyPreview: String?,
    onReply: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.outgoing) Arrangement.Start else Arrangement.End) {
        Column(
            Modifier.widthIn(max = 320.dp)
                .combinedClickable(onClick = onReply, onLongClick = onLongPress)
                .background(if (message.outgoing) Outgoing else Incoming, RoundedCornerShape(16.dp))
                .padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            if (replyPreview != null) {
                Text(replyPreview, color = Accent, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
            }
            Text(message.text, color = Color(0xFFE7EEF5), fontSize = 15.sp, textAlign = TextAlign.Start)
            val statusLabel = when {
                message.edited -> "ویرایش‌شده"
                !message.outgoing -> ""
                message.deliveryStatus == "read" -> "✓✓ خوانده‌شده"
                message.deliveryStatus == "delivered" -> "✓✓ تحویل‌شده"
                else -> "✓ ارسال‌شده"
            }
            if (statusLabel.isNotEmpty()) Text(statusLabel, color = if (message.deliveryStatus == "read") Accent else Muted,
                fontSize = 10.sp, modifier = Modifier.align(Alignment.Start))
        }
    }
}


@Composable
private fun RegistrationScreen(authError: String?, onSubmit: (Boolean, String, String, String) -> Unit) {
    var login by remember { mutableStateOf(false) }
    var identifier by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Surface(Modifier.fillMaxSize(), color = Navy) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(Modifier.fillMaxSize().imePadding().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar("R")
                Spacer(Modifier.height(16.dp))
                Text("به Rozhinagram خوش آمدی", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(if (login) "ورود با شماره یا نام کاربری" else "ثبت‌نام بدون پیامک", color = Muted)
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (login) "شماره یا نام کاربری" else "شماره تلفن") }, singleLine = true)
                if (!login) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = username, onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '_' }.take(32) }, modifier = Modifier.fillMaxWidth(), label = { Text("نام کاربری") }, singleLine = true)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رمز عبور · حداقل ۸ نویسه") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Spacer(Modifier.height(16.dp))
                Button(onClick = { onSubmit(login, identifier.trim(), username.trim(), password) }, modifier = Modifier.fillMaxWidth(), enabled = identifier.isNotBlank() && password.isNotBlank() && (login || username.length >= 3)) { Text(if (login) "ورود" else "ثبت‌نام") }
                authError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                TextButton(onClick = { login = !login }) { Text(if (login) "حساب نداری؟ ثبت‌نام" else "قبلاً ثبت‌نام کردی؟ ورود") }
                Spacer(Modifier.height(8.dp))
                Text(if (BuildConfig.API_BASE_URL.isBlank()) "حالت آزمایشی محلی فعال است؛ برای ورود واقعی باید آدرس سرور مستقل تنظیم شود." else "ورود و گفتگوی مستقیم به سرور مستقل متصل هستند؛ Pushy از تنظیمات قابل فعال‌سازی است.", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
