package com.amz.messenger

import android.content.Intent
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import coil3.compose.AsyncImage
import com.amz.messenger.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private enum class MessengerTab { CHATS, CONTACTS, SAVED, SETTINGS }
private enum class MessengerFolder(val label: String) { ALL("همه"), PRIVATE("خصوصی"), GROUPS("گروه‌ها"), CHANNELS("کانال‌ها"), ARCHIVED("بایگانی") }
private val messengerAccent = Color(0xFF6ABBEF)
private val messengerGreen = Color(0xFF4CAF83)


private fun hasValidatedInternet(context: Context): Boolean {
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = connectivity.activeNetwork ?: return false
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessengerHome(
    userId: String,
    profile: Profile?,
    repository: ChatRepository,
    auth: AuthRepository,
    initialError: String?,
    onError: (String) -> Unit,
    onClearError: () -> Unit,
    onProfileChanged: (Profile) -> Unit,
    onSignOut: () -> Unit,
    onThemeToggle: () -> Unit,
    notificationConversationId: String? = null,
    notificationMessageId: String? = null
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var tab by rememberSaveable { mutableStateOf(MessengerTab.CHATS) }
    var folder by rememberSaveable { mutableStateOf(MessengerFolder.ALL) }
    var conversations by remember { mutableStateOf<List<ConversationItem>>(emptyList()) }
    var stories by remember { mutableStateOf<List<StoryFeedItem>>(emptyList()) }
    var selected by remember { mutableStateOf<ConversationItem?>(null) }
    var selectedConversationIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteSelectedChats by remember { mutableStateOf(false) }
    var jumpToMessageId by remember { mutableStateOf<String?>(null) }
    var handledNotificationKey by remember { mutableStateOf<String?>(null) }
    var showNewChat by remember { mutableStateOf(false) }
    var showNewChannel by remember { mutableStateOf(false) }
    var showStoryComposer by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showPrivacySettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var previewChannel by remember { mutableStateOf<Conversation?>(null) }
    var channelPreviewMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var channelPreviewLoading by remember { mutableStateOf(false) }
    var joiningChannelId by remember { mutableStateOf<String?>(null) }
    var previewGroup by remember { mutableStateOf<Conversation?>(null) }
    var viewingStory by remember { mutableStateOf<StoryFeedItem?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            val cached = runCatching {
                repository.getCachedConversations(userId, includeArchived = true)
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                conversations = cached
                selected = selected?.let { current ->
                    cached.firstOrNull { it.conversation.id == current.conversation.id } ?: current
                }
                loading = false
            } else {
                loading = true
            }

            runCatching {
                val refreshed = repository.getConversations(userId, includeArchived = true)
                conversations = refreshed
                selected = selected?.let { current ->
                    refreshed.firstOrNull { it.conversation.id == current.conversation.id } ?: current
                }
                // Warm a small offline window for the most recent chats without blocking the UI.
                if (selected == null && hasValidatedInternet(context)) {
                    refreshed.take(5).forEach { recentChat ->
                        AMZBackgroundScope.scope.launch {
                            val cachedMessages = runCatching {
                                repository.getCachedMessages(recentChat.conversation.id, userId)
                            }.getOrDefault(emptyList())
                            // Refresh the recent window even when a cache exists; getMessages is bounded and non-blocking.
                            runCatching {
                                repository.getMessages(recentChat.conversation.id, userId, pageSize = 40)
                            }
                        }
                    }
                }
            }.onFailure {
                if (conversations.isEmpty()) onError(it.message ?: "بارگذاری گفتگوها ناموفق بود.")
            }

            // Refresh stories on the list screen, not every ten seconds while a chat is open.
            if (selected == null) {
                runCatching { repository.getStoriesFeed(userId) }
                    .onSuccess { stories = it }
            }
            loading = false
        }
    }
    LaunchedEffect(userId, folder) {
        reload()
        while (true) {
            delay(10_000)
            // Keep the conversation index fresh even while a chat is open. This is
            // important when a brand-new incoming direct conversation is created.
            reload()
        }
    }

    LaunchedEffect(notificationConversationId, notificationMessageId, conversations) {
        val conversationId = notificationConversationId ?: return@LaunchedEffect
        val routeKey = "$conversationId:${notificationMessageId.orEmpty()}"
        if (handledNotificationKey == routeKey) return@LaunchedEffect
        val target = conversations.firstOrNull { it.conversation.id == conversationId }
        if (target != null) {
            selected = target
            jumpToMessageId = notificationMessageId
            handledNotificationKey = routeKey
            folder = MessengerFolder.ALL
            tab = MessengerTab.CHATS
        }
    }

    if (selected != null) {
        MessengerChatScreen(
            item = selected!!,
            userId = userId,
            profile = profile,
            repository = repository,
            auth = auth,
            allConversations = conversations,
            initialMessageId = jumpToMessageId,
            onBack = { selected = null; jumpToMessageId = null; reload() },
            onError = onError,
            onChanged = { reload() }
        )
        return
    }

    val visible = conversations.filter { item ->
        when (folder) {
            MessengerFolder.ALL -> !item.archived
            MessengerFolder.PRIVATE -> item.conversation.conversationType == "direct" && !item.archived
            MessengerFolder.GROUPS -> item.conversation.conversationType == "group" && !item.archived
            MessengerFolder.CHANNELS -> item.conversation.conversationType == "channel" && !item.archived
            MessengerFolder.ARCHIVED -> item.archived
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                MessengerDrawerHeader(profile, onClick = {
                    showProfile = true
                    scope.launch { drawer.close() }
                })
                HorizontalDivider()
                DrawerButton(
                    icon = Icons.Filled.Chat, label = "گفتگوها",
                    selected = tab == MessengerTab.CHATS,
                    onClick = { tab = MessengerTab.CHATS; folder = MessengerFolder.ALL; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.PeopleAlt, label = "مخاطبین",
                    selected = tab == MessengerTab.CONTACTS,
                    onClick = { tab = MessengerTab.CONTACTS; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Bookmark, label = "پیام‌های ذخیره‌شده",
                    selected = tab == MessengerTab.SAVED,
                    onClick = { tab = MessengerTab.SAVED; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Settings, label = "تنظیمات",
                    selected = tab == MessengerTab.SETTINGS,
                    onClick = { tab = MessengerTab.SETTINGS; scope.launch { drawer.close() } }
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DrawerButton(
                    icon = Icons.Filled.GroupAdd, label = "گروه جدید",
                    selected = false,
                    onClick = { showNewChat = true; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Campaign, label = "کانال جدید",
                    selected = false,
                    onClick = { showNewChannel = true; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Archive, label = "بایگانی",
                    selected = folder == MessengerFolder.ARCHIVED,
                    onClick = { folder = MessengerFolder.ARCHIVED; tab = MessengerTab.CHATS; scope.launch { drawer.close() } }
                )
                Spacer(Modifier.weight(1f))
                DrawerButton(
                    icon = Icons.Filled.DarkMode,
                    label = if (AMZThemeState.dark) "حالت روشن" else "حالت تاریک",
                    selected = false,
                    onClick = onThemeToggle
                )
                DrawerButton(
                    icon = Icons.Filled.Logout, label = "خروج از حساب",
                    selected = false, tint = MaterialTheme.colorScheme.error,
                    onClick = onSignOut
                )
                Text("Rozhinagram", Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                                    .background(Brush.linearGradient(listOf(messengerAccent, Color(0xFF247CB5)))),
                                contentAlignment = Alignment.Center
                            ) { Text("A", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp) }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when (tab) {
                                    MessengerTab.CHATS -> "Rozhinagram"
                                    MessengerTab.CONTACTS -> "مخاطبین"
                                    MessengerTab.SAVED -> "پیام‌های ذخیره‌شده"
                                    MessengerTab.SETTINGS -> "تنظیمات"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    },
                    navigationIcon = { IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, "منو") } },
                    actions = {
                        IconButton(onClick = { showSearch = true }) { Icon(Icons.Filled.Search, "جستجو") }
                        if (tab == MessengerTab.CHATS || tab == MessengerTab.CONTACTS) {
                            IconButton(onClick = { showNewChat = true }) { Icon(Icons.Filled.Edit, "پیام جدید") }
                        }
                        if (tab == MessengerTab.CHATS) IconButton(onClick = { showNewChannel = true }) {
                            Icon(Icons.Filled.AddCircleOutline, "کانال جدید")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(tab == MessengerTab.CHATS, { tab = MessengerTab.CHATS; folder = MessengerFolder.ALL }, { Icon(Icons.Filled.ChatBubble, null) }, label = { Text("گفتگوها") })
                    NavigationBarItem(tab == MessengerTab.CONTACTS, { tab = MessengerTab.CONTACTS }, { Icon(Icons.Filled.PeopleAlt, null) }, label = { Text("مخاطبین") })
                    NavigationBarItem(tab == MessengerTab.SAVED, { tab = MessengerTab.SAVED }, { Icon(Icons.Filled.Bookmark, null) }, label = { Text("ذخیره‌ها") })
                    NavigationBarItem(tab == MessengerTab.SETTINGS, { tab = MessengerTab.SETTINGS }, { Icon(Icons.Filled.Settings, null) }, label = { Text("تنظیمات") })
                }
            },
            floatingActionButton = {
                if (tab == MessengerTab.CHATS) FloatingActionButton(
                    onClick = { showNewChat = true },
                    containerColor = messengerAccent,
                    contentColor = Color(0xFF07131D)
                ) { Icon(Icons.Filled.Edit, "پیام جدید") }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (!initialError.isNullOrBlank()) {
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(initialError, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                        IconButton(onClick = onClearError) { Icon(Icons.Filled.Close, "بستن") }
                    }
                }
                when (tab) {
                    MessengerTab.CHATS -> {
                        if (folder != MessengerFolder.ARCHIVED) MessengerStoriesRail(stories, { showStoryComposer = true }, { viewingStory = it })
                        MessengerFolders(folder) { folder = it }
                        if (loading && visible.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        else if (visible.isEmpty()) MessengerEmpty(if (folder == MessengerFolder.ARCHIVED) "بایگانی خالی است" else "هنوز گفتگویی نداری", "با دکمه پیام جدید اولین گفتگو را شروع کن.")
                        else {
                            if (selectedConversationIds.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${selectedConversationIds.size} گفتگو انتخاب شد", Modifier.weight(1f), fontSize = 12.sp)
                                    TextButton(onClick = { confirmDeleteSelectedChats = true }) {
                                        Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error)
                                        Text("حذف برای هر دو طرف", color = MaterialTheme.colorScheme.error)
                                    }
                                    TextButton(onClick = { selectedConversationIds = emptySet() }) { Text("لغو") }
                                }
                            }
                            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 78.dp)) {
                                items(visible, key = { it.conversation.id }) { row ->
                                    MessengerConversationRow(
                                        item = row,
                                        selected = row.conversation.id in selectedConversationIds,
                                        onClick = {
                                            if (selectedConversationIds.isNotEmpty()) {
                                                selectedConversationIds = if (row.conversation.id in selectedConversationIds) selectedConversationIds - row.conversation.id else selectedConversationIds + row.conversation.id
                                            } else selected = row
                                        },
                                        onLongClick = {
                                            selectedConversationIds = selectedConversationIds + row.conversation.id
                                        }
                                    )
                                }
                            }
                        }
                    }
                    MessengerTab.CONTACTS -> MessengerContacts(repository, conversations) { person ->
                        scope.launch {
                            runCatching {
                                val id = repository.createDirect(person.id)
                                repository.getConversations(userId).firstOrNull { it.conversation.id == id }?.let { selected = it }
                            }.onFailure { onError(it.message ?: "ساخت گفتگو ناموفق بود.") }
                        }
                    }
                    MessengerTab.SAVED -> MessengerSaved(userId, repository) { message ->
                        conversations.firstOrNull { it.conversation.id == message.conversationId }?.let { selected = it }
                    }
                    MessengerTab.SETTINGS -> MessengerSettings(userId, profile, repository, { showProfile = true }, { showPrivacySettings = true }, onThemeToggle, onSignOut)
                }
            }
        }
    }

    if (confirmDeleteSelectedChats) {
        val selectedItems = conversations.filter { it.conversation.id in selectedConversationIds }
        val directItems = selectedItems.filter { it.conversation.conversationType == "direct" }
        AlertDialog(
            onDismissRequest = { confirmDeleteSelectedChats = false },
            title = { Text("حذف گفتگوهای انتخاب‌شده؟") },
            text = { Text("گفتگوهای خصوصی انتخاب‌شده برای هر دو طرف حذف می‌شوند. گروه‌ها و کانال‌ها از این عملیات مستثنا هستند.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteSelectedChats = false
                    scope.launch {
                        var failures = 0
                        directItems.forEach { item ->
                            runCatching { repository.deleteDirectChatForEveryone(item.conversation.id) }.onFailure { failures++ }
                        }
                        selectedConversationIds = emptySet()
                        reload()
                        if (directItems.isEmpty()) onError("فقط گفتگوهای شخصی را می‌توان از اینجا برای هر دو طرف حذف کرد.")
                        else if (failures == 0) onError("گفتگوهای شخصی انتخاب‌شده برای هر دو طرف حذف شدند.")
                        else onError("حذف بعضی گفتگوها ناموفق بود.")
                    }
                }) { Text("حذف برای هر دو طرف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelectedChats = false }) { Text("انصراف") } }
        )
    }

    if (showNewChat) MessengerNewChat(repository, conversations, { showNewChat = false }, { id ->
        showNewChat = false
        scope.launch {
            repository.getConversations(userId).firstOrNull { it.conversation.id == id }?.let { selected = it }
        }
    }, { title, selectedPeople, isPublic ->
        showNewChat = false
        scope.launch {
            runCatching { repository.createGroup(title, selectedPeople.map { it.id }, isPublic) }
                .onSuccess { reload(); onError("گروه ساخته شد.") }
                .onFailure { onError(it.message ?: "ساخت گروه ناموفق بود.") }
        }
    })

    if (showNewChannel) MessengerNewChannel({ showNewChannel = false }) { title, description ->
        showNewChannel = false
        scope.launch {
            runCatching { repository.createChannel(title, description) }
                .onSuccess { reload(); onError("کانال ساخته شد.") }
                .onFailure { onError(it.message ?: "ساخت کانال ناموفق بود.") }
        }
    }

    if (showStoryComposer) MessengerStoryComposer(repository, userId, { showStoryComposer = false }) {
        showStoryComposer = false
        scope.launch { stories = runCatching { repository.getStoriesFeed(userId) }.getOrDefault(stories) }
    }

    if (viewingStory != null) MessengerStoryViewer(viewingStory!!, userId, repository, { viewingStory = null }, onError)
    if (showProfile && profile != null) MessengerProfileEditor(profile, repository, userId, { showProfile = false }, { onProfileChanged(it); showProfile = false }, onError)
    if (showPrivacySettings && profile != null) MessengerPrivacySettingsDialog(
        profile = profile,
        repository = repository,
        userId = userId,
        onDismiss = { showPrivacySettings = false },
        onSaved = { onProfileChanged(it); showPrivacySettings = false },
        onError = onError
    )
    LaunchedEffect(previewChannel?.id) {
        val channelId = previewChannel?.id
        if (channelId == null) {
            channelPreviewMessages = emptyList()
            channelPreviewLoading = false
        } else {
            channelPreviewLoading = true
            channelPreviewMessages = runCatching { repository.getPublicChannelPreview(channelId, 20) }.getOrDefault(emptyList())
            channelPreviewLoading = false
        }
    }

    if (previewChannel != null) {
        val channel = previewChannel!!
        AlertDialog(
            onDismissRequest = { previewChannel = null },
            title = { Text(channel.title ?: "کانال") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(channel.description.orEmpty().ifBlank { "توضیحی برای این کانال ثبت نشده است." })
                    Spacer(Modifier.height(8.dp))
                    Text(if (conversations.any { it.conversation.id == channel.id }) "عضو این کانال هستی." else "پیش‌نمایش پیام‌های عمومی کانال", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    when {
                        channelPreviewLoading -> Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                        channelPreviewMessages.isEmpty() -> Text("هنوز پستی برای نمایش وجود ندارد.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                            items(channelPreviewMessages, key = { it.id }) { post ->
                                Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                    Text(post.body, fontSize = 13.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                                    Text(post.createdAt.replace('T', ' ').take(16), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (conversations.any { it.conversation.id == channel.id }) {
                    TextButton(onClick = {
                        selected = conversations.first { it.conversation.id == channel.id }
                        previewChannel = null
                    }) { Text("بازکردن کانال") }
                } else {
                    TextButton(
                        enabled = joiningChannelId != channel.id,
                        onClick = {
                            val target = channel
                            joiningChannelId = target.id
                            scope.launch {
                                val joinResult = runCatching { repository.joinPublicChannel(target.id, userId) }
                                if (joinResult.isSuccess) {
                                    previewChannel = null
                                    val refreshResult = runCatching { repository.getConversations(userId, includeArchived = true) }
                                    refreshResult.onSuccess { refreshed ->
                                        conversations = refreshed
                                        selected = refreshed.firstOrNull { it.conversation.id == target.id }
                                        if (selected == null) onError("عضویت انجام شد؛ برای به‌روزرسانی فهرست دوباره تلاش کن.")
                                    }.onFailure {
                                        reload()
                                        onError("عضویت انجام شد، اما تازه‌سازی فهرست موقتاً ناموفق بود.")
                                    }
                                } else {
                                    onError(joinResult.exceptionOrNull()?.message ?: "پیوستن به کانال ناموفق بود.")
                                }
                                joiningChannelId = null
                            }
                        }
                    ) { Text(if (joiningChannelId == channel.id) "در حال عضویت..." else "عضویت در کانال") }
                }
            },
            dismissButton = { TextButton(onClick = { previewChannel = null }) { Text("بستن") } }
        )
    }

    if (previewGroup != null) {
        val group = previewGroup!!
        AlertDialog(
            onDismissRequest = { previewGroup = null },
            title = { Text(group.title ?: "گروه عمومی") },
            text = {
                Column {
                    Text(group.description.orEmpty().ifBlank { "توضیحی برای این گروه ثبت نشده است." })
                    Spacer(Modifier.height(8.dp))
                    Text("گروه عمومی • عضویت از طریق جستجو", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.joinPublicGroup(group.id) }
                            .onSuccess { joined ->
                                if (joined) {
                                    val refreshed = repository.getConversations(userId, includeArchived = true)
                                    conversations = refreshed
                                    selected = refreshed.firstOrNull { it.conversation.id == group.id }
                                    if (selected == null) onError("عضویت انجام شد اما گروه در فهرست بارگذاری نشد.")
                                } else onError("درخواست عضویت برای تأیید مدیر ارسال شد.")
                                previewGroup = null
                            }
                            .onFailure { onError(it.message ?: "عضویت در گروه ناموفق بود.") }
                    }
                }) { Text("عضویت در گروه") }
            },
            dismissButton = { TextButton(onClick = { previewGroup = null }) { Text("بستن") } }
        )
    }

    if (showSearch) MessengerSearchDialog(
        repo = repository,
        conversations = conversations,
        onDismiss = { showSearch = false },
        onUser = { person ->
            showSearch = false
            scope.launch {
                runCatching {
                    val id = repository.createDirect(person.id)
                    repository.getConversations(userId, includeArchived = true)
                        .firstOrNull { it.conversation.id == id }?.let { selected = it }
                }.onFailure { onError(it.message ?: "ساخت گفتگو ناموفق بود.") }
            }
        },
        onMessage = { message ->
            showSearch = false
            conversations.firstOrNull { it.conversation.id == message.conversationId }?.let { chat ->
                selected = chat
                jumpToMessageId = message.id
            } ?: onError("گفتگوی مربوط به این پیام در فهرست فعلی پیدا نشد.")
        },
        onChannel = { channel ->
            // Opening a search result is a preview only; joining is explicit.
            showSearch = false
            previewChannel = channel
        },
        onGroup = { group ->
            showSearch = false
            previewGroup = group
        }
    )
}

@Composable
private fun MessengerDrawerHeader(profile: Profile?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.linearGradient(
                colors = listOf(Color(0xFF315D78), Color(0xFF23465F), Color(0xFF172B3B)),
                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                end = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f)
            ))
            .clickable(onClick = onClick)
            .padding(19.dp)
    ) {
        MessengerAvatar(profile?.avatarUrl, profile?.displayName ?: "A", 60)
        Spacer(Modifier.height(10.dp))
        Text(profile?.displayName ?: "حساب روژیناگرام", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("@".plus(profile?.username.orEmpty()), color = Color(0xFFB6D1E5), fontSize = 12.sp)
        if (!profile?.bio.isNullOrBlank()) Text(profile?.bio.orEmpty(), color = Color(0xFFD6E5F0), fontSize = 12.sp)
    }
}

@Composable
private fun DrawerButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    NavigationDrawerItem(
        icon = { Icon(icon, null, tint = tint) },
        label = { Text(label, color = tint) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

@Composable
private fun MessengerFolders(selected: MessengerFolder, onSelect: (MessengerFolder) -> Unit) {
    LazyRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(MessengerFolder.entries) { folder ->
            FilterChip(selected == folder, { onSelect(folder) }, label = { Text(folder.label, fontSize = 12.sp) })
        }
    }
}

@Composable
private fun MessengerStoriesRail(stories: List<StoryFeedItem>, onAdd: () -> Unit, onOpen: (StoryFeedItem) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 3.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("استوری‌ها", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text("۲۴ ساعته", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp).clickable(onClick = onAdd)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(53.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, null, tint = messengerAccent, modifier = Modifier.size(29.dp)) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("استوری من", fontSize = 10.sp)
                }
            }
            items(stories.distinctBy { it.owner.id }, key = { it.owner.id }) { story ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp).clickable { onOpen(story) }) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape)
                            .background(if (story.viewed) MaterialTheme.colorScheme.outline else messengerAccent)
                            .padding(3.dp)
                    ) {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp)) {
                            MessengerAvatar(story.owner.avatarUrl, story.owner.displayName, 48)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(story.owner.displayName.take(10), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MessengerConversationRow(item: ConversationItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MessengerAvatar(item.avatarUrl, item.title, 52)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (item.conversation.isVerified) Icon(Icons.Filled.Verified, null, tint = messengerAccent, modifier = Modifier.size(15.dp))
                if (item.muted) Icon(Icons.Filled.NotificationsOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(
                item.lastMessage?.let { messengerPreview(it) } ?: item.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(item.lastMessage?.createdAt?.let { messengerTime(it) }.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            Spacer(Modifier.height(5.dp))
            if (item.unreadCount > 0) {
                Box(Modifier.defaultMinSize(minWidth = 19.dp, minHeight = 19.dp).clip(CircleShape).background(messengerGreen).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                    Text(if (item.unreadCount > 99) "99+" else item.unreadCount.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            } else if (item.lastMessage != null) Icon(Icons.Filled.DoneAll, null, tint = messengerAccent, modifier = Modifier.size(14.dp))
        }
    }
    HorizontalDivider(Modifier.padding(start = 78.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .2f))
}

@Composable
fun MessengerAvatar(url: String?, name: String, size: Int = 48) {
    if (!url.isNullOrBlank()) AsyncImage(url, name, modifier = Modifier.size(size.dp).clip(CircleShape))
    else Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF336D91), Color(0xFF25485F)))),
        contentAlignment = Alignment.Center
    ) { Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.2).sp) }
}

@Composable
private fun MessengerContacts(repository: ChatRepository, conversations: List<ConversationItem>, onOpen: (Profile) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var people by remember { mutableStateOf<List<Profile>>(emptyList()) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        OutlinedTextField(query, {
            query = it
            scope.launch { people = runCatching { repository.searchUsers(it) }.getOrDefault(emptyList()) }
        }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("جستجوی نام کاربری") }, leadingIcon = { Icon(Icons.Filled.Search, null) })
        if (query.isBlank()) MessengerEmpty("مخاطبین", "نام کاربری دوستت را جستجو کن.")
        else if (people.isEmpty()) MessengerEmpty("کاربری پیدا نشد", "نام کاربری را دوباره بررسی کن.")
        else LazyColumn {
            items(people, key = { it.id }) { person ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(person) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    val isContact = conversations.any { it.peerId == person.id && it.conversation.conversationType == "direct" }
                    val canShowPhoto = person.profilePhotoVisibility == "everyone" || (person.profilePhotoVisibility == "contacts" && isContact)
                    MessengerAvatar(if (canShowPhoto) person.avatarUrl else null, person.displayName, 45)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(person.displayName, fontWeight = FontWeight.SemiBold)
                        Text("@".plus(person.username), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.Chat, null, tint = messengerAccent)
                }
            }
        }
    }
}

@Composable
private fun MessengerNewChat(
    repository: ChatRepository,
    conversations: List<ConversationItem>,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onGroup: (String, List<Profile>, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(false) }
    var isPublic by remember { mutableStateOf(false) }
    var people by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var selected by remember { mutableStateOf<List<Profile>>(emptyList()) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (group) "گروه جدید" else "پیام جدید") },
        text = {
            Column {
                if (group) {
                    OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام گروه") })
                    Text("انتخاب اعضا: ".plus(selected.size), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("گروه عمومی", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("در جستجوی عمومی نمایش داده شود", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                    }
                }
                OutlinedTextField(query, {
                    query = it
                    scope.launch { people = runCatching { repository.searchUsers(it) }.getOrDefault(emptyList()) }
                }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("جستجوی نام کاربری") })
                LazyColumn(Modifier.heightIn(max = 245.dp)) {
                    items(people, key = { it.id }) { person ->
                        val checked = selected.any { it.id == person.id }
                        Row(Modifier.fillMaxWidth().clickable {
                            if (group) selected = if (checked) selected.filterNot { it.id == person.id } else selected + person
                            else scope.launch { runCatching { onOpen(repository.createDirect(person.id)) } }
                        }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            MessengerAvatar(if (person.profilePhotoVisibility == "everyone" || (person.profilePhotoVisibility == "contacts" && conversations.any { it.peerId == person.id && it.conversation.conversationType == "direct" })) person.avatarUrl else null, person.displayName, 36)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(person.displayName, fontSize = 13.sp)
                                Text("@".plus(person.username), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (group) Checkbox(checked, { selected = if (it) selected + person else selected.filterNot { p -> p.id == person.id } })
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (group) TextButton(enabled = title.trim().length >= 2 && selected.isNotEmpty(), onClick = { onGroup(title, selected, isPublic) }) { Text("ساخت گروه") }
            else TextButton(onClick = { group = true }) { Text("ساخت گروه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun MessengerNewChannel(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت کانال عمومی") },
        text = {
            Column {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام کانال") })
                OutlinedTextField(description, { description = it }, modifier = Modifier.fillMaxWidth(), minLines = 2, label = { Text("توضیحات") })
            }
        },
        confirmButton = { TextButton(enabled = title.trim().length >= 2, onClick = { onCreate(title, description) }) { Text("ساخت کانال") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun MessengerSaved(userId: String, repository: ChatRepository, onOpen: (ChatMessage) -> Unit) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun reloadSaved() {
        messages = runCatching { repository.getSavedMessages(userId) }.getOrDefault(emptyList())
        selectedIds = selectedIds.intersect(messages.map { it.id }.toSet())
    }
    LaunchedEffect(userId) { reloadSaved() }
    Column(Modifier.fillMaxSize()) {
        if (messages.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (selectedIds.isEmpty()) "${messages.size} پیام ذخیره‌شده" else "${selectedIds.size} انتخاب‌شده", modifier = Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = {
                        scope.launch {
                            selectedIds.forEach { id -> runCatching { repository.removeSavedMessage(userId, id) } }
                            reloadSaved()
                        }
                    }) { Icon(Icons.Filled.DeleteOutline, null); Text("حذف انتخاب‌شده‌ها") }
                    TextButton(onClick = { selectedIds = emptySet() }) { Text("لغو") }
                } else {
                    TextButton(onClick = { confirmClear = true }) { Text("پاک‌کردن همه") }
                }
            }
        }
        if (messages.isEmpty()) MessengerEmpty("پیام ذخیره‌شده‌ای نیست", "از منوی پیام‌ها آن‌ها را ذخیره کن.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
            items(messages, key = { it.id }) { msg ->
                val selected = msg.id in selectedIds
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .10f) else Color.Transparent)
                        .clickable {
                            if (selectedIds.isNotEmpty()) selectedIds = if (selected) selectedIds - msg.id else selectedIds + msg.id
                            else onOpen(msg)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedIds.isNotEmpty()) Checkbox(selected, { checked ->
                        selectedIds = if (checked) selectedIds + msg.id else selectedIds - msg.id
                    }) else Icon(Icons.Filled.Bookmark, null, tint = messengerAccent)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).combinedClickable(
                        onClick = {
                            if (selectedIds.isNotEmpty()) selectedIds = if (selected) selectedIds - msg.id else selectedIds + msg.id
                            else onOpen(msg)
                        },
                        onLongClick = { selectedIds = selectedIds + msg.id }
                    )) {
                        Text(msg.body, maxLines = 2)
                        Text(messengerTime(msg.createdAt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        scope.launch { runCatching { repository.removeSavedMessage(userId, msg.id) }; reloadSaved() }
                    }) { Icon(Icons.Filled.DeleteOutline, "حذف از ذخیره‌ها", tint = MaterialTheme.colorScheme.error) }
                }
                HorizontalDivider()
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("پاک‌کردن پیام‌های ذخیره‌شده؟") },
        text = { Text("همهٔ پیام‌ها فقط از فهرست ذخیره‌های تو حذف می‌شوند؛ پیام اصلی در گفتگو باقی می‌ماند.") },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                scope.launch { runCatching { repository.clearSavedMessages(userId) }; reloadSaved() }
            }) { Text("پاک‌کردن همه", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("لغو") } }
    )
}

@Composable
private fun MessengerSettings(userId: String, profile: Profile?, repository: ChatRepository, onEdit: () -> Unit, onPrivacy: () -> Unit, onTheme: () -> Unit, onSignOut: () -> Unit) {
    var showCacheManagement by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick = onEdit).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MessengerAvatar(profile?.avatarUrl, profile?.displayName ?: "A", 58)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile?.displayName ?: "حساب کاربری", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("@".plus(profile?.username.orEmpty()), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text("ویرایش پروفایل", color = messengerAccent, fontSize = 11.sp)
            }
            Icon(Icons.Filled.ChevronLeft, null)
        }
        Spacer(Modifier.height(12.dp))
        MessengerSettingRow(Icons.Filled.DarkMode, "ظاهر برنامه", if (AMZThemeState.dark) "تیره" else "روشن", onTheme)
        MessengerSettingRow(Icons.Filled.Lock, "حریم خصوصی", "آخرین بازدید، عکس پروفایل و رسید خواندن", onPrivacy)
        MessengerSettingRow(Icons.Filled.Notifications, "اعلان‌ها", "تنظیم اعلان‌های برنامه")
        MessengerSettingRow(Icons.Filled.Storage, "داده و حافظه", "مدیریت کش پیام‌ها و فضای ذخیره‌شده") { showCacheManagement = true }
        MessengerSettingRow(Icons.Filled.Info, "درباره روژیناگرام", "نسخهٔ ۰٫۴٫۲")
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Logout, null); Spacer(Modifier.width(8.dp)); Text("خروج از حساب") }
    }
    if (showCacheManagement) MessengerCacheManagementDialog(
        userId = userId,
        repository = repository,
        onDismiss = { showCacheManagement = false }
    )
}

@Composable
private fun MessengerCacheManagementDialog(
    userId: String,
    repository: ChatRepository,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(userId) {
        cacheBytes = runCatching { repository.localMessageCacheSize(userId) }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("داده و حافظه") },
        text = {
            Column {
                Text("پیام‌های اخیر برای مشاهدهٔ آفلاین روی همین دستگاه نگهداری می‌شوند.")
                Spacer(Modifier.height(8.dp))
                Text(
                    cacheBytes?.let { "حجم تقریبی کش پیام‌ها: %.1f کیلوبایت".format(it / 1024.0) }
                        ?: "در حال بررسی حجم کش…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Text("پاک‌کردن کش فقط نسخهٔ محلی پیام‌ها را حذف می‌کند؛ پیام‌های اصلی و گفتگوهای روی سرور دست‌نخورده می‌مانند.", fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(
                enabled = (cacheBytes ?: 0L) > 0L && !clearing,
                onClick = { confirmClear = true }
            ) { Text("پاک‌کردن کش", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("کش پیام‌ها پاک شود؟") },
        text = { Text("فقط نسخهٔ آفلاین پیام‌ها حذف می‌شود. با اتصال دوباره، پیام‌های اخیر مجدداً از سرور دریافت می‌شوند.") },
        confirmButton = {
            TextButton(enabled = !clearing, onClick = {
                confirmClear = false
                scope.launch {
                    clearing = true
                    runCatching { repository.clearLocalMessageCache(userId) }
                    cacheBytes = runCatching { repository.localMessageCacheSize(userId) }.getOrNull()
                    clearing = false
                }
            }) { Text("پاک‌کردن", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("لغو") } }
    )
}

@Composable
private fun MessengerPrivacySettingsDialog(
    profile: Profile,
    repository: ChatRepository,
    userId: String,
    onDismiss: () -> Unit,
    onSaved: (Profile) -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var lastSeen by remember(profile.id) { mutableStateOf(profile.lastSeenVisibility) }
    var photo by remember(profile.id) { mutableStateOf(profile.profilePhotoVisibility) }
    var typing by remember(profile.id) { mutableStateOf(profile.typingVisibility) }
    var receipts by remember(profile.id) { mutableStateOf(profile.readReceiptsEnabled) }
    var searchable by remember(profile.id) { mutableStateOf(profile.isSearchable) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حریم خصوصی") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState())
            ) {
                PrivacyVisibilityOptions("آخرین بازدید و وضعیت آنلاین", lastSeen) { lastSeen = it }
                HorizontalDivider(Modifier.padding(vertical = 7.dp))
                PrivacyVisibilityOptions("عکس پروفایل", photo) { photo = it }
                HorizontalDivider(Modifier.padding(vertical = 7.dp))
                PrivacyVisibilityOptions("وضعیت در حال نوشتن", typing) { typing = it }
                HorizontalDivider(Modifier.padding(vertical = 7.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("رسید خواندن پیام‌ها", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("با خاموش‌کردن، تیک آبی خوانده‌شدن پیام‌ها برای دیگران ارسال نمی‌شود.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = receipts, onCheckedChange = { receipts = it })
                }
                HorizontalDivider(Modifier.padding(vertical = 7.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("قابل جستجو بودن حساب", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("اگر خاموش باشد، حساب در جستجوی کاربران نمایش داده نمی‌شود.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = searchable, onCheckedChange = { searchable = it })
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "«مخاطبین» در این نسخه یعنی افرادی که با آن‌ها گفتگوی مستقیم داری.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        runCatching {
                            repository.updatePrivacySettings(userId, lastSeen, photo, typing, receipts, searchable)
                            repository.getProfile(userId)
                        }.onSuccess(onSaved)
                            .onFailure { onError(it.message ?: "ذخیره تنظیمات حریم خصوصی ناموفق بود.") }
                        busy = false
                    }
                }
            ) { Text(if (busy) "در حال ذخیره..." else "ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun PrivacyVisibilityOptions(title: String, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        listOf("everyone" to "همه", "contacts" to "مخاطبین", "nobody" to "هیچ‌کس").forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { onSelect(value) }.padding(vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected == value, onClick = { onSelect(value) })
                Text(label, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MessengerSettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(11.dp), modifier = Modifier.size(42.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = messengerAccent) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .22f))
}

@Composable
private fun MessengerStoryComposer(repo: ChatRepository, userId: String, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri = it }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("استوری جدید") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("متن") }, minLines = 2)
                OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Image, null); Text(if (uri == null) "افزودن تصویر" else "تصویر انتخاب شد") }
                OutlinedButton(onClick = { picker.launch("video/*") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Videocam, null); Text("انتخاب ویدئو") }
                if (!error.isNullOrBlank()) Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (text.isNotBlank() || uri != null), onClick = {
                busy = true
                scope.launch {
                    runCatching { repo.createStory(context, uri, text, userId) }
                        .onSuccess { onDone() }
                        .onFailure { error = it.message ?: "ارسال استوری ناموفق بود." }
                    busy = false
                }
            }) { Text(if (busy) "در حال ارسال..." else "انتشار") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun MessengerStoryViewer(story: StoryFeedItem, userId: String, repo: ChatRepository, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(story.story.id) { if (story.owner.id != userId) repo.viewStory(story.story.id, userId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MessengerAvatar(story.owner.avatarUrl, story.owner.displayName, 35)
                Spacer(Modifier.width(8.dp))
                Column { Text(story.owner.displayName); Text(messengerTime(story.story.createdAt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!story.mediaUrl.isNullOrBlank()) {
                    if (story.story.mediaMime?.startsWith("image/") == true) {
                        AsyncImage(story.mediaUrl, "استوری", modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp).clip(RoundedCornerShape(14.dp)))
                    } else Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(story.mediaUrl))) }
                            .onFailure { onError("بازکردن ویدئو ناموفق بود.") }
                    }) { Icon(Icons.Filled.PlayArrow, null); Text("پخش ویدئو") }
                }
                if (story.story.body.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(story.story.body) }
                Text("استوری پس از ۲۴ ساعت منقضی می‌شود.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun MessengerProfileEditor(profile: Profile, repo: ChatRepository, userId: String, onDismiss: () -> Unit, onSaved: (Profile) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio.orEmpty()) }
    var visibility by remember { mutableStateOf(profile.lastSeenVisibility) }
    var avatarUrl by remember { mutableStateOf(profile.avatarUrl) }
    var photos by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(userId) {
        photos = runCatching { repo.getProfilePhotos(userId) }.getOrDefault(emptyList())
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching { repo.updateAvatar(userId, uri, context) }
                .onSuccess {
                    avatarUrl = it
                    photos = runCatching { repo.getProfilePhotos(userId) }.getOrDefault(photos)
                }
                .onFailure { onError(it.message ?: "آپلود تصویر ناموفق بود.") }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("ویرایش پروفایل") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MessengerAvatar(avatarUrl, name, 56)
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(onClick = { picker.launch("image/*") }, enabled = photos.size < 6) { Text("افزودن عکس") }
                }
                if (photos.isNotEmpty()) {
                    Text("عکس‌های پروفایل • ${photos.size}/۶", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(photos, key = { it }) { photo ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box {
                                    AsyncImage(
                                        model = photo,
                                        contentDescription = "عکس پروفایل",
                                        modifier = Modifier.size(58.dp).clip(CircleShape).clickable {
                                            scope.launch {
                                                runCatching { repo.setPrimaryProfilePhoto(userId, photo); avatarUrl = photo }
                                                    .onFailure { onError(it.message ?: "تغییر عکس اصلی ناموفق بود.") }
                                            }
                                        }
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { repo.deleteProfilePhoto(userId, photo) }
                                                    .onSuccess {
                                                        photos = repo.getProfilePhotos(userId)
                                                        avatarUrl = repo.getProfile(userId).avatarUrl
                                                    }
                                                    .onFailure { onError(it.message ?: "حذف عکس ناموفق بود.") }
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd).size(22.dp)
                                    ) { Icon(Icons.Filled.Close, "حذف عکس", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp)) }
                                }
                                Text(if (photo == avatarUrl) "اصلی" else "انتخاب", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نام نمایشی") }, singleLine = true)
                OutlinedTextField(bio, { bio = it.take(160) }, modifier = Modifier.fillMaxWidth(), label = { Text("دربارهٔ من") }, minLines = 2)
                Text("تنظیمات نمایش آخرین بازدید را می‌توانی از بخش حریم خصوصی تغییر بدهی.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { repo.updateProfile(userId, name, bio, visibility) }
                        .onSuccess { runCatching { repo.getProfile(userId) }.onSuccess(onSaved).onFailure { onError(it.message ?: "پروفایل خوانده نشد.") } }
                        .onFailure { onError(it.message ?: "ذخیره پروفایل ناموفق بود.") }
                    busy = false
                }
            }) { Text(if (busy) "ذخیره..." else "ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessengerSearchDialog(
    repo: ChatRepository,
    conversations: List<ConversationItem>,
    onDismiss: () -> Unit,
    onUser: (Profile) -> Unit,
    onMessage: (ChatMessage) -> Unit,
    onChannel: (Conversation) -> Unit,
    onGroup: (Conversation) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var users by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var channels by remember { mutableStateOf<List<Conversation>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Conversation>>(emptyList()) }

    LaunchedEffect(query, selectedTab) {
        val clean = query.trim()
        if (clean.length < 2) {
            users = emptyList()
            messages = emptyList()
            channels = emptyList()
            groups = emptyList()
        } else {
            delay(250)
            when (selectedTab) {
                0 -> users = runCatching { repo.searchUsers(clean, 50) }.getOrDefault(emptyList())
                1 -> messages = runCatching { repo.searchAllMessages(clean, 60) }.getOrDefault(emptyList())
                2 -> channels = runCatching { repo.searchPublicChannels(clean, 40) }.getOrDefault(emptyList())
                3 -> groups = runCatching { repo.searchPublicGroups(clean, 40) }.getOrDefault(emptyList())
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جستجوی سراسری") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("عبارت جستجو") }
                )
                Spacer(Modifier.height(8.dp))
                TabRow(selectedTabIndex = selectedTab) {
                    listOf("کاربران", "پیام‌ها", "کانال‌ها", "گروه‌ها").forEachIndexed { index, label ->
                        Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                    }
                }
                when (selectedTab) {
                    0 -> LazyColumn(Modifier.heightIn(max = 290.dp)) {
                        items(users, key = { it.id }) { person ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onUser(person) }.padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val showPhoto = person.profilePhotoVisibility == "everyone" ||
                                    (person.profilePhotoVisibility == "contacts" && conversations.any {
                                        it.peerId == person.id && it.conversation.conversationType == "direct"
                                    })
                                MessengerAvatar(if (showPhoto) person.avatarUrl else null, person.displayName, 36)
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(person.displayName)
                                    Text("@${person.username}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    1 -> LazyColumn(Modifier.heightIn(max = 290.dp)) {
                        items(messages, key = { it.id }) { message ->
                            val chat = conversations.firstOrNull { it.conversation.id == message.conversationId }
                            if (chat != null) {
                                Column(
                                    Modifier.fillMaxWidth().clickable { onMessage(message) }.padding(vertical = 7.dp)
                                ) {
                                    Text(chat.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(messengerPreview(message), maxLines = 2, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    HorizontalDivider(Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                    }
                    2 -> LazyColumn(Modifier.heightIn(max = 290.dp)) {
                        items(channels, key = { it.id }) { channel ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onChannel(channel) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Campaign, null, tint = messengerAccent)
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(channel.title ?: "کانال بدون نام", fontWeight = FontWeight.SemiBold)
                                    Text(channel.description.orEmpty().ifBlank { "کانال عمومی" }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Text(
                                    if (conversations.any { it.conversation.id == channel.id }) "بازکردن" else "پیوستن",
                                    color = messengerAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    3 -> LazyColumn(Modifier.heightIn(max = 290.dp)) {
                        items(groups, key = { it.id }) { group ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onGroup(group) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Groups, null, tint = messengerAccent)
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.title ?: "گروه عمومی", fontWeight = FontWeight.SemiBold)
                                    Text(group.description.orEmpty().ifBlank { "گروه عمومی" }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Text("مشاهده", color = messengerAccent, fontSize = 11.sp)
                            }
                        }
                    }
                }
                if (query.trim().length < 2) {
                    Text("برای جستجو دست‌کم دو نویسه وارد کن.", Modifier.padding(top = 8.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

private fun messengerPreview(message: ChatMessage): String = when {
    message.deletedAt != null -> "این پیام حذف شد"
    message.messageType == "image" -> "تصویر"
    message.messageType == "video" -> "ویدئو"
    message.messageType == "voice" -> "پیام صوتی"
    message.messageType == "file" -> message.attachmentName ?: "فایل"
    else -> message.body
}

fun messengerTime(value: String): String = runCatching {
    val date = java.time.Instant.parse(value).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.Instant.now().atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    java.time.format.DateTimeFormatter.ofPattern(if (date.toLocalDate() == today) "HH:mm" else "MM/dd").format(date)
}.getOrDefault("")
