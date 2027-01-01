package com.amz.messenger

import android.content.Intent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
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
import com.amz.messenger.telegramport.TelegramNavigationStack
import com.amz.messenger.telegramport.TelegramActionBar
import com.amz.messenger.telegramport.TelegramBounceIconButton
import com.amz.messenger.telegramport.TelegramDrawerLayout
import com.amz.messenger.telegramport.TelegramProfileIdentityHeader
import com.amz.messenger.telegramport.TelegramAuthTextField
import com.amz.messenger.telegramport.TelegramAuthPrimaryButton
import com.amz.messenger.telegramport.TelegramPeopleSearchRules
import com.amz.messenger.telegramport.TelegramPeopleSearchField
import com.amz.messenger.telegramport.TelegramPersonRow
import com.amz.messenger.telegramport.TelegramPeopleSectionHeader
import com.amz.messenger.telegramport.TelegramDialogsEntry
import com.amz.messenger.telegramport.TelegramDialogsRecycler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.amz.messenger.data.*
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.isActive
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow

private enum class MessengerTab { CHATS, CONTACTS, CALLS, SAVED, SETTINGS }
private enum class MessengerFolder(val label: String) { ALL("همه"), PRIVATE("خصوصی"), GROUPS("گروه‌ها"), CHANNELS("کانال‌ها"), ARCHIVED("بایگانی") }
private val messengerAccent get() = MessengerChatStyleState.accentColor()
private val messengerSelected get() = MessengerChatStyleState.accentColor().copy(alpha = .92f)

/*
 * Telegram dialogs-shell adaptation:
 * - Upstream: TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java
 *   and org/telegram/ui/ActionBar/ActionBar.java
 * - Pinned Telegram Android revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * - Keeps the Telegram-style action bar, drawer-first navigation, search and
 *   compose affordances; data, navigation destinations and actions are owned
 *   by Rozhinagram/Supabase. No Telegram account or MTProto code is used here.
 * - See telegram-port/THIRD_PARTY_NOTICES.md (GPL-2.0-or-later).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessengerHome(
    userId: String,
    profile: Profile?,
    connectionStatus: String,
    repository: ChatRepository,
    auth: AuthRepository,
    initialError: String?,
    onError: (String) -> Unit,
    onClearError: () -> Unit,
    onProfileChanged: (Profile) -> Unit,
    onSignOut: () -> Unit,
    onThemeToggle: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val showStatus: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(localizeUiText(message)) }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val navigationStack = rememberSaveable(saver = TelegramNavigationStack.Saver) {
        TelegramNavigationStack("tab:CHATS")
    }
    var tab by rememberSaveable { mutableStateOf(MessengerTab.CHATS) }
    var folder by rememberSaveable { mutableStateOf(MessengerFolder.ALL) }
    var conversations by remember { mutableStateOf<List<ConversationItem>>(emptyList()) }
    var customFolders by remember { mutableStateOf<List<CustomChatFolder>>(emptyList()) }
    var selectedCustomFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCustomFolders by remember { mutableStateOf(false) }
    var stories by remember { mutableStateOf<List<StoryFeedItem>>(emptyList()) }
    var selected by remember { mutableStateOf<ConversationItem?>(null) }
    var selectedConversationIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelectedChats by remember { mutableStateOf(false) }
    var bulkChatMenuExpanded by remember { mutableStateOf(false) }
    var jumpToMessageId by remember { mutableStateOf<String?>(null) }
    var showNewChat by remember { mutableStateOf(false) }
    var newChatStartsInGroup by remember { mutableStateOf(false) }
    var showNewChannel by remember { mutableStateOf(false) }
    var showJoinInvite by remember { mutableStateOf(false) }
    var showStoryComposer by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showPrivacySettings by remember { mutableStateOf(false) }
    var showDeviceManagement by remember { mutableStateOf(false) }
    var showAppLockSettings by remember { mutableStateOf(false) }
    var showNotificationSettings by remember { mutableStateOf(false) }
    var showCloseFriends by remember { mutableStateOf(false) }
    var showContactsSync by remember { mutableStateOf(false) }
    var showDataStorage by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var previewingPublicConversation by remember { mutableStateOf<Conversation?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var deleteAccountPhrase by remember { mutableStateOf("") }
    var deletingAccount by remember { mutableStateOf(false) }
    var showChatAppearance by remember { mutableStateOf(false) }
    var viewingStory by remember { mutableStateOf<StoryFeedItem?>(null) }
    var loading by remember { mutableStateOf(false) }

    val reloadMutex = remember { kotlinx.coroutines.sync.Mutex() }
    var reloadPending by remember { mutableStateOf(false) }
    var pendingReloadMetadata by remember { mutableStateOf(false) }
    fun reload(
        showLoadingIfEmpty: Boolean = true,
        includeMetadata: Boolean = true,
        reportErrors: Boolean = true
    ) {
        scope.launch {
            if (!reloadMutex.tryLock()) {
                reloadPending = true
                pendingReloadMetadata = pendingReloadMetadata || includeMetadata
                return@launch
            }
            val showInitialLoading = showLoadingIfEmpty && conversations.isEmpty()
            if (showInitialLoading) loading = true
            try {
                val refreshed = repository.getConversations(userId, includeArchived = true)
                MessageStatusStore.update(
                    refreshed.mapNotNull { row ->
                        row.lastMessage?.let { message -> message.id to row.lastMessageStatus }
                    }.toMap()
                )
                if (conversations != refreshed) conversations = refreshed
                runCatching {
                    val encoded = Json { encodeDefaults = true }.encodeToString(
                        ListSerializer(ConversationItem.serializer()), refreshed
                    )
                    context.getSharedPreferences("rozhinagram_offline_chats", android.content.Context.MODE_PRIVATE)
                        .edit().putString(userId, encoded).apply()
                }.onFailure { Log.w("Rozhinagram-Offline", "Could not cache the chat list", it) }
                selected = selected?.let { current ->
                    refreshed.firstOrNull { it.conversation.id == current.conversation.id } ?: current
                }
                if (includeMetadata) {
                    customFolders = repository.getCustomFolders(userId)
                    stories = repository.getStoriesFeed(userId)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Refresh", "Chat list refresh failed", error)
                if (reportErrors) onError(error.message ?: "بارگذاری گفتگوها ناموفق بود.")
            } finally {
                if (showInitialLoading) loading = false
                reloadMutex.unlock()
                if (reloadPending) {
                    val metadata = pendingReloadMetadata
                    reloadPending = false
                    pendingReloadMetadata = false
                    reload(showLoadingIfEmpty = false, includeMetadata = metadata, reportErrors = false)
                }
            }
        }
    }
    // Open a cached direct chat immediately. For a first-time chat, create it with
    // one RPC and show a lightweight conversation item without waiting for the
    // expensive full chat-list rebuild (which also loads previews for every chat).
    fun openDirectContact(person: Profile) {
        val cached = conversations.firstOrNull {
            it.peerId == person.id && it.conversation.conversationType == "direct"
        }
        if (cached != null) {
            selected = cached
            return
        }
        scope.launch {
            runCatching {
                val conversationId = repository.createDirect(person.id)
                val existing = conversations.firstOrNull { it.conversation.id == conversationId }
                val now = java.time.Instant.now().toString()
                val optimistic = existing ?: ConversationItem(
                    conversation = Conversation(
                        id = conversationId,
                        createdBy = userId,
                        createdAt = now,
                        updatedAt = now,
                        conversationType = "direct"
                    ),
                    title = person.displayName.ifBlank { messengerUsername(person.username) },
                    subtitle = "گفتگوی خصوصی",
                    avatarUrl = person.avatarUrl.takeIf {
                        person.profilePhotoVisibility == "everyone" ||
                            person.profilePhotoVisibility == "contacts"
                    },
                    peerId = person.id
                )
                selected = optimistic

                // Refresh the list in the background; never block opening the chat on it.
                launch {
                    runCatching { repository.getConversations(userId, includeArchived = true) }
                        .onSuccess { refreshed ->
                            conversations = refreshed
                            if (selected?.conversation?.id == conversationId) {
                                selected = refreshed.firstOrNull { it.conversation.id == conversationId } ?: selected
                            }
                        }
                }
            }.onFailure { onError(it.message ?: "ساخت گفتگو ناموفق بود.") }
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, userId) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                reload(showLoadingIfEmpty = false, includeMetadata = true, reportErrors = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(userId, lifecycleOwner) {
        // Restore the last conversation list before trying the network. The
        // encrypted per-chat message cache is then available when a chat opens.
        if (conversations.isEmpty()) {
            val cached = runCatching {
                val raw = context.getSharedPreferences("rozhinagram_offline_chats", android.content.Context.MODE_PRIVATE)
                    .getString(userId, null) ?: return@runCatching emptyList()
                Json { ignoreUnknownKeys = true }.decodeFromString(
                    ListSerializer(ConversationItem.serializer()), raw
                )
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) conversations = cached
        }
        reload()
        val channel = SupabaseProvider.client.channel("amz:chat-list:$userId") {
            isPrivate = true
        }
        val chatListToken = auth.accessToken()
        if (chatListToken.isNullOrBlank()) {
            Log.w("AMZ-Realtime", "Chat-list subscription has no access token")
        } else {
            channel.updateAuth(chatListToken)
        }
        val messageEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
        }
        val deletionEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_deletions"
        }
        val deliveryEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_delivery_receipts"
        }
        val readEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_read_receipts"
        }
        val messageJob = launch(start = CoroutineStart.UNDISPATCHED) {
            messageEvents.collect { reload(showLoadingIfEmpty = false, includeMetadata = false, reportErrors = false) }
        }
        val deletionJob = launch(start = CoroutineStart.UNDISPATCHED) {
            deletionEvents.collect { reload(showLoadingIfEmpty = false, includeMetadata = false, reportErrors = false) }
        }
        val deliveryJob = launch(start = CoroutineStart.UNDISPATCHED) {
            deliveryEvents.collect { reload(showLoadingIfEmpty = false, includeMetadata = false, reportErrors = false) }
        }
        val readJob = launch(start = CoroutineStart.UNDISPATCHED) {
            readEvents.collect { reload(showLoadingIfEmpty = false, includeMetadata = false, reportErrors = false) }
        }
        try {
            // Realtime gives immediate previews; the slower poll is a safety net.
            runCatching { channel.subscribe(blockUntilSubscribed = true) }
                .onFailure { Log.e("AMZ-Realtime", "Chat-list subscription failed", it) }
            while (isActive) {
                delay(10_000)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    // Keep the chat list current even while another conversation is open.
                    // Metadata is refreshed on app resume, not on every fallback poll.
                    reload(showLoadingIfEmpty = false, includeMetadata = false, reportErrors = false)
                }
            }
        } finally {
            messageJob.cancel()
            deletionJob.cancel()
            deliveryJob.cancel()
            readJob.cancel()
            runCatching { channel.unsubscribe() }
        }
    }

    LaunchedEffect(initialError) {
        val message = initialError?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val isFailure = Regex("ناموفق|انجام نشد|خطا|دوباره تلاش").containsMatchIn(message)
        val result = snackbarHostState.showSnackbar(
            message = localizeUiText(message),
            actionLabel = if (isFailure) localizeUiText("تلاش مجدد") else null,
            withDismissAction = true,
            duration = if (isFailure) SnackbarDuration.Indefinite else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) reload()
        onClearError()
    }

    LaunchedEffect(tab, selected?.conversation?.id) {
        val conversationId = selected?.conversation?.id
        if (conversationId != null) {
            navigationStack.push("chat:$conversationId")
        } else {
            navigationStack.replaceRoot("tab:${tab.name}")
        }
    }

    BackHandler(enabled = navigationStack.currentRoute.startsWith("chat:")) {
        navigationStack.pop()
        selected = null
        jumpToMessageId = null
        reload()
    }
    BackHandler(enabled = selected == null && drawer.isOpen) {
        scope.launch { drawer.close() }
    }
    BackHandler(enabled = selected == null && !drawer.isOpen && tab != MessengerTab.CHATS) {
        navigationStack.popToRoot()
        tab = MessengerTab.CHATS
        folder = MessengerFolder.ALL
        selectedCustomFolderId = null
        selectedConversationIds = emptySet()
    }

    AnimatedContent(
        // Keep the animation identity tied to the conversation, not the changing
        // ConversationItem snapshot. Refreshing a chat preview must not dispose and
        // recreate the open chat screen (which resets scroll and composer state).
        targetState = selected?.conversation?.id,
        transitionSpec = {
            (if (targetState != null) {
                (slideInHorizontally(tween(230)) { it / 5 } + fadeIn(tween(230))) togetherWith
                    (slideOutHorizontally(tween(170)) { -it / 8 } + fadeOut(tween(170)))
            } else {
                (slideInHorizontally(tween(230)) { -it / 5 } + fadeIn(tween(230))) togetherWith
                    (slideOutHorizontally(tween(170)) { it / 8 } + fadeOut(tween(170)))
            }).using(SizeTransform(clip = false))
        },
        label = "home-chat-navigation"
    ) { targetConversationId ->
        val targetChat = selected?.takeIf { it.conversation.id == targetConversationId }
            ?: conversations.firstOrNull { it.conversation.id == targetConversationId }
        if (targetChat != null) {
            MessengerChatScreen(
                item = targetChat,
                userId = userId,
                profile = profile,
                connectionStatus = connectionStatus,
                repository = repository,
                auth = auth,
                allConversations = conversations,
                initialMessageId = jumpToMessageId,
                onBack = { selected = null; jumpToMessageId = null; reload() },
                onError = onError,
                onChanged = { reload() }
            )
        } else {
    val selectedChats = conversations.filter { it.conversation.id in selectedConversationIds }
    val activeCustomFolder = customFolders.firstOrNull { it.id == selectedCustomFolderId }
    val visible = conversations.filter { item ->
        if (activeCustomFolder != null) {
            item.conversation.conversationType in activeCustomFolder.conversationTypes &&
                (activeCustomFolder.includeMuted || !item.muted) && !item.archived
        } else when (folder) {
            MessengerFolder.ALL -> !item.archived
            MessengerFolder.PRIVATE -> item.conversation.conversationType == "direct" && !item.archived
            MessengerFolder.GROUPS -> item.conversation.conversationType == "group" && !item.archived
            MessengerFolder.CHANNELS -> item.conversation.conversationType == "channel" && !item.archived
            MessengerFolder.ARCHIVED -> item.archived
        }
    }

    TelegramDrawerLayout(
        drawerState = drawer,
        drawerContent = { drawerModifier ->
            Column(
                modifier = drawerModifier
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                MessengerDrawerHeader(profile, onClick = {
                    showProfile = true
                    scope.launch { drawer.close() }
                })
                HorizontalDivider()
                DrawerButton(
                    icon = Icons.Filled.ChatBubble,
                    label = "گفتگوها",
                    selected = tab == MessengerTab.CHATS,
                    onClick = { tab = MessengerTab.CHATS; folder = MessengerFolder.ALL; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.GroupAdd,
                    label = "گروه جدید",
                    selected = false,
                    onClick = { newChatStartsInGroup = true; showNewChat = true; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.PeopleAlt,
                    label = "مخاطبین",
                    selected = tab == MessengerTab.CONTACTS,
                    onClick = { tab = MessengerTab.CONTACTS; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Call,
                    label = "تماس‌ها",
                    selected = tab == MessengerTab.CALLS,
                    onClick = { tab = MessengerTab.CALLS; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Bookmark,
                    label = "پیام‌های ذخیره‌شده",
                    selected = tab == MessengerTab.SAVED,
                    onClick = { tab = MessengerTab.SAVED; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Settings,
                    label = "تنظیمات",
                    selected = tab == MessengerTab.SETTINGS,
                    onClick = { tab = MessengerTab.SETTINGS; scope.launch { drawer.close() } }
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DrawerButton(
                    icon = Icons.Filled.Campaign,
                    label = "کانال جدید",
                    selected = false,
                    onClick = { showNewChannel = true; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Link,
                    label = "پیوستن با لینک دعوت",
                    selected = false,
                    onClick = { showJoinInvite = true; scope.launch { drawer.close() } }
                )
                DrawerButton(
                    icon = Icons.Filled.Archive,
                    label = "بایگانی",
                    selected = folder == MessengerFolder.ARCHIVED,
                    onClick = { folder = MessengerFolder.ARCHIVED; tab = MessengerTab.CHATS; scope.launch { drawer.close() } }
                )
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().height(54.dp).clickable { onThemeToggle() }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (AMZThemeState.dark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = null,
                        tint = messengerAccent
                    )
                    Spacer(Modifier.width(18.dp))
                    Text(if (AMZThemeState.dark) "تم تاریک" else "تم روشن", modifier = Modifier.weight(1f))
                    Switch(
                        checked = AMZThemeState.dark,
                        onCheckedChange = { onThemeToggle() },
                        colors = amzSwitchColors()
                    )
                }
                Column(Modifier.padding(18.dp)) { Text("Rozhinagram • " + BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp); Text("Created by Amin", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp) }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TelegramActionBar(
                    title = {
                        if (selectedConversationIds.isNotEmpty()) {
                            Text("${selectedConversationIds.size} گفتگو انتخاب شد", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        } else Text(
                            "Rozhinagram",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            maxLines = 1,
                            modifier = Modifier.clickable { showProfile = true }
                        )
                    },
                    navigationIcon = {
                        TelegramBounceIconButton(
                            iconRes = if (selectedConversationIds.isNotEmpty()) R.drawable.ic_tg_close else R.drawable.ic_tg_menu,
                            contentDescription = if (selectedConversationIds.isNotEmpty()) "لغو انتخاب" else "منو",
                            tint = MaterialTheme.colorScheme.primary.toArgb(),
                            modifier = Modifier.size(width = 56.dp, height = 56.dp)
                        ) {
                            if (selectedConversationIds.isNotEmpty()) selectedConversationIds = emptySet()
                            else scope.launch { drawer.open() }
                        }
                    },
                    actions = {
                        if (selectedConversationIds.isNotEmpty()) {
                            IconButton(onClick = {
                                scope.launch {
                                    val targets = selectedChats
                                    var failed = 0
                                    targets.forEach { row ->
                                        runCatching { repository.setConversationPreference(row.conversation.id, userId, archived = true) }.onFailure { failed++ }
                                    }
                                    selectedConversationIds = emptySet()
                                    reload()
                                    snackbarHostState.showSnackbar(if (failed == 0) "گفتگوها بایگانی شدند." else "بایگانی بعضی گفتگوها انجام نشد.")
                                }
                            }) { Icon(Icons.Filled.Archive, "بایگانی انتخاب‌شده‌ها", tint = MaterialTheme.colorScheme.primary) }
                            IconButton(onClick = {
                                scope.launch {
                                    val targets = selectedChats
                                    val mute = !targets.all { it.muted }
                                    var failed = 0
                                    targets.forEach { row ->
                                        runCatching { repository.setConversationPreference(row.conversation.id, userId, muted = mute) }.onFailure { failed++ }
                                    }
                                    selectedConversationIds = emptySet()
                                    reload()
                                    snackbarHostState.showSnackbar(if (failed == 0) (if (mute) "گفتگوها بی‌صدا شدند." else "صدای گفتگوها فعال شد.") else "تغییر اعلان بعضی گفتگوها انجام نشد.")
                                }
                            }) { Icon(Icons.Filled.NotificationsOff, "بی‌صداکردن انتخاب‌شده‌ها", tint = MaterialTheme.colorScheme.primary) }
                            IconButton(onClick = { showDeleteSelectedChats = true }) {
                                Icon(Icons.Filled.DeleteOutline, "حذف گفتگوهای انتخاب‌شده", tint = MaterialTheme.colorScheme.error)
                            }
                            Box {
                                IconButton(onClick = { bulkChatMenuExpanded = true }) { Icon(Icons.Filled.MoreVert, "بیشتر", tint = MaterialTheme.colorScheme.primary) }
                                DropdownMenu(bulkChatMenuExpanded, { bulkChatMenuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("مسدودکردن مخاطبین انتخاب‌شده") },
                                        leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.primary) },
                                        enabled = selectedChats.any { it.conversation.conversationType == "direct" && it.peerId != null },
                                        onClick = {
                                            bulkChatMenuExpanded = false
                                            scope.launch {
                                                val peers = selectedChats.filter { it.conversation.conversationType == "direct" }.mapNotNull { it.peerId }.distinct()
                                                var failed = 0
                                                peers.forEach { peer -> runCatching { repository.blockUser(userId, peer) }.onFailure { failed++ } }
                                                selectedConversationIds = emptySet()
                                                snackbarHostState.showSnackbar(if (failed == 0) "مخاطبین انتخاب‌شده مسدود شدند." else "مسدودسازی بعضی مخاطبین انجام نشد.")
                                            }
                                        }
                                    )
                                }
                            }
                        } else {
                            TelegramBounceIconButton(
                                iconRes = R.drawable.ic_tg_search,
                                contentDescription = "جستجو",
                                tint = MaterialTheme.colorScheme.primary.toArgb(),
                                modifier = Modifier.size(width = 48.dp, height = 56.dp),
                                onClick = { showSearch = true }
                            )
                            TelegramBounceIconButton(
                                iconRes = R.drawable.ic_tg_compose,
                                contentDescription = "پیام جدید",
                                tint = MaterialTheme.colorScheme.primary.toArgb(),
                                modifier = Modifier.size(width = 48.dp, height = 56.dp)
                            ) {
                                newChatStartsInGroup = false
                                showNewChat = true
                            }
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },

        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(tween(170)) + slideInHorizontally(tween(190)) { it / 18 }) togetherWith
                            (fadeOut(tween(130)) + slideOutHorizontally(tween(150)) { -it / 18 })
                    },
                    label = "main-tab-navigation"
                ) { targetTab ->
                when (targetTab) {
                    MessengerTab.CHATS -> {
                        val dialogEntries = buildList<TelegramDialogsEntry> {
                            add(TelegramDialogsEntry.Folders)
                            if (folder != MessengerFolder.ARCHIVED) add(TelegramDialogsEntry.Stories)
                            when {
                                loading && visible.isEmpty() -> add(TelegramDialogsEntry.Loading)
                                visible.isEmpty() -> add(
                                    TelegramDialogsEntry.Empty(
                                        if (folder == MessengerFolder.ARCHIVED) "بایگانی خالی است" else "هنوز گفتگویی نداری",
                                        "با دکمه پیام جدید اولین گفتگو را شروع کن."
                                    )
                                )
                                else -> visible.forEach { add(TelegramDialogsEntry.Conversation(it)) }
                            }
                        }
                        TelegramDialogsRecycler(
                            entries = dialogEntries,
                            modifier = Modifier.fillMaxSize()
                        ) { entry ->
                            when (entry) {
                                TelegramDialogsEntry.Folders -> MessengerFolders(
                                    selected = folder,
                                    customFolders = customFolders,
                                    conversations = conversations,
                                    selectedCustomFolderId = selectedCustomFolderId,
                                    onSelect = { folder = it; selectedCustomFolderId = null },
                                    onSelectCustom = { selectedCustomFolderId = it; folder = MessengerFolder.ALL },
                                    onManage = { showCustomFolders = true }
                                )
                                TelegramDialogsEntry.Stories -> MessengerStoriesRail(
                                    stories,
                                    { showStoryComposer = true },
                                    { viewingStory = it }
                                )
                                TelegramDialogsEntry.Loading -> Box(
                                    Modifier.fillMaxWidth().height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = messengerAccent)
                                }
                                is TelegramDialogsEntry.Empty -> MessengerEmpty(entry.title, entry.subtitle)
                                is TelegramDialogsEntry.Conversation -> {
                                    val row = entry.item
                                    MessengerConversationRow(
                                        item = row,
                                        userId = userId,
                                        selected = row.conversation.id in selectedConversationIds,
                                        onClick = {
                                            if (selectedConversationIds.isNotEmpty()) {
                                                selectedConversationIds = if (row.conversation.id in selectedConversationIds) {
                                                    selectedConversationIds - row.conversation.id
                                                } else {
                                                    selectedConversationIds + row.conversation.id
                                                }
                                            } else selected = row
                                        },
                                        onLongClick = {
                                            selectedConversationIds = if (row.conversation.id in selectedConversationIds) {
                                                selectedConversationIds - row.conversation.id
                                            } else {
                                                selectedConversationIds + row.conversation.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    MessengerTab.CONTACTS -> MessengerContacts(
                        repository = repository,
                        conversations = conversations,
                        onOpen = { person -> openDirectContact(person) },
                        onRemove = { conversationId ->
                            scope.launch {
                                runCatching { repository.deleteDirectChatForMe(conversationId) }
                                    .onSuccess { reload() }
                                    .onFailure { onError(it.message ?: "حذف گفتگو ناموفق بود.") }
                            }
                        }
                    )
                    MessengerTab.CALLS -> MessengerEmpty(
                        "تماس‌ها",
                        "تاریخچهٔ تماس‌ها هنوز در این نسخه فعال نشده است."
                    )
                    MessengerTab.SAVED -> MessengerSaved(userId, repository) { message ->
                        conversations.firstOrNull { it.conversation.id == message.conversationId }?.let { selected = it }
                    }
                    MessengerTab.SETTINGS -> MessengerSettings(
                        profile = profile,
                        onEdit = { showProfile = true },
                        onPrivacy = { showPrivacySettings = true },
                        onDevices = { showDeviceManagement = true },
                        onAppLock = { showAppLockSettings = true },
                        onNotifications = { showNotificationSettings = true },
                        onCloseFriends = { showCloseFriends = true },
                        onContacts = { showContactsSync = true },
                        onDataStorage = { showDataStorage = true },
                        onAbout = { showAbout = true },
                        onLanguage = { showLanguage = true },
                        onTheme = onThemeToggle,
                        onAppearance = { showAppearance = true },
                        onChatAppearance = { showChatAppearance = true },
                        onSignOut = { showSignOutConfirm = true },
                        onDeleteAccount = { showDeleteAccountConfirm = true }
                    )
                }
                }
            }
        }
    }

    if (showDeleteSelectedChats) {
        val targets = selectedChats
        val canDeleteForEveryone = targets.isNotEmpty() && targets.all { row ->
            when (row.conversation.conversationType) {
                "direct" -> true
                "group" -> row.hasConversationPermission("delete_conversation")
                "channel" -> row.myRole == "owner"
                else -> false
            }
        }
        AlertDialog(
            onDismissRequest = { showDeleteSelectedChats = false },
            title = { Text("حذف گفتگوهای انتخاب‌شده") },
            text = {
                Text(
                    if (canDeleteForEveryone) {
                        "می‌خواهی این گفتگوها فقط از حساب خودت حذف شوند یا برای هر دو طرف پاک شوند؟"
                    } else {
                        "گفتگوهای خصوصی از فهرست تو حذف می‌شوند و از گروه‌ها و کانال‌ها خارج خواهی شد."
                    }
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    TextButton(onClick = {
                        showDeleteSelectedChats = false
                        scope.launch {
                            var failed = 0
                            targets.forEach { row ->
                                runCatching {
                                    if (row.conversation.conversationType == "direct") {
                                        repository.deleteDirectChatForMe(row.conversation.id)
                                    } else {
                                        repository.leaveConversation(row.conversation.id, userId)
                                    }
                                }.onFailure { failed++ }
                            }
                            selectedConversationIds = emptySet()
                            reload()
                            snackbarHostState.showSnackbar(
                                if (failed == 0) "گفتگوهای انتخاب‌شده حذف شدند." else "حذف یا خروج از $failed گفتگو انجام نشد."
                            )
                        }
                    }) { Text("فقط من") }
                    if (canDeleteForEveryone) TextButton(onClick = {
                        showDeleteSelectedChats = false
                        scope.launch {
                            var failed = 0
                            targets.forEach { row ->
                                runCatching {
                                    if (row.conversation.conversationType == "direct") {
                                        repository.deleteDirectChatForEveryone(row.conversation.id)
                                    } else {
                                        repository.deleteGroupChannelForEveryone(row.conversation.id)
                                    }
                                }.onFailure { failed++ }
                            }
                            selectedConversationIds = emptySet()
                            reload()
                            snackbarHostState.showSnackbar(
                                if (failed == 0) "گفتگوها برای هر دو طرف حذف شدند." else "حذف برای هر دو طرف در $failed گفتگو انجام نشد."
                            )
                        }
                    }) { Text("برای هر دو طرف", color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedChats = false }) { Text("انصراف") }
            }
        )
    }

    if (showChatAppearance) MessengerChatAppearanceDialog(
        onDismiss = { showChatAppearance = false },
        onSaved = { showStatus("تنظیمات ظاهر چت ذخیره شد.") }
    )

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) { showDeleteAccountConfirm = false; deleteAccountPhrase = "" } },
            title = { Text("حذف دائمی حساب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("با حذف حساب، پروفایل، تصاویر، استوری‌ها، یادداشت‌ها، فایل‌های بارگذاری‌شده، دستگاه‌های فعال و تنظیمات شخصی پاک می‌شوند.")
                    Text("متن پیام‌های قبلی ممکن است برای حفظ تاریخچهٔ گفتگو نزد طرف مقابل باقی بماند؛ پیوست‌های بارگذاری‌شده توسط حسابت حذف می‌شوند.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("این عملیات قابل بازگشت نیست.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = deleteAccountPhrase,
                        onValueChange = { deleteAccountPhrase = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !deletingAccount,
                        label = { Text("برای تأیید بنویس: حذف حساب") }
                    )
                    if (deletingAccount) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("در حال حذف امن حساب و اطلاعات…", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deletingAccount && deleteAccountPhrase.trim() == "حذف حساب",
                    onClick = {
                        deletingAccount = true
                        scope.launch {
                            runCatching { auth.deleteAccount(context) }
                                .onSuccess {
                                    showDeleteAccountConfirm = false
                                    deleteAccountPhrase = ""
                                    onSignOut()
                                }
                                .onFailure { onError(it.message ?: "حذف حساب انجام نشد.") }
                            deletingAccount = false
                        }
                    }
                ) { Text("حذف دائمی", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !deletingAccount, onClick = {
                    showDeleteAccountConfirm = false
                    deleteAccountPhrase = ""
                }) { Text("انصراف") }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("خروج از حساب") },
            text = { Text("از حساب Rozhinagram خارج شوی؟") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) { Text("خروج") }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("انصراف") }
            }
        )
    }

    if (showJoinInvite) InviteJoinDialog(repository, { showJoinInvite = false }, { reload() }, onError)

    if (showCustomFolders) CustomFoldersDialog(userId, repository, { showCustomFolders = false }, { reload() }, onError)

    if (showNewChat) MessengerNewChat(
        repository = repository,
        conversations = conversations,
        onDismiss = { showNewChat = false; newChatStartsInGroup = false },
        onOpen = { person ->
            showNewChat = false
            newChatStartsInGroup = false
            openDirectContact(person)
        },
        onGroup = { title, selectedPeople, isPublic ->
            showNewChat = false
            newChatStartsInGroup = false
            scope.launch {
                runCatching { repository.createGroup(title, selectedPeople.map { it.id }, isPublic) }
                    .onSuccess { reload(); showStatus("گروه ساخته شد.") }
                    .onFailure { onError(it.message ?: "ساخت گروه ناموفق بود.") }
            }
        },
        initialGroup = newChatStartsInGroup
    )

    if (showNewChannel) MessengerNewChannel({ showNewChannel = false }) { title, description ->
        showNewChannel = false
        scope.launch {
            runCatching { repository.createChannel(title, description) }
                .onSuccess { reload(); showStatus("کانال ساخته شد.") }
                .onFailure { onError(it.message ?: "ساخت کانال ناموفق بود.") }
        }
    }

    if (showStoryComposer) MessengerStoryComposer(repository, userId, { showStoryComposer = false }) {
        showStoryComposer = false
        scope.launch { stories = runCatching { repository.getStoriesFeed(userId) }.getOrDefault(stories) }
    }

    if (viewingStory != null) MessengerStoryViewer(
        story = viewingStory!!,
        userId = userId,
        repo = repository,
        onDismiss = { viewingStory = null },
        onError = onError,
        onStatus = showStatus,
        onDeleted = { storyId ->
            stories = stories.filterNot { it.story.id == storyId }
            viewingStory = null
        }
    )
    if (showProfile && profile != null) MessengerProfileEditor(profile, repository, userId, { showProfile = false }, { onProfileChanged(it); showProfile = false }, onError)
    if (showContactsSync) ContactsSyncDialog(repository, { showContactsSync = false }, onError) { person ->
        showContactsSync = false
        openDirectContact(person)
    }
    if (showDataStorage) MessengerDataStoragePage(onDismiss = { showDataStorage = false })
    if (showAbout) MessengerAboutPage(onDismiss = { showAbout = false })
    if (showLanguage) MessengerLanguagePage(onDismiss = { showLanguage = false })
    if (showAppearance) MessengerAppearancePage(onDismiss = { showAppearance = false })
    if (showCloseFriends) StoryCloseFriendsDialog(userId, repository, { showCloseFriends = false }, onError)
    if (showNotificationSettings) NotificationPreferencesDialog(userId, repository, { showNotificationSettings = false }, onError)
    if (showAppLockSettings) AppLockSettingsDialog({ showAppLockSettings = false }, { showAppLockSettings = false }, onError)
    if (showDeviceManagement) DeviceManagementDialog(repository, PushRegistration.currentDeviceId(androidx.compose.ui.platform.LocalContext.current), { showDeviceManagement = false }, onError)
    if (showPrivacySettings && profile != null) MessengerPrivacySettingsDialog(
        profile = profile,
        repository = repository,
        userId = userId,
        onDismiss = { showPrivacySettings = false },
        onSaved = { onProfileChanged(it); showPrivacySettings = false },
        onError = onError
    )
    if (showSearch) MessengerSearchDialog(
        repo = repository,
        userId = userId,
        conversations = conversations,
        onDismiss = { showSearch = false },
        onUser = { person ->
            showSearch = false
            openDirectContact(person)
        },
        onMessage = { message ->
            showSearch = false
            conversations.firstOrNull { it.conversation.id == message.conversationId }?.let { chat ->
                selected = chat
                jumpToMessageId = message.id
            } ?: onError("گفتگوی مربوط به این پیام در فهرست فعلی پیدا نشد.")
        },
        onChannel = { publicConversation ->
            showSearch = false
            previewingPublicConversation = publicConversation
        }
    )

    previewingPublicConversation?.let { preview ->
        PublicConversationPreviewDialog(
            conversation = preview,
            repository = repository,
            userId = userId,
            isMember = conversations.any { it.conversation.id == preview.id },
            onDismiss = { previewingPublicConversation = null },
            onOpen = {
                selected = conversations.firstOrNull { it.conversation.id == preview.id }
                previewingPublicConversation = null
            },
            onJoin = {
                scope.launch {
                    runCatching {
                        if (preview.conversationType == "channel") {
                            repository.joinPublicChannel(preview.id)
                            true
                        } else {
                            repository.joinPublicGroup(preview.id)
                        }
                    }.onSuccess { joined ->
                        previewingPublicConversation = null
                        if (joined) {
                            val refreshed = repository.getConversations(userId, includeArchived = true)
                            conversations = refreshed
                            selected = refreshed.firstOrNull { it.conversation.id == preview.id }
                            if (selected == null) onError("عضویت انجام شد اما گفتگو هنوز در فهرست ظاهر نشده است.")
                        } else {
                            showStatus("درخواست عضویت ارسال شد؛ پس از تأیید مدیر، گفتگو نمایش داده می‌شود.")
                        }
                    }.onFailure { onError(it.message ?: "پیوستن به گفتگو ناموفق بود.") }
                }
            }
        )
    }
        }
    }
}

@Composable
private fun MessengerDrawerHeader(profile: Profile?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(
                messengerAccent.copy(alpha = 0.88f),
                messengerAccent.copy(alpha = 0.62f),
                messengerAccent.copy(alpha = 0.30f),
                MaterialTheme.colorScheme.surface
            )))
            .clickable(onClick = onClick)
            .padding(19.dp)
    ) {
        MessengerAvatar(profile?.avatarUrl, profile?.displayName ?: "A", 60)
        Spacer(Modifier.height(10.dp))
        Text(profile?.displayName ?: localizeUiText("حساب Rozhinagram"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(messengerUsername(profile?.username.orEmpty()), color = Color(0xFFB6D1E5), fontSize = 12.sp)
        if (!profile?.bio.isNullOrBlank()) {
            Text(profile?.bio.orEmpty(), color = Color(0xFFD6E5F0), fontSize = 12.sp)
        }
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
        icon = { Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary) },
        label = { Text(label, color = if (selected) Color.White else tint, maxLines = 1) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp).height(48.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = messengerSelected,
            unselectedContainerColor = Color.Transparent,
            selectedIconColor = Color.White,
            selectedTextColor = Color.White,
            unselectedIconColor = MaterialTheme.colorScheme.primary,
            unselectedTextColor = tint
        )
    )
}

private fun unreadFolderProjection(conversations: List<ConversationItem>): List<FolderUnreadItem> =
    conversations.map { item ->
        FolderUnreadItem(
            conversationType = item.conversation.conversationType,
            unreadCount = item.unreadCount,
            archived = item.archived,
            muted = item.muted
        )
    }

private fun folderUnreadCount(conversations: List<ConversationItem>, folder: MessengerFolder): Int =
    countStandardFolderUnread(unreadFolderProjection(conversations), StandardFolderType.valueOf(folder.name))

private fun customFolderUnreadCount(conversations: List<ConversationItem>, folder: CustomChatFolder): Int =
    countCustomFolderUnread(unreadFolderProjection(conversations), folder.conversationTypes.toSet(), folder.includeMuted)

@Composable
private fun MessengerFolders(
    selected: MessengerFolder,
    customFolders: List<CustomChatFolder>,
    conversations: List<ConversationItem>,
    selectedCustomFolderId: String?,
    onSelect: (MessengerFolder) -> Unit,
    onSelectCustom: (String) -> Unit,
    onManage: () -> Unit
) {
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(MessengerFolder.entries) { folder ->
            val unread = folderUnreadCount(conversations, folder)
            FilterChip(
                selected == folder && selectedCustomFolderId == null,
                { onSelect(folder) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.label, fontSize = 12.sp)
                        if (unread > 0) UnreadCounter(unread, muted = false)
                    }
                }
            )
        }
        items(customFolders, key = { it.id }) { folder ->
            val unread = customFolderUnreadCount(conversations, folder)
            FilterChip(
                selectedCustomFolderId == folder.id,
                { onSelectCustom(folder.id) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.name, fontSize = 12.sp)
                        if (unread > 0) UnreadCounter(unread, muted = false)
                    }
                }
            )
        }
        item { FilterChip(false, onManage, label = { Icon(Icons.Filled.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary); Text("پوشه‌ها") }) }
    }
}

@Composable
private fun UnreadCounter(count: Int, muted: Boolean) {
    Box(
        Modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(CircleShape)
            .background(if (muted) Color(0xFF687582) else Color(0xFF5288C1))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            messengerPersianDigits(if (count > 99) "99+" else count.toString()),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MessengerStoriesRail(stories: List<StoryFeedItem>, onAdd: () -> Unit, onOpen: (StoryFeedItem) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val distinctStories = stories.distinctBy { it.owner.id }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(32.dp).clickable { expanded = !expanded }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("استوری‌ها", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = localizeUiText(if (expanded) "جمع‌کردن استوری‌ها" else "نمایش استوری‌ها"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
        ) {
            LazyRow(
                Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "my-story") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(62.dp).clickable(onClick = onAdd)
                    ) {
                        Box(
                            Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = localizeUiText("افزودن استوری"), tint = messengerAccent, modifier = Modifier.size(27.dp))
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("استوری من", fontSize = 10.sp, maxLines = 1)
                    }
                }
                items(distinctStories, key = { it.owner.id }) { story ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(62.dp).clickable { onOpen(story) }
                    ) {
                        Box(
                            Modifier.size(56.dp).clip(CircleShape)
                                .background(if (story.viewed) MaterialTheme.colorScheme.outline else messengerAccent)
                                .padding(3.dp)
                        ) {
                            MessengerAvatar(story.owner.avatarUrl, story.owner.displayName, 50)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(story.owner.displayName.take(10), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessengerBottomBar(
    selected: MessengerTab,
    onSelect: (MessengerTab) -> Unit
) {
    val items = listOf(
        Triple(MessengerTab.CHATS, Icons.Filled.ChatBubble, "گفتگوها"),
        Triple(MessengerTab.CONTACTS, Icons.Filled.PeopleAlt, "مخاطبین"),
        Triple(MessengerTab.SAVED, Icons.Filled.Bookmark, "ذخیره‌ها"),
        Triple(MessengerTab.SETTINGS, Icons.Filled.Settings, "تنظیمات")
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Row(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (tab, icon, label) ->
                val isSelected = selected == tab
                Surface(
                    modifier = Modifier.weight(1f).animateContentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onSelect(tab) },
                    color = if (isSelected) messengerAccent else Color.Transparent,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = if (isSelected) 5.dp else 0.dp,
                    tonalElevation = if (isSelected) 2.dp else 0.dp
                ) {
                    Row(
                        Modifier.height(42.dp).padding(horizontal = 3.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            icon,
                            contentDescription = localizeUiText(label),
                            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                        if (isSelected) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                label,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessengerConversationRow(
    item: ConversationItem,
    userId: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    TelegramDialogCell(
        item = item,
        userId = userId,
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick
    )
}

@Composable
fun MessengerAvatar(url: String?, name: String, size: Int = 48) {
    if (!url.isNullOrBlank()) {
        AMZAnimatedImage(
            url,
            name,
            modifier = Modifier.size(size.dp).aspectRatio(1f).clip(CircleShape),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
    } else {
        Box(
            Modifier.size(size.dp).aspectRatio(1f).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF336D91), Color(0xFF25485F)))),
            contentAlignment = Alignment.Center
        ) {
            Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.2).sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessengerContacts(
    repository: ChatRepository,
    conversations: List<ConversationItem>,
    onOpen: (Profile) -> Unit,
    onRemove: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loadingContacts by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var removeTarget by remember { mutableStateOf<Profile?>(null) }

    val directPeerIds = remember(conversations) {
        conversations.asSequence()
            .filter { it.conversation.conversationType == "direct" && !it.archived }
            .mapNotNull { it.peerId }
            .distinct()
            .toList()
    }
    val directConversationByPeer = remember(conversations) {
        conversations.filter { it.conversation.conversationType == "direct" && !it.archived }
            .mapNotNull { row -> row.peerId?.let { it to row.conversation.id } }
            .toMap()
    }

    LaunchedEffect(directPeerIds) {
        loadingContacts = true
        errorText = null
        try {
            contacts = repository.getProfilesByIds(directPeerIds)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            errorText = failure.message ?: "بارگذاری مخاطبین انجام نشد."
        } finally {
            loadingContacts = false
        }
    }

    LaunchedEffect(query) {
        val clean = TelegramPeopleSearchRules.normalizeQuery(query)
        if (clean.isBlank() || !TelegramPeopleSearchRules.shouldSearch(query)) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(280)
        searching = true
        errorText = null
        try {
            searchResults = repository.searchUsers(clean)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            searchResults = emptyList()
            errorText = failure.message ?: "جستجوی مخاطبین ناموفق بود."
        } finally {
            searching = false
        }
    }

    val isSearchMode = query.isNotBlank()
    val displayedPeople = if (isSearchMode) searchResults else contacts
    val groupedPeople = displayedPeople
        .sortedBy { TelegramPeopleSearchRules.sortKey(it.displayName, it.username) }
        .groupBy { TelegramPeopleSearchRules.sectionKey(it.displayName, it.username) }
        .toSortedMap()

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        TelegramPeopleSearchField(value = query, onValueChange = { query = it })
        Spacer(Modifier.height(8.dp))
        when {
            errorText != null -> MessengerEmpty("خطا در مخاطبین", errorText!!)
            isSearchMode && !TelegramPeopleSearchRules.shouldSearch(query) ->
                MessengerEmpty("جستجوی مخاطب", "برای جستجو دست‌کم سه نویسه وارد کن.")
            searching || (!isSearchMode && loadingContacts) -> Row(
                Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.Center
            ) { CircularProgressIndicator(Modifier.size(24.dp)) }
            groupedPeople.isEmpty() -> MessengerEmpty(
                if (isSearchMode) "کاربری پیدا نشد" else "هنوز مخاطبی نداری",
                if (isSearchMode) "نام یا نام کاربری را دوباره بررسی کن."
                else "گفتگوهای خصوصی در این فهرست نمایش داده می‌شوند. برای پیدا کردن افراد جدید جستجو کن."
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                groupedPeople.forEach { (section, sectionProfiles) ->
                    stickyHeader(key = "contacts-section-$section") {
                        TelegramPeopleSectionHeader(section)
                    }
                    items(sectionProfiles, key = { it.id }) { person ->
                        val conversationId = directConversationByPeer[person.id]
                        TelegramPersonRow(
                            profile = person,
                            isExistingContact = conversationId != null,
                            onClick = { onOpen(person) },
                            trailingContent = {
                                if (conversationId != null) {
                                    IconButton(onClick = { removeTarget = person }) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "حذف از فهرست گفتگوها",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    removeTarget?.let { person ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("حذف مخاطب از فهرست؟") },
            text = {
                Text("گفتگوی خصوصی با ${person.displayName} فقط از فهرست حساب تو حذف می‌شود؛ پیام‌های طرف مقابل حذف نخواهند شد.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val conversationId = directConversationByPeer[person.id]
                    removeTarget = null
                    if (conversationId != null) onRemove(conversationId)
                }) { Text("حذف گفتگو") }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun MessengerNewChat(
    repository: ChatRepository,
    conversations: List<ConversationItem>,
    onDismiss: () -> Unit,
    onOpen: (Profile) -> Unit,
    onGroup: (String, List<Profile>, Boolean) -> Unit,
    initialGroup: Boolean = false
) {
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var group by remember(initialGroup) { mutableStateOf(initialGroup) }
    var isPublicGroup by remember { mutableStateOf(false) }
    var people by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var selected by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val clean = TelegramPeopleSearchRules.normalizeQuery(query)
        if (!TelegramPeopleSearchRules.shouldSearch(query)) {
            people = emptyList()
            searching = false
        } else {
            delay(300)
            searching = true
            people = runCatching { repository.searchUsers(clean) }.getOrDefault(emptyList())
            searching = false
        }
    }

    MessengerFullScreenPage(if (group) "گروه جدید" else "پیام جدید", onDismiss) {
        if (group) {
            Text("نام گروه", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                title,
                { title = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("نام گروه") }
            )
            Spacer(Modifier.height(12.dp))
            Text("نمایش گروه", fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = !isPublicGroup, onClick = { isPublicGroup = false })
                Text("خصوصی", modifier = Modifier.weight(1f), fontSize = 13.sp)
                RadioButton(selected = isPublicGroup, onClick = { isPublicGroup = true })
                Text("عمومی", fontSize = 13.sp)
            }
            Text(
                if (isPublicGroup) "گروه عمومی در جستجوی گروه‌ها نمایش داده می‌شود."
                else "گروه خصوصی در جستجو نمایش داده نمی‌شود و فقط با دعوت می‌توان به آن پیوست.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("انتخاب اعضا • ${messengerPersianDigits(selected.size.toString())}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TelegramPeopleSearchField(
            value = query,
            onValueChange = { query = it },
            hint = "جستجوی نام یا نام کاربری (حداقل ۳ حرف)"
        )
        Spacer(Modifier.height(8.dp))
        when {
            !TelegramPeopleSearchRules.shouldSearch(query) ->
                MessengerEmpty("جستجوی مخاطب", "برای نمایش پیشنهادها حداقل سه حرف وارد کن.")
            searching -> Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) { CircularProgressIndicator(Modifier.size(24.dp)) }
            people.isEmpty() -> MessengerEmpty("مخاطبی پیدا نشد", "نام یا نام کاربری را بررسی کن.")
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp)) {
                items(people, key = { it.id }) { person ->
                    val checked = selected.any { it.id == person.id }
                    val isContact = conversations.any {
                        it.peerId == person.id && it.conversation.conversationType == "direct"
                    }
                    TelegramPersonRow(
                        profile = person,
                        isExistingContact = isContact,
                        onClick = {
                            if (group) {
                                selected = if (checked) selected.filterNot { it.id == person.id } else selected + person
                            } else {
                                onOpen(person)
                            }
                        },
                        trailingContent = {
                            if (group) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { enabled ->
                                        selected = if (enabled) selected + person else selected.filterNot { it.id == person.id }
                                    }
                                )
                            }
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (group) {
            Button(
                enabled = title.trim().length >= 2 && selected.isNotEmpty(),
                onClick = { onGroup(title.trim(), selected, isPublicGroup) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("ساخت گروه") }
        } else {
            OutlinedButton(onClick = { group = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.GroupAdd, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("ساخت گروه جدید")
            }
        }
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("انصراف") }
    }
}

@Composable
private fun MessengerNewChannel(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    MessengerFullScreenPage("کانال جدید", onDismiss) {
        Text("با ساخت کانال می‌توانی پیام‌ها و رسانه‌ها را برای دنبال‌کنندگان منتشر کنی.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Spacer(Modifier.height(15.dp))
        OutlinedTextField(title, { title = it.take(60) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام کانال") })
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(description, { description = it.take(500) }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("توضیحات کانال") })
        Spacer(Modifier.height(18.dp))
        Button(enabled = title.trim().length >= 2, onClick = { onCreate(title.trim(), description.trim()) }, modifier = Modifier.fillMaxWidth()) {
            Text("ساخت کانال")
        }
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("انصراف") }
    }
}

@Composable
private fun PublicConversationPreviewDialog(
    conversation: Conversation,
    repository: ChatRepository,
    userId: String,
    isMember: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onJoin: () -> Unit
) {
    var previewMessages by remember(conversation.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loading by remember(conversation.id) { mutableStateOf(true) }
    var failed by remember(conversation.id) { mutableStateOf(false) }
    val isChannel = conversation.conversationType == "channel"

    LaunchedEffect(conversation.id) {
        loading = true
        failed = false
        runCatching { repository.getMessages(conversation.id, userId, pageSize = 25) }
            .onSuccess { previewMessages = it }
            .onFailure { failed = true }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(conversation.title ?: if (isChannel) "کانال" else "گروه") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    conversation.description.orEmpty().ifBlank {
                        if (isChannel) "پیش‌نمایش کانال عمومی" else "پیش‌نمایش گروه عمومی"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    }
                    failed -> Text("پیش‌نمایش پیام‌ها بارگذاری نشد.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    previewMessages.isEmpty() -> Text("هنوز پیامی برای نمایش وجود ندارد.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    else -> LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(previewMessages, key = { it.id }) { message ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                Text(messengerPreview(message), fontSize = 12.sp, maxLines = 4)
                                Text(messengerTime(message.createdAt), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HorizontalDivider(Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                if (!isMember) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isChannel) "می‌توانی ابتدا پست‌های کانال را ببینی و در صورت تمایل عضو شوی."
                        else if (conversation.requiresInviteApproval) "عضویت در این گروه نیازمند تأیید مدیر است."
                        else "برای ارسال پیام در گروه باید ابتدا عضو شوی.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (isMember) TextButton(onClick = onOpen) { Text("بازکردن گفتگو") }
            else TextButton(onClick = onJoin, enabled = !loading) { Text(if (isChannel) "عضویت در کانال" else "عضویت در گروه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun MessengerSaved(userId: String, repository: ChatRepository, onOpen: (ChatMessage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf<List<SavedNote>>(emptyList()) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var selectedFile by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedNoteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val selectedCount = selectedNoteIds.size + selectedMessageIds.size
    fun toggleNote(id: String) { selectedNoteIds = if (id in selectedNoteIds) selectedNoteIds - id else selectedNoteIds + id }
    fun toggleMessage(id: String) { selectedMessageIds = if (id in selectedMessageIds) selectedMessageIds - id else selectedMessageIds + id }
    fun exitSelection() { selectionMode = false; selectedNoteIds = emptySet(); selectedMessageIds = emptySet() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selectedFile = it }

    suspend fun refreshSaved() {
        notes = repository.getSavedNotes(userId)
        messages = repository.getSavedMessages(userId)
    }
    LaunchedEffect(userId) {
        runCatching { refreshSaved() }.onFailure { error = it.message ?: "بارگذاری پیام‌های ذخیره‌شده ناموفق بود." }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Bookmark, null, tint = messengerAccent, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("پیام‌های ذخیره‌شده", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(if (selectionMode) "$selectedCount مورد انتخاب شده" else "فضای شخصی برای یادداشت‌ها و فایل‌ها", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selectionMode) {
                TextButton(onClick = { confirmDelete = "selected" }, enabled = selectedCount > 0) { Text("حذف") }
                TextButton(onClick = { exitSelection() }) { Text("لغو") }
            } else {
                TextButton(onClick = { selectionMode = true }) { Text("انتخاب") }
                IconButton(onClick = { confirmDelete = "all" }) { Icon(Icons.Filled.DeleteSweep, "پاک‌کردن تاریخچه", tint = MaterialTheme.colorScheme.error) }
            }
            IconButton(onClick = {
                scope.launch {
                    error = null
                    runCatching { refreshSaved() }
                        .onSuccess { info = "فهرست پیام‌های ذخیره‌شده به‌روزرسانی شد." }
                        .onFailure { error = it.message ?: "بارگذاری پیام‌های ذخیره‌شده ناموفق بود." }
                }
            }) { Icon(Icons.Filled.Refresh, "تازه‌سازی", tint = MaterialTheme.colorScheme.primary) }
        }
        HorizontalDivider()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (notes.isEmpty() && messages.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.BookmarkBorder, null, tint = messengerAccent, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("هنوز چیزی ذخیره نکرده‌ای")
                            Text("یادداشت بنویس یا عکس، ویدئو و فایل بفرست.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            items(notes, key = { "note-${it.id}" }) { note ->
                Card(
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        onClick = { if (selectionMode) toggleNote(note.id) },
                        onLongClick = { selectionMode = true; toggleNote(note.id) }
                    ),
                    colors = CardDefaults.cardColors(containerColor = if (note.id in selectedNoteIds) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        if (selectionMode) Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = note.id in selectedNoteIds, onCheckedChange = { toggleNote(note.id) })
                            Text("انتخاب یادداشت", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        if (note.body.isNotBlank()) Text(note.body)
                        if (!note.signedUrl.isNullOrBlank()) {
                            Spacer(Modifier.height(7.dp))
                            when {
                                note.attachmentMime?.startsWith("image/") == true ->
                                    AMZAnimatedImage(note.signedUrl!!, note.attachmentName ?: "تصویر", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp)))
                                note.attachmentMime?.startsWith("video/") == true ->
                                    OutlinedButton(onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(note.signedUrl))) }
                                            .onFailure { error = "بازکردن ویدئو ناموفق بود." }
                                    }) { Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.primary); Text(note.attachmentName ?: "پخش ویدئو") }
                                else ->
                                    OutlinedButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(note.signedUrl), note.attachmentMime ?: "*/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        }.onFailure { error = "بازکردن فایل ناموفق بود." }
                                    }) { Icon(Icons.Filled.AttachFile, null, tint = MaterialTheme.colorScheme.primary); Text(note.attachmentName ?: "بازکردن فایل", maxLines = 1) }
                            }
                        }
                        Text(messengerTime(note.createdAt), modifier = Modifier.align(Alignment.End).padding(top = 5.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(messages, key = { "saved-${it.id}" }) { msg ->
                Row(
                    Modifier.fillMaxWidth().combinedClickable(
                        onClick = { if (selectionMode) toggleMessage(msg.id) else onOpen(msg) },
                        onLongClick = { selectionMode = true; toggleMessage(msg.id) }
                    ).background(if (msg.id in selectedMessageIds) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(10.dp)).padding(vertical = 5.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectionMode) Checkbox(checked = msg.id in selectedMessageIds, onCheckedChange = { toggleMessage(msg.id) })
                    else Icon(Icons.Filled.BookmarkAdded, null, tint = messengerAccent)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(msg.body.ifBlank { messengerPreview(msg) }, maxLines = 2)
                        Text("پیام ذخیره‌شده از گفتگو • ${messengerTime(msg.createdAt)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!selectionMode) Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
        if (!error.isNullOrBlank()) Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp), fontSize = 12.sp)
        if (!info.isNullOrBlank()) Text(info!!, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp), fontSize = 12.sp)
        if (selectedFile != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AttachFile, null, tint = messengerAccent)
                Text(selectedFile?.lastPathSegment?.substringAfterLast('/') ?: "فایل انتخاب شد", modifier = Modifier.weight(1f), maxLines = 1)
                IconButton(onClick = { selectedFile = null }) { Icon(Icons.Filled.Close, "حذف فایل انتخاب‌شده", tint = MaterialTheme.colorScheme.primary) }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(onClick = { picker.launch("*/*") }, enabled = !busy) {
                Icon(Icons.Filled.AttachFile, "پیوست فایل", tint = messengerAccent)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(10000) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("پیامی برای خودت بنویس...") },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp)
            )
            IconButton(
                enabled = !busy && (text.isNotBlank() || selectedFile != null),
                onClick = {
                    busy = true
                    error = null
                    info = null
                    scope.launch {
                        runCatching { repository.createSavedNote(context, userId, text, selectedFile) }
                            .onSuccess {
                                text = ""
                                selectedFile = null
                                info = "یادداشت ذخیره شد."
                                runCatching { refreshSaved() }.onFailure { info = "یادداشت ذخیره شد، اما فهرست به‌روزرسانی نشد. برای تازه‌سازی از دکمهٔ بالای صفحه استفاده کن." }
                            }
                            .onFailure { error = it.message ?: "ذخیره پیام ناموفق بود." }
                        busy = false
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(21.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Send, "ذخیره", tint = messengerAccent)
            }
        }
    }
    if (confirmDelete != null) {
        val action = confirmDelete
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (action == "all") "پاک‌کردن تاریخچه؟" else "حذف موارد انتخاب‌شده؟") },
            text = { Text(if (action == "all") "تمام یادداشت‌ها، فایل‌ها و پیام‌های ذخیره‌شده از فضای شخصی تو حذف می‌شوند. این کار قابل بازگشت نیست." else "$selectedCount مورد انتخاب‌شده از پیام‌های ذخیره‌شده حذف می‌شود.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    confirmDelete = null
                    busy = true
                    scope.launch {
                        runCatching {
                            if (action == "all") {
                                repository.deleteAllSavedNotes(userId)
                                repository.deleteAllSavedMessages(userId)
                            } else {
                                selectedNoteIds.forEach { repository.deleteSavedNote(userId, it) }
                                selectedMessageIds.forEach { repository.deleteSavedMessage(userId, it) }
                            }
                            refreshSaved()
                        }.onSuccess {
                            exitSelection()
                            info = if (action == "all") "تاریخچهٔ پیام‌های ذخیره‌شده پاک شد." else "موارد انتخاب‌شده حذف شدند."
                            error = null
                        }.onFailure { error = it.message ?: "حذف موارد انتخاب‌شده ناموفق بود." }
                        busy = false
                    }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun MessengerSettings(
    profile: Profile?,
    onEdit: () -> Unit,
    onPrivacy: () -> Unit,
    onDevices: () -> Unit,
    onAppLock: () -> Unit,
    onNotifications: () -> Unit,
    onCloseFriends: () -> Unit,
    onContacts: () -> Unit,
    onDataStorage: () -> Unit,
    onAbout: () -> Unit,
    onLanguage: () -> Unit,
    onTheme: () -> Unit,
    onAppearance: () -> Unit,
    onChatAppearance: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    var showSupportDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    fun matches(label: String, description: String = ""): Boolean {
        val q = settingsQuery.trim().lowercase()
        return q.isBlank() || label.lowercase().contains(q) || description.lowercase().contains(q) ||
            localizeUiText(label).lowercase().contains(q) || localizeUiText(description).lowercase().contains(q)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        OutlinedTextField(
            value = settingsQuery,
            onValueChange = { settingsQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("جستجو در تنظیمات") },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (settingsQuery.isNotBlank()) IconButton(onClick = { settingsQuery = "" }) {
                    Icon(Icons.Filled.Close, "پاک کردن", tint = MaterialTheme.colorScheme.primary)
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        if (matches("حساب", "account")) MessengerSettingsSection("حساب")
        if (matches("ویرایش پروفایل", "profile username")) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onEdit).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MessengerAvatar(profile?.avatarUrl, profile?.displayName ?: "A", 58)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile?.displayName ?: "حساب کاربری", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(messengerUsername(profile?.username.orEmpty()), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text("ویرایش پروفایل", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
            }
            Icon(if (AMZLanguageState.isEnglish) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft, null, tint = MaterialTheme.colorScheme.primary)
        }

        if (matches("چت", "chat")) MessengerSettingsSection("چت")
        if (matches("تنظیمات چت", "رنگ پس‌زمینه اندازه متن")) MessengerSettingRow(Icons.Filled.Palette, "تنظیمات چت", "رنگ، پس‌زمینه و اندازه نوشته‌ها", onChatAppearance, Color(0xFF5288C1))
        if (matches("همگام‌سازی مخاطبین", "یافتن دوستان")) MessengerSettingRow(Icons.Filled.Contacts, "همگام‌سازی مخاطبین", "یافتن دوستانی که در Rozhinagram حساب دارند", onContacts, Color(0xFF5288C1))

        if (matches("حریم خصوصی", "privacy")) MessengerSettingsSection("حریم خصوصی")
        if (matches("حریم خصوصی", "آخرین بازدید")) MessengerSettingRow(Icons.Filled.Lock, "حریم خصوصی", "آخرین بازدید، عکس پروفایل و رسید خواندن", onPrivacy, Color(0xFF6B9DD1))
        if (matches("دستگاه‌های فعال", "لغو دسترسی")) MessengerSettingRow(Icons.Filled.Devices, "دستگاه‌های فعال", "مشاهده و لغو دسترسی دستگاه‌ها", onDevices, Color(0xFF5288C1))
        if (matches("قفل برنامه", "رمز اختصاصی")) MessengerSettingRow(Icons.Filled.Fingerprint, "قفل برنامه", "رمز ۶ تا ۱۲ رقمی؛ تغییر و لغو با رمز فعلی", onAppLock, Color(0xFF5F9CC8))

        if (matches("اعلان‌ها", "notifications")) MessengerSettingsSection("اعلان‌ها")
        if (matches("اعلان‌ها", "تنظیم اعلان")) MessengerSettingRow(Icons.Filled.Notifications, "اعلان‌ها", "تنظیم اعلان‌های برنامه", onNotifications, Color(0xFF5288C1))
        if (matches("دوستان نزدیک استوری", "دوستان نزدیک")) MessengerSettingRow(Icons.Filled.Group, "دوستان نزدیک استوری", "مدیریت فهرست دوستان نزدیک", onCloseFriends, Color(0xFF7CA5C7))

        if (matches("داده و حافظه", "مدیریت رسانه")) MessengerSettingsSection("داده و حافظه")
        if (matches("داده و حافظه", "مدیریت رسانه‌ها")) MessengerSettingRow(Icons.Filled.Storage, "داده و حافظه", "مدیریت رسانه‌ها و حافظهٔ موقت", onDataStorage, Color(0xFFB58B65))

        if (matches("زبان برنامه", "فارسی English")) MessengerSettingsSection("زبان")
        if (matches("زبان برنامه", "فارسی English")) MessengerSettingRow(Icons.Filled.Language, "زبان برنامه", "فارسی / English", onLanguage, Color(0xFF6B9DD1))

        if (matches("درباره Rozhinagram", "نسخه")) MessengerSettingsSection("درباره")
        if (matches("درباره Rozhinagram", "نسخه")) MessengerSettingRow(Icons.Filled.Info, "درباره Rozhinagram", "نسخهٔ " + BuildConfig.VERSION_NAME, onAbout, Color(0xFF8F9DAA))

        if (matches("ظاهر", "تم")) MessengerSettingsSection("ظاهر")
        if (matches("تم برنامه", "روشن تاریک")) TelegramSettingsSwitchCell(
            title = "تم برنامه",
            subtitle = if (AMZThemeState.dark) "تم تاریک" else "تم روشن",
            checked = AMZThemeState.dark,
            onCheckedChange = { onTheme() },
            icon = Icons.Filled.DarkMode,
            divider = false
        )
        if (matches("ظاهر برنامه", "رنگ اصلی تم روشن تاریک")) MessengerSettingRow(
            Icons.Filled.Palette,
            "ظاهر برنامه",
            "انتخاب تم روشن یا تاریک و رنگ اصلی همه بخش‌ها",
            onAppearance,
            Color(0xFF5288C1)
        )

        if (matches("پشتیبانی", "support")) MessengerSettingsSection("پشتیبانی")
        if (matches("تماس با پشتیبانی", "@Ammmin_33")) MessengerSettingRow(Icons.Filled.HelpOutline, "تماس با پشتیبانی", "@Ammmin_33", {
            showSupportDialog = true
        }, Color(0xFF5288C1))

        Spacer(Modifier.height(12.dp))
        if (matches("خروج از حساب", "خروج")) MessengerSettingRow(Icons.Filled.Logout, "خروج از حساب", "خروج پس از تأیید", onSignOut, Color(0xFFE07A72))
        if (matches("حذف حساب کاربری", "حذف دائمی")) MessengerSettingRow(Icons.Filled.DeleteForever, "حذف حساب کاربری", "حذف دائمی پروفایل و اطلاعات شخصی", onDeleteAccount, Color(0xFFE05252))
        if (settingsQuery.isBlank()) Text("Created by Amin", modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
    if (showSupportDialog) AlertDialog(
        onDismissRequest = { showSupportDialog = false },
        icon = { Icon(Icons.Filled.HelpOutline, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("تماس با پشتیبانی") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("برای دریافت پشتیبانی، لطفاً در تلگرام به شناسهٔ زیر پیام دهید:")
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                    Text("@Ammmin_33", modifier = Modifier.fillMaxWidth().padding(14.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString("@Ammmin_33"))
                showSupportDialog = false
            }) { Text("کپی شناسه") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    showSupportDialog = false
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/Ammmin_33"))) }
                }) { Text("بازکردن تلگرام") }
                TextButton(onClick = { showSupportDialog = false }) { Text("بستن") }
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    auth: AuthRepository,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    onStatus: (String) -> Unit = onError
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    var changeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun cancelAndClose() {
        changeJob?.cancel()
        changeJob = null
        onDismiss()
    }

    AlertDialog(
        // Back, outside tap, and the explicit Cancel button all close the dialog.
        // If a request is running, cancel its coroutine instead of trapping the user.
        onDismissRequest = { cancelAndClose() },
        title = { Text("تغییر رمز عبور") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("برای امنیت حساب، ابتدا رمز فعلی را وارد کن؛ سپس رمز جدید را ثبت کن.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("رمز فعلی") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = if (reveal) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = next,
                    onValueChange = { next = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("رمز جدید") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = if (reveal) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("تکرار رمز جدید") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = if (reveal) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reveal, onCheckedChange = { reveal = it }, enabled = !busy)
                    Text("نمایش رمزها", fontSize = 12.sp)
                }
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("در حال بررسی رمز فعلی و ذخیره رمز جدید…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (current.isBlank()) { onError("رمز فعلی را وارد کن."); return@TextButton }
                if (next.length < 8) { onError("رمز جدید باید حداقل ۸ کاراکتر باشد."); return@TextButton }
                if (next != confirm) { onError("تکرار رمز جدید یکسان نیست."); return@TextButton }
                busy = true
                changeJob = scope.launch {
                    try {
                        auth.changePassword(current, next)
                        onStatus("رمز عبور با موفقیت تغییر کرد.")
                        onDismiss()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        onError(failure.message ?: "تغییر رمز عبور ناموفق بود.")
                    } finally {
                        busy = false
                        changeJob = null
                    }
                }
            }) { Text(if (busy) "در حال ذخیره..." else "تغییر رمز") }
        },
        dismissButton = {
            TextButton(onClick = { cancelAndClose() }) { Text("لغو") }
        }
    )
}

@Composable
private fun amzSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = Color(0xFF5288C1),
    checkedBorderColor = Color(0xFF5288C1),
    uncheckedThumbColor = Color(0xFFD4DDE5),
    uncheckedTrackColor = Color(0xFF344453),
    uncheckedBorderColor = Color(0xFF526879)
)

@Composable
private fun MessengerSettingsSection(title: String) {
    TelegramSettingsSection(title)
}

@Composable
private fun MessengerSettingIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
    }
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
    var lastSeen by remember(profile.id) { mutableStateOf(com.amz.messenger.telegramport.TelegramPrivacyRules.normalizeVisibility(profile.lastSeenVisibility)) }
    var photo by remember(profile.id) { mutableStateOf(com.amz.messenger.telegramport.TelegramPrivacyRules.normalizeVisibility(profile.profilePhotoVisibility, "everyone")) }
    var typing by remember(profile.id) { mutableStateOf(com.amz.messenger.telegramport.TelegramPrivacyRules.normalizeVisibility(profile.typingVisibility)) }
    var receipts by remember(profile.id) { mutableStateOf(profile.readReceiptsEnabled) }
    var searchable by remember(profile.id) { mutableStateOf(profile.isSearchable) }
    var busy by remember { mutableStateOf(false) }

    MessengerFullScreenPage("حریم خصوصی", onDismiss) {
        TelegramSettingsSection("حریم خصوصی")
        PrivacyVisibilityOptions("آخرین بازدید و وضعیت آنلاین", lastSeen) { lastSeen = it }
        PrivacyVisibilityOptions("عکس پروفایل", photo) { photo = it }
        PrivacyVisibilityOptions("وضعیت در حال نوشتن", typing) { typing = it }
        TelegramSettingsSection("تعاملات")
        TelegramSettingsSwitchCell(
            title = "قابلیت جستجوی حساب",
            subtitle = "اگر خاموش باشد، حساب تو در جستجوی کاربران نمایش داده نمی‌شود.",
            checked = searchable,
            onCheckedChange = { searchable = it },
            icon = Icons.Filled.Search
        )
        TelegramSettingsSwitchCell(
            title = "رسید خواندن پیام‌ها",
            subtitle = "با خاموش‌کردن، تیک آبی خوانده‌شدن پیام‌ها برای دیگران ارسال نمی‌شود.",
            checked = receipts,
            onCheckedChange = { receipts = it },
            icon = Icons.Filled.DoneAll,
            divider = false
        )
        Spacer(Modifier.height(8.dp))
        Text("«مخاطبین» در این نسخه یعنی افرادی که با آن‌ها گفتگوی مستقیم داری.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        repository.updatePrivacySettings(userId, lastSeen, photo, typing, receipts, searchable)
                        val updatedProfile = repository.getProfile(userId)
                        onSaved(updatedProfile)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        onError(failure.message ?: "ذخیره تنظیمات حریم خصوصی ناموفق بود.")
                    } finally {
                        busy = false
                    }
                }
            }
        ) { Text(if (busy) "در حال ذخیره..." else "ذخیره تنظیمات") }
    }
}

@Composable
private fun PrivacyVisibilityOptions(title: String, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TelegramSettingsCell(title = title, subtitle = "چه کسانی می‌توانند این مورد را ببینند؟", showChevron = false, divider = false)
        listOf("everyone" to "همه", "contacts" to "مخاطبین", "nobody" to "هیچ‌کس").forEachIndexed { index, (value, label) ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { onSelect(value) }
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
                RadioButton(selected = selected == value, onClick = { onSelect(value) })
            }
            if (index != 2) HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = .16f),
                thickness = 0.5.dp
            )
        }
    }
}

@Composable
private fun MessengerSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit = {},
    tint: Color = messengerAccent
) {
    TelegramSettingsCell(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = onClick
    )
}

@Composable
private fun MessengerStoryComposer(repo: ChatRepository, userId: String, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var audience by remember { mutableStateOf("everyone") }
    var repliesEnabled by remember { mutableStateOf(true) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri = it }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("استوری جدید") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("متن") }, minLines = 2)
                OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Image, null, tint = MaterialTheme.colorScheme.primary); Text(if (uri == null) "افزودن تصویر" else "تصویر انتخاب شد") }
                OutlinedButton(onClick = { picker.launch("video/*") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Videocam, null, tint = MaterialTheme.colorScheme.primary); Text("انتخاب ویدئو") }
                Text("چه کسانی استوری را ببینند؟", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("everyone" to "همه", "contacts" to "مخاطبین", "close_friends" to "دوستان نزدیک").forEach { (value, label) ->
                        FilterChip(selected = audience == value, onClick = { audience = value }, label = { Text(label, fontSize = 10.sp) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("اجازه پاسخ به استوری", modifier = Modifier.weight(1f), fontSize = 12.sp)
                    Switch(checked = repliesEnabled, onCheckedChange = { repliesEnabled = it }, colors = amzSwitchColors())
                }
                if (!error.isNullOrBlank()) Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (text.isNotBlank() || uri != null), onClick = {
                busy = true
                scope.launch {
                    runCatching { repo.createStory(context, uri, text, userId, audience, repliesEnabled) }
                        .onSuccess { onDone() }
                        .onFailure { error = safeUiError(it.message, "ارسال استوری ناموفق بود. لطفاً دوباره تلاش کنید.") }
                    busy = false
                }
            }) { Text(if (busy) "در حال ارسال..." else "انتشار") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun MessengerStoryViewer(
    story: StoryFeedItem,
    userId: String,
    repo: ChatRepository,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    onStatus: (String) -> Unit,
    onDeleted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var replyText by remember(story.story.id) { mutableStateOf("") }
    var sendingReply by remember { mutableStateOf(false) }
    var storyReplies by remember(story.story.id) { mutableStateOf<List<StoryReply>>(emptyList()) }
    var showDeleteConfirm by remember(story.story.id) { mutableStateOf(false) }
    var deleting by remember(story.story.id) { mutableStateOf(false) }
    LaunchedEffect(story.story.id) {
        if (story.owner.id != userId) repo.viewStory(story.story.id, userId)
        else storyReplies = runCatching { repo.getStoryReplies(story.story.id) }.getOrDefault(emptyList())
    }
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
                        AMZAnimatedImage(story.mediaUrl, "استوری", modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp).clip(RoundedCornerShape(14.dp)))
                    } else Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(story.mediaUrl))) }
                            .onFailure { onError("بازکردن ویدئو ناموفق بود.") }
                    }) { Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.primary); Text("پخش ویدئو") }
                }
                if (story.story.body.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(story.story.body) }
                if (story.owner.id == userId && storyReplies.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("پاسخ‌ها", style = MaterialTheme.typography.titleSmall)
                    storyReplies.forEach { reply -> Text(reply.body, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), style = MaterialTheme.typography.bodySmall) }
                }
                if (story.owner.id != userId && story.story.repliesEnabled) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(replyText, { replyText = it.take(1000) }, modifier = Modifier.fillMaxWidth(), label = { Text("پاسخ به استوری") }, singleLine = true)
                    TextButton(enabled = replyText.isNotBlank() && !sendingReply, onClick = {
                        sendingReply = true
                        scope.launch {
                            runCatching { repo.replyToStory(story.story.id, userId, replyText) }
                                .onSuccess { replyText = ""; onStatus("پاسخ استوری ارسال شد.") }
                                .onFailure { onError(it.message ?: "ارسال پاسخ ناموفق بود.") }
                            sendingReply = false
                        }
                    }) { Text("ارسال پاسخ") }
                }
                Text("استوری پس از ۲۴ ساعت منقضی می‌شود.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (story.owner.id == userId) {
                    TextButton(enabled = !deleting, onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Filled.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                        Text("حذف استوری", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("بستن") }
            }
        }
    )
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteConfirm = false },
            title = { Text("حذف استوری؟") },
            text = { Text("این استوری برای همه حذف می‌شود و دیگر قابل مشاهده نخواهد بود.") },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    scope.launch {
                        runCatching { repo.deleteStory(story.story.id, userId) }
                            .onSuccess { onDeleted(story.story.id) }
                            .onFailure { onError(it.message ?: "حذف استوری ناموفق بود.") }
                        deleting = false
                        showDeleteConfirm = false
                    }
                }) { Text(if (deleting) "در حال حذف..." else "حذف") }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { showDeleteConfirm = false }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun MessengerProfileEditor(profile: Profile, repo: ChatRepository, userId: String, onDismiss: () -> Unit, onSaved: (Profile) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio.orEmpty()) }
    var visibility by remember { mutableStateOf(profile.lastSeenVisibility) }
    var avatarUrl by remember { mutableStateOf(profile.avatarUrl) }
    var busy by remember { mutableStateOf(false) }
    var showDeleteMainAvatarConfirm by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf<List<ProfilePhoto>>(emptyList()) }
    var galleryBusy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching { repo.updateAvatar(userId, uri, context) }
                .onSuccess { avatarUrl = it }
                .onFailure { onError(it.message ?: "آپلود تصویر ناموفق بود.") }
        }
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            galleryBusy = true
            runCatching { repo.addProfilePhoto(userId, uri, context) }
                .onSuccess { photos = (photos + it).sortedBy { photo -> photo.position } }
                .onFailure { onError(it.message ?: "افزودن عکس پروفایل ناموفق بود.") }
            galleryBusy = false
        }
    }
    LaunchedEffect(userId) { photos = runCatching { repo.getProfilePhotos(userId) }.getOrDefault(emptyList()) }

    MessengerFullScreenPage("ویرایش پروفایل", onDismiss) {
        TelegramSettingsSection("تصویر حساب")
        TelegramProfileIdentityHeader(
            displayName = name,
            username = messengerUsername(profile.username),
            avatar = { MessengerAvatar(avatarUrl, name, 112) }
        )
        MessengerSettingRow(
            Icons.Filled.PhotoCamera,
            "تغییر عکس اصلی پروفایل",
            "انتخاب تصویر جدید برای حساب",
            onClick = { picker.launch("image/*") }
        )
        if (!avatarUrl.isNullOrBlank()) {
            TelegramSettingsCell(
                title = "حذف عکس اصلی پروفایل",
                subtitle = "عکس‌های گالری جداگانه باقی می‌مانند",
                icon = Icons.Filled.DeleteOutline,
                onClick = { showDeleteMainAvatarConfirm = true },
                destructive = true
            )
        }
        TelegramSettingsSection("گالری عکس‌های پروفایل")
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            photos.forEach { photo ->
                Column(Modifier.padding(end = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        MessengerAvatar(photo.signedUrl, name, 64)
                        IconButton(
                            onClick = {
                                scope.launch {
                                    runCatching { repo.deleteProfilePhoto(userId, photo.id) }
                                        .onSuccess { photos = photos.filterNot { it.id == photo.id } }
                                        .onFailure { onError(it.message ?: "حذف عکس ناموفق بود.") }
                                }
                            },
                            modifier = Modifier.align(Alignment.TopEnd).size(24.dp)
                        ) { Icon(Icons.Filled.Close, "حذف عکس", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp)) }
                    }
                }
            }
        }
        TelegramSettingsCell(
            title = if (galleryBusy) "در حال افزودن عکس..." else "افزودن عکس پروفایل",
            subtitle = "حداکثر ۶ تصویر • ${photos.size}/6",
            icon = Icons.Filled.AddPhotoAlternate,
            onClick = { if (photos.size < 6 && !galleryBusy) galleryPicker.launch("image/*") },
            showChevron = true
        )
        TelegramSettingsSection("اطلاعات حساب")
        TelegramSettingsCell(
            title = "نام کاربری",
            value = messengerUsername(profile.username),
            showChevron = false
        )
        TelegramSettingsCell(
            title = "شماره تلفن",
            value = profile.phoneNumber,
            subtitle = "برای امنیت حساب از این صفحه قابل تغییر نیست",
            showChevron = false
        )
        TelegramSettingsSection("اطلاعات عمومی")
        TelegramAuthTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("نام نمایشی") },
            singleLine = true
        )
        Spacer(Modifier.height(10.dp))
        TelegramAuthTextField(
            value = bio,
            onValueChange = { bio = it.take(160) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("دربارهٔ من") },
            minLines = 3
        )
        Spacer(Modifier.height(8.dp))
        Text("تنظیمات نمایش آخرین بازدید را می‌توانی از بخش حریم خصوصی تغییر بدهی.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        TelegramAuthPrimaryButton(
            text = if (busy) "در حال ذخیره..." else "ذخیره تغییرات",
            enabled = !busy && name.trim().length >= 2,
            onClick = {
                busy = true
                scope.launch {
                    runCatching { repo.updateProfile(userId, name, bio, visibility) }
                        .onSuccess {
                            runCatching { repo.getProfile(userId) }
                                .onSuccess(onSaved)
                                .onFailure { onError(it.message ?: "پروفایل خوانده نشد.") }
                        }
                        .onFailure { onError(it.message ?: "ذخیره پروفایل ناموفق بود.") }
                    busy = false
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("انصراف") }
    }
    if (showDeleteMainAvatarConfirm) AlertDialog(
        onDismissRequest = { showDeleteMainAvatarConfirm = false },
        title = { Text("حذف عکس پروفایل") },
        text = { Text("عکس اصلی پروفایل حذف شود؟ عکس‌های گالری جداگانه باقی می‌مانند.") },
        confirmButton = {
            TextButton(onClick = {
                showDeleteMainAvatarConfirm = false
                scope.launch {
                    runCatching { repo.deleteMainAvatar(userId) }
                        .onSuccess { avatarUrl = null; onSaved(it) }
                        .onFailure { onError(it.message ?: "حذف عکس اصلی ناموفق بود.") }
                }
            }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { showDeleteMainAvatarConfirm = false }) { Text("انصراف") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessengerSearchDialog(
    repo: ChatRepository,
    userId: String,
    conversations: List<ConversationItem>,
    onDismiss: () -> Unit,
    onUser: (Profile) -> Unit,
    onMessage: (ChatMessage) -> Unit,
    onChannel: (Conversation) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var users by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var channels by remember { mutableStateOf<List<Conversation>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Conversation>>(emptyList()) }

    LaunchedEffect(query, selectedTab) {
        val clean = query.trim()
        val minimumLength = if (selectedTab == 0) 3 else 2
        if (clean.length < minimumLength) {
            users = emptyList()
            messages = emptyList()
            channels = emptyList()
            groups = emptyList()
        } else {
            delay(250)
            when (selectedTab) {
                0 -> users = runCatching { repo.searchUsers(clean, 50) }.getOrDefault(emptyList())
                1 -> messages = runCatching { repo.searchAllMessages(clean, userId, 60) }.getOrDefault(emptyList())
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
                                    Text(messengerUsername(person.username), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text(channel.title ?: localizeUiText("کانال بدون نام"), fontWeight = FontWeight.SemiBold)
                                    Text(channel.description.orEmpty().ifBlank { "کانال عمومی" }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Text(
                                    if (conversations.any { it.conversation.id == channel.id }) "بازکردن" else "مشاهده",
                                    color = messengerAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    else -> LazyColumn(Modifier.heightIn(max = 290.dp)) {
                        items(groups, key = { it.id }) { group ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onChannel(group) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Groups, null, tint = messengerAccent)
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.title ?: "گروه بدون نام", fontWeight = FontWeight.SemiBold)
                                    Text(group.description.orEmpty().ifBlank { "گروه عمومی" }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Text(
                                    if (conversations.any { it.conversation.id == group.id }) "بازکردن" else "مشاهده",
                                    color = messengerAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
                val minimumSearchLength = if (selectedTab == 0) 3 else 2
                if (query.trim().length < minimumSearchLength) {
                    val hint = if (selectedTab == 0) {
                        "برای جستجوی مخاطب، ۳ نویسه وارد کن."
                    } else {
                        "برای جستجو دست‌کم دو نویسه وارد کن."
                    }
                    Text(hint, Modifier.padding(top = 8.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

private fun messengerPreview(message: ChatMessage): String = when {
    message.deletedAt != null -> "این پیام حذف شد"
    message.messageType == "image" -> "تصویر"
    message.messageType == "gif" -> "GIF"
    message.messageType == "video" -> "ویدئو"
    message.messageType == "voice" -> "پیام صوتی"
    message.messageType == "file" -> message.attachmentName ?: "فایل"
    message.messageType == "poll" -> "نظرسنجی: " + message.body
    message.messageType == "sticker" -> message.body
    else -> message.body
}

fun messengerTime(value: String): String = messengerClock(value)
