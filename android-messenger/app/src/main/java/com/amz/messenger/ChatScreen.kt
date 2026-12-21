package com.amz.messenger

import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.amz.messenger.data.*
import com.amz.messenger.media.VoiceRecorder
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.decodeJoinsAs
import io.github.jan.supabase.realtime.decodeLeavesAs
import io.github.jan.supabase.realtime.track
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessengerChatScreen(
    item: ConversationItem,
    userId: String,
    profile: Profile?,
    repository: ChatRepository,
    auth: AuthRepository,
    allConversations: List<ConversationItem>,
    initialMessageId: String? = null,
    onBack: () -> Unit,
    onError: (String) -> Unit,
    onChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val messageFocusRequester = remember { FocusRequester() }
    val draftPreferences = remember(context) { context.getSharedPreferences("amz_messenger_drafts", android.content.Context.MODE_PRIVATE) }
    val draftKey = "$userId:${item.conversation.id}"
    val listState = rememberLazyListState()
    val refreshMutex = remember(item.conversation.id) { Mutex() }
    val directPeerId = item.peerId.takeIf { item.conversation.conversationType == "direct" }
    var peerProfile by remember(directPeerId) { mutableStateOf<Profile?>(null) }
    var showPeerProfile by remember { mutableStateOf(false) }
    var presenceByUser by remember(item.conversation.id) { mutableStateOf<Map<String, ChatPresence>>(emptyMap()) }
    var updateTypingPresence by remember { mutableStateOf<suspend (Boolean) -> Unit>({}) }
    var messages by remember(item.conversation.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var lastMarkedIncomingMessageId by remember(item.conversation.id) { mutableStateOf<String?>(null) }
    var autoScrollToLatest by remember(item.conversation.id) { mutableStateOf(false) }
    var loadingOlderMessages by remember(item.conversation.id) { mutableStateOf(false) }
    var hasMoreOlderMessages by remember(item.conversation.id) { mutableStateOf(true) }
    var initialScrollCompleted by remember(item.conversation.id) { mutableStateOf(false) }
    var messageTtlSeconds by remember(item.conversation.id) { mutableStateOf(0L) }
    var ttlMenuExpanded by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember(item.conversation.id) { mutableStateOf(false) }
    var pollStates by remember(item.conversation.id) { mutableStateOf<Map<String, PollUiState>>(emptyMap()) }
    var messageFieldValue by remember(item.conversation.id) {
        val draft = draftPreferences.getString(draftKey, "").orEmpty()
        mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length)))
    }
    val messageText = messageFieldValue.text
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageIds by remember(item.conversation.id) { mutableStateOf<Set<String>>(emptySet()) }
    var historyMessage by remember(item.conversation.id) { mutableStateOf<ChatMessage?>(null) }
    var historyRows by remember(item.conversation.id) { mutableStateOf<List<MessageEditHistory>>(emptyList()) }
    var historyLoading by remember(item.conversation.id) { mutableStateOf(false) }
    val toggleMessageSelection: (String) -> Unit = { id ->
        selectedMessageIds = if (id in selectedMessageIds) selectedMessageIds - id else selectedMessageIds + id
    }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showMembers by remember { mutableStateOf(false) }
    var showConversationSettings by remember(item.conversation.id) { mutableStateOf(false) }
    var confirmDeleteDirectChat by remember(item.conversation.id) { mutableStateOf(false) }
    var confirmBulkDeleteForEveryone by remember(item.conversation.id) { mutableStateOf(false) }
    var showPinned by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var reactions by remember { mutableStateOf<Map<String, List<ReactionSummary>>>(emptyMap()) }
    var readIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var emojiVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var voiceRecorder by remember { mutableStateOf<VoiceRecorder?>(null) }

    DisposableEffect(item.conversation.id) {
        AMZAppState.activeConversationId = item.conversation.id
        onDispose {
            if (AMZAppState.activeConversationId == item.conversation.id) {
                AMZAppState.activeConversationId = null
            }
        }
    }


    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) startVoiceRecording(context, onError, { voiceRecorder = it; recording = true })
        else onError("برای ضبط پیام صوتی، مجوز میکروفون لازم است.")
    }

    suspend fun refresh() {
        refreshMutex.lock()
        try {
        val latest = runCatching { repository.getMessages(item.conversation.id, userId) }.getOrNull() ?: return
        val refreshedPolls = mutableMapOf<String, PollUiState>()
        latest.filter { it.messageType == "poll" }.forEach { pollMessage ->
            runCatching { repository.getPollState(pollMessage.id, userId) }.getOrNull()?.let { refreshedPolls[pollMessage.id] = it }
        }
        if (refreshedPolls != pollStates) pollStates = refreshedPolls
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: Int.MAX_VALUE
        val shouldFollow = initialMessageId == null && (lastVisible == Int.MAX_VALUE || lastVisible >= (messages.lastIndex - 2).coerceAtLeast(0))
        val mergedMessages = (messages + latest).distinctBy { it.id }.sortedBy { it.createdAt }.takeLast(500)
        if (mergedMessages != messages) messages = mergedMessages
        runCatching { repository.saveCachedMessages(userId, item.conversation.id, mergedMessages) }
        val newestIncomingId = latest.lastOrNull { it.senderId != userId }?.id
        if (profile?.readReceiptsEnabled != false && newestIncomingId != null && newestIncomingId != lastMarkedIncomingMessageId) {
            runCatching { repository.markRead(item.conversation.id, userId) }
            lastMarkedIncomingMessageId = newestIncomingId
        }
        val refreshedReadIds = runCatching {
            repository.getReadMessageIds(latest.filter { it.senderId == userId }.map { it.id })
        }.getOrDefault(emptySet())
        if (refreshedReadIds != readIds) readIds = refreshedReadIds
        if (shouldFollow && latest.isNotEmpty()) autoScrollToLatest = true
        } finally {
            refreshMutex.unlock()
        }
    }

    LaunchedEffect(messages.size, autoScrollToLatest) {
        if (autoScrollToLatest && messages.isNotEmpty() && initialMessageId == null) {
            val dateSeparators = messages.indices.count { index ->
                index == 0 || messengerDateKey(messages[index - 1].createdAt) != messengerDateKey(messages[index].createdAt)
            }
            val lastItemIndex = messages.lastIndex + dateSeparators
            if (!initialScrollCompleted) {
                listState.scrollToItem(lastItemIndex)
                initialScrollCompleted = true
            } else {
                listState.animateScrollToItem(lastItemIndex)
            }
            autoScrollToLatest = false
        }
    }

    LaunchedEffect(item.conversation.id) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { firstVisible ->
                if (initialScrollCompleted && firstVisible <= 2 && listState.canScrollForward && messages.isNotEmpty() && hasMoreOlderMessages && !loadingOlderMessages) {
                    val oldest = messages.firstOrNull()?.createdAt ?: return@collect
                    loadingOlderMessages = true
                    val oldFirstVisible = listState.firstVisibleItemIndex
                    val olderResult = runCatching {
                        repository.getOlderMessages(item.conversation.id, userId, oldest, 40)
                    }
                    val older = olderResult.getOrDefault(emptyList())
                    if (olderResult.isSuccess && older.isEmpty()) {
                        hasMoreOlderMessages = false
                    } else if (older.isNotEmpty()) {
                        val combined = (older + messages).distinctBy { it.id }.sortedBy { it.createdAt }
                        messages = combined
                        runCatching { repository.saveCachedMessages(userId, item.conversation.id, combined) }
                        val insertedSeparators = older.indices.count { index ->
                            index == 0 || messengerDateKey(older[index - 1].createdAt) != messengerDateKey(older[index].createdAt)
                        }
                        listState.scrollToItem((oldFirstVisible + older.size + insertedSeparators).coerceAtMost(listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                    }
                    loadingOlderMessages = false
                }
            }
    }

    var didJumpToSearchResult by remember(item.conversation.id, initialMessageId) { mutableStateOf(false) }
    LaunchedEffect(initialMessageId, messages) {
        val targetIndex = initialMessageId?.let { id -> messages.indexOfFirst { it.id == id } } ?: -1
        if (!didJumpToSearchResult && targetIndex >= 0) {
            val separatorCount = (0..targetIndex).count { index ->
                index == 0 || messengerDateKey(messages[index - 1].createdAt) != messengerDateKey(messages[index].createdAt)
            }
            listState.animateScrollToItem(targetIndex + separatorCount)
            didJumpToSearchResult = true
        }
    }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                repository.uploadAttachment(context, uri, item.conversation.id, userId, messageTtlSeconds.takeIf { it > 0L })
            }.onFailure {
                onError(it.message ?: "ارسال فایل ناموفق بود.")
            }.onSuccess { sentMessage ->
                val updatedMessages = (messages.filterNot { it.id == sentMessage.id } + sentMessage).takeLast(200)
                messages = updatedMessages
                autoScrollToLatest = true
                AMZBackgroundScope.scope.launch {
                    runCatching { repository.saveCachedMessages(userId, item.conversation.id, updatedMessages) }
                    runCatching { repository.notifyMessage(sentMessage.id, auth.accessToken()) }
                }
            }
        }
    }


    LaunchedEffect(directPeerId) {
        if (directPeerId != null) {
            peerProfile = runCatching { repository.getProfile(directPeerId) }.getOrNull()
            while (isActive) { delay(30_000); peerProfile = runCatching { repository.getProfile(directPeerId) }.getOrNull() ?: peerProfile }
        } else peerProfile = null
    }

    LaunchedEffect(messageText, item.conversation.id) {
        delay(300)
        draftPreferences.edit().putString(draftKey, messageText).apply()
    }

    LaunchedEffect(messageText) {
        if (messageText.isBlank()) runCatching { updateTypingPresence(false) }
        else { delay(450); runCatching { updateTypingPresence(true) }; delay(1_800); if (messageText.isNotBlank()) runCatching { updateTypingPresence(false) } }
    }

    LaunchedEffect(item.conversation.id) {
        val cachedMessages = runCatching {
            repository.getCachedMessages(item.conversation.id, userId)
        }.getOrDefault(emptyList())
        if (cachedMessages.isNotEmpty()) {
            messages = cachedMessages
            autoScrollToLatest = true
        }
        refresh()
        val channel = SupabaseProvider.client.channel("amz:chat:" + item.conversation.id) { isPrivate = true }
        auth.accessToken()?.let { channel.updateAuth(it) }
        val events = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, item.conversation.id)
        }
        val presenceEvents = channel.presenceChangeFlow()
        val messageJob = launch(start = CoroutineStart.UNDISPATCHED) { events.collectLatest { delay(120); refresh() } }
        val presenceJob = launch(start = CoroutineStart.UNDISPATCHED) {
            presenceEvents.collect { action ->
                val joins = runCatching { action.decodeJoinsAs<ChatPresence>() }.getOrDefault(emptyList())
                val leaves = runCatching { action.decodeLeavesAs<ChatPresence>() }.getOrDefault(emptyList())
                presenceByUser = (presenceByUser - leaves.map { it.userId }.toSet()) + joins.associateBy { it.userId }
            }
        }
        val mayShareTyping = profile?.typingVisibility == "everyone" || (profile?.typingVisibility == "contacts" && item.conversation.conversationType == "direct")
        try {
            channel.subscribe(blockUntilSubscribed = true)
            channel.track(ChatPresence(userId = userId, displayName = profile?.displayName ?: "کاربر", typing = false))
            updateTypingPresence = { typing -> channel.track(ChatPresence(userId = userId, displayName = profile?.displayName ?: "کاربر", typing = typing && mayShareTyping)) }
            // Realtime events drive normal updates; a slower fallback refresh handles missed events.
            while (isActive) { delay(30_000); refresh() }
        } finally {
            updateTypingPresence = {}
            runCatching { channel.untrack() }
            messageJob.cancel(); presenceJob.cancel(); channel.unsubscribe()
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceRecorder?.cancel() }
    }

    if (editingMessage != null) {
        EditMessageDialog(
            message = editingMessage!!,
            onDismiss = { editingMessage = null },
            onSave = { updated ->
                scope.launch {
                    runCatching { repository.editMessage(updated.id, updated.body) }
                        .onFailure { onError(it.message ?: "ویرایش پیام انجام نشد.") }
                    refresh()
                    editingMessage = null
                }
            }
        )
    }

    val actionTarget = selectedMessage
    if (actionTarget != null) {
        MessageActionsDialog(
            message = actionTarget,
            userId = userId,
            canPin = item.myRole == "owner" || item.myRole == "admin" || item.conversation.conversationType == "direct",
            onDismiss = { selectedMessage = null },
            onReply = { replyTo = it; selectedMessage = null },
            onEdit = { editingMessage = it; selectedMessage = null },
            onHistory = { message ->
                selectedMessage = null
                historyMessage = message
                historyLoading = true
                scope.launch {
                    historyRows = runCatching { repository.getMessageEditHistory(message.id) }.getOrDefault(emptyList())
                    historyLoading = false
                }
            },
            onSelect = { message ->
                selectedMessage = null
                selectedMessageIds = setOf(message.id)
            },
            onForward = { forwardingMessage = it; selectedMessage = null },
            onSave = {
                scope.launch {
                    runCatching { repository.saveMessage(userId, it.id) }
                        .onFailure { e -> onError(e.message ?: "ذخیره پیام ناموفق بود.") }
                }
                selectedMessage = null
            },
            onDeleteMe = {
                scope.launch {
                    runCatching { repository.deleteMessageForMe(it.id) }
                        .onFailure { e -> onError(e.message ?: "حذف پیام ناموفق بود.") }
                    refresh()
                }
                selectedMessage = null
            },
            onDeleteAll = {
                scope.launch {
                    runCatching { repository.deleteMessageForEveryone(it.id) }
                        .onFailure { e -> onError(e.message ?: "حذف پیام ناموفق بود.") }
                    refresh()
                }
                selectedMessage = null
            },
            onPin = {
                scope.launch {
                    runCatching { repository.pinMessage(it.id, !it.isPinned) }
                        .onFailure { e -> onError(e.message ?: "سنجاق پیام ناموفق بود.") }
                    refresh()
                }
                selectedMessage = null
            },
            onReact = { emoji ->
                scope.launch {
                    runCatching { repository.toggleReaction(actionTarget.id, userId, emoji) }
                        .onFailure { e -> onError(e.message ?: "ثبت واکنش ناموفق بود.") }
                    val updated = runCatching { repository.getReactions(actionTarget.id, userId) }.getOrDefault(emptyList())
                    reactions = reactions + (actionTarget.id to updated)
                }
                selectedMessage = null
            },
            onReport = {
                scope.launch { runCatching { repository.reportUser(userId, it.senderId, it.id, "گزارش پیام") } }
                selectedMessage = null
                onError("گزارش پیام ثبت شد.")
            }
        )
    }

    if (showCreatePollDialog) {
        CreatePollDialog(
            onDismiss = { showCreatePollDialog = false },
            onCreate = { question, options, allowMultiple ->
                scope.launch {
                    busy = true
                    runCatching {
                        repository.createMessagePoll(item.conversation.id, question, options, allowMultiple)
                    }.onSuccess { pollMessageId ->
                        showCreatePollDialog = false
                        AMZBackgroundScope.scope.launch {
                            runCatching { repository.notifyMessage(pollMessageId, auth.accessToken()) }
                        }
                        refresh()
                        onChanged()
                    }.onFailure { onError(it.message ?: "ساخت نظرسنجی ناموفق بود.") }
                    busy = false
                }
            }
        )
    }

    if (historyMessage != null) {
        AlertDialog(
            onDismissRequest = { historyMessage = null },
            title = { Text("تاریخچهٔ ویرایش پیام") },
            text = {
                when {
                    historyLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("در حال دریافت تاریخچه...")
                    }
                    historyRows.isEmpty() -> Text("سابقه‌ای برای این پیام ثبت نشده است.")
                    else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(historyRows, key = { it.editedAt + it.oldBody }) { entry ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                Text(messengerTime(entry.editedAt), color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                                Text("متن قبلی", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                Text(entry.oldBody, fontSize = 12.sp)
                                Text("متن جدید", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                                Text(entry.newBody, fontSize = 12.sp)
                                HorizontalDivider(Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyMessage = null }) { Text("بستن") } }
        )
    }

    if (showPeerProfile) {
        if (peerProfile != null) {
            val person = peerProfile!!
            val canShowPhoto = person.profilePhotoVisibility == "everyone" || (person.profilePhotoVisibility == "contacts" && directPeerId != null)
            val canShowLastSeen = person.lastSeenVisibility == "everyone" || (person.lastSeenVisibility == "contacts" && directPeerId != null)
            MessengerPeerProfileDialog(profile = person, showPhoto = canShowPhoto, lastSeen = if (canShowLastSeen) messengerLastSeen(person.lastSeenAt) else "مخفی‌شده",
                onCopyUsername = { clipboard.setText(AnnotatedString("@" + person.username)); onError("نام کاربری کپی شد.") },
                onCopyId = { clipboard.setText(AnnotatedString(person.id)); onError("شناسهٔ کاربر کپی شد.") },
                onDismiss = { showPeerProfile = false })
        } else AlertDialog(onDismissRequest = { showPeerProfile = false }, title = { Text("پروفایل مخاطب") },
            text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Text("در حال دریافت پروفایل...") } },
            confirmButton = { TextButton(onClick = { showPeerProfile = false }) { Text("بستن") } })
    }
    if (showMembers) {
        ConversationMembersDialog(item, repository, userId, { showMembers = false }, onError, onChanged)
    }

    if (confirmBulkDeleteForEveryone) {
        AlertDialog(
            onDismissRequest = { confirmBulkDeleteForEveryone = false },
            title = { Text("حذف انتخاب‌شده‌ها برای همه؟") },
            text = { Text("پیام‌های انتخاب‌شده از گفتگوی همه اعضا حذف می‌شوند. سرور فقط پیام‌هایی را حذف می‌کند که مجوز حذف آن‌ها را داری.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmBulkDeleteForEveryone = false
                    val ids = selectedMessageIds.toList()
                    scope.launch {
                        var failures = 0
                        ids.forEach { id ->
                            runCatching { repository.deleteMessageForEveryone(id) }.onFailure { failures++ }
                        }
                        selectedMessageIds = emptySet()
                        refresh()
                        if (failures == 0) onError("پیام‌های انتخاب‌شده برای همه حذف شدند.")
                        else onError("برخی پیام‌ها به‌دلیل نداشتن مجوز حذف نشدند.")
                    }
                }) { Text("حذف برای همه", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDeleteForEveryone = false }) { Text("انصراف") } }
        )
    }

    if (confirmDeleteDirectChat) {
        AlertDialog(
            onDismissRequest = { confirmDeleteDirectChat = false },
            title = { Text("حذف گفتگو برای هر دو طرف؟") },
            text = { Text("تمام پیام‌ها و فایل‌های این گفتگوی خصوصی برای هر دو طرف حذف می‌شوند. این کار قابل بازگشت نیست.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteDirectChat = false
                    scope.launch {
                        runCatching { repository.deleteDirectChatForEveryone(item.conversation.id) }
                            .onSuccess { onBack() }
                            .onFailure { onError(it.message ?: "حذف گفتگو برای هر دو طرف ناموفق بود.") }
                    }
                }) { Text("حذف برای هر دو طرف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteDirectChat = false }) { Text("انصراف") } }
        )
    }

    if (showConversationSettings) {
        ConversationSettingsDialog(
            item = item,
            canEdit = if (item.conversation.conversationType == "channel") item.conversation.createdBy == userId && item.myRole == "owner" else item.myRole == "owner" || (item.myRole == "admin" && item.adminPermissions["manage_info"]?.toString() == "true"),
            onDismiss = { showConversationSettings = false },
            onSave = { title, description, slowMode, isPublic ->
                scope.launch {
                    runCatching {
                        repository.updateConversationMetadata(item.conversation.id, title, description, slowMode)
                        if (item.conversation.conversationType == "group" && isPublic != item.conversation.isPublic) {
                            repository.setGroupVisibility(item.conversation.id, isPublic)
                        }
                    }.onSuccess {
                        showConversationSettings = false
                        onChanged()
                        onError("تنظیمات گفتگو ذخیره شد.")
                    }.onFailure { onError(it.message ?: "ذخیره تنظیمات گفتگو ناموفق بود.") }
                }
            }
        )
    }

    if (showPinned) {
        val pinned = messages.filter { it.isPinned }
        AlertDialog(
            onDismissRequest = { showPinned = false },
            title = { Text("پیام‌های سنجاق‌شده") },
            text = {
                if (pinned.isEmpty()) Text("پیام سنجاق‌شده‌ای وجود ندارد.")
                else LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(pinned, key = { it.id }) { msg ->
                        Text(msg.body, Modifier.fillMaxWidth().clickable { showPinned = false }.padding(9.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPinned = false }) { Text("بستن") } }
        )
    }

    if (showSearch) {
        MessageSearchDialog(
            query = searchText,
            results = searchResults,
            onQuery = { searchText = it },
            onSearch = {
                scope.launch {
                    searchResults = runCatching { repository.searchMessages(item.conversation.id, searchText) }.getOrDefault(emptyList())
                }
            },
            onDismiss = { showSearch = false }
        )
    }

    if (forwardingMessage != null) {
        ForwardMessageDialog(
            message = forwardingMessage!!,
            chats = allConversations,
            repo = repository,
            userId = userId,
            accessToken = auth.accessToken(),
            onDismiss = { forwardingMessage = null },
            onDone = {
                forwardingMessage = null
                scope.launch { refresh() }
                onError("پیام فوروارد شد.")
            },
            onError = onError
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (selectedMessageIds.isNotEmpty()) {
                        Text("${selectedMessageIds.size} پیام انتخاب‌شده", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    } else {
                        val canShowPeerPhoto = peerProfile?.let { it.profilePhotoVisibility == "everyone" || (it.profilePhotoVisibility == "contacts" && directPeerId != null) } ?: false
                        val canShowPeerLastSeen = peerProfile?.let { it.lastSeenVisibility == "everyone" || (it.lastSeenVisibility == "contacts" && directPeerId != null) } ?: false
                        val peerTyping = directPeerId != null && presenceByUser[directPeerId]?.typing == true
                        val peerOnline = directPeerId != null && (presenceByUser.containsKey(directPeerId) || messengerIsRecentlyOnline(peerProfile?.lastSeenAt))
                        Row(Modifier.clickable(enabled = directPeerId != null) { showPeerProfile = true }, verticalAlignment = Alignment.CenterVertically) {
                            MessengerAvatar(if (canShowPeerPhoto) item.avatarUrl else null, item.title, 38)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                                Text(when {
                                    item.conversation.conversationType == "channel" -> "کانال عمومی"
                                    peerTyping -> "در حال نوشتن..."
                                    peerOnline && canShowPeerLastSeen -> "آنلاین"
                                    canShowPeerLastSeen -> messengerLastSeen(peerProfile?.lastSeenAt)
                                    directPeerId != null -> "آخرین بازدید مخفی است"
                                    else -> item.subtitle
                                }, fontSize = 10.sp, color = if (peerTyping) Color(0xFF4CAF83) else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedMessageIds.isNotEmpty()) selectedMessageIds = emptySet() else onBack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") }
                },
                actions = {
                    if (selectedMessageIds.isNotEmpty()) {
                        IconButton(onClick = {
                            val copied = messages.filter { it.id in selectedMessageIds }.joinToString("\n") { it.body }
                            clipboard.setText(AnnotatedString(copied))
                            selectedMessageIds = emptySet()
                            onError("متن پیام‌های انتخاب‌شده کپی شد.")
                        }) { Icon(Icons.Filled.ContentCopy, "کپی پیام‌ها") }
                        IconButton(onClick = {
                            val ids = selectedMessageIds.toList()
                            scope.launch {
                                var failures = 0
                                ids.forEach { id ->
                                    runCatching { repository.deleteMessageForMe(id) }.onFailure { failures++ }
                                }
                                selectedMessageIds = emptySet()
                                refresh()
                                if (failures == 0) onError("پیام‌های انتخاب‌شده برای شما حذف شدند.")
                                else onError("حذف بعضی پیام‌ها ناموفق بود.")
                            }
                        }) { Icon(Icons.Filled.DeleteOutline, "حذف برای من", tint = MaterialTheme.colorScheme.error) }
                        IconButton(onClick = { confirmBulkDeleteForEveryone = true }) {
                            Icon(Icons.Filled.DeleteForever, "حذف دوطرفه", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(onClick = { selectedMessageIds = emptySet() }) { Icon(Icons.Filled.Close, "لغو انتخاب") }
                    } else {
                    IconButton(onClick = { showPinned = true }) { Icon(Icons.Filled.PushPin, "پیام‌های سنجاق‌شده") }
                    if (item.conversation.conversationType == "group") IconButton(onClick = { showMembers = true }) { Icon(Icons.Filled.Group, "اعضای گروه") }
                    IconButton(onClick = { showSearch = true }) { Icon(Icons.Filled.Search, "جستجو") }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "بیشتر") }
                        DropdownMenu(menu, { menu = false }) {
                            if (item.conversation.conversationType != "direct") DropdownMenuItem(
                                text = { Text("ساخت لینک دعوت") },
                                leadingIcon = { Icon(Icons.Filled.Link, null) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.createInvite(item.conversation.id) }
                                            .onSuccess { clipboard.setText(AnnotatedString("https://amz.chat/join/" + it)); onError("لینک دعوت کپی شد.") }
                                            .onFailure { onError(it.message ?: "ساخت لینک دعوت ناموفق بود.") }
                                    }
                                }
                            )
                            val canManageConversation = if (item.conversation.conversationType == "channel") {
                                item.conversation.createdBy == userId && item.myRole == "owner"
                            } else {
                                item.myRole == "owner" ||
                                    (item.myRole == "admin" && item.adminPermissions["manage_info"]?.toString() == "true")
                            }
                            if (item.conversation.conversationType != "direct" && canManageConversation) {
                                DropdownMenuItem(
                                    text = { Text(if (item.conversation.conversationType == "channel") "مدیریت کانال" else "مدیریت گروه") },
                                    leadingIcon = { Icon(Icons.Filled.Settings, null) },
                                    onClick = {
                                        menu = false
                                        showConversationSettings = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (item.muted) "فعال‌کردن اعلان‌ها" else "بی‌صداکردن گفتگو") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsOff, null) },
                                onClick = {
                                    menu = false
                                    scope.launch { runCatching { repository.setConversationPreference(item.conversation.id, userId, muted = !item.muted) }; onChanged() }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("بایگانی گفتگو") },
                                leadingIcon = { Icon(Icons.Filled.Archive, null) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.setConversationPreference(item.conversation.id, userId, archived = true) }
                                        onChanged()
                                        onBack()
                                    }
                                }
                            )
                            if (item.peerId != null) DropdownMenuItem(
                                text = { Text("مسدودکردن کاربر") },
                                leadingIcon = { Icon(Icons.Filled.Block, null) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.blockUser(userId, item.peerId) }
                                            .onFailure { onError(it.message ?: "مسدودسازی ناموفق بود.") }
                                        onBack()
                                    }
                                }
                            )
                            if (item.conversation.conversationType == "direct") DropdownMenuItem(
                                text = { Text("حذف گفتگو برای هر دو طرف", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menu = false
                                    confirmDeleteDirectChat = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ترک گفتگو") },
                                leadingIcon = { Icon(Icons.Filled.ExitToApp, null) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.leaveConversation(item.conversation.id, userId) }
                                            .onFailure { onError(it.message ?: "ترک گفتگو ناموفق بود.") }
                                        onBack()
                                    }
                                }
                            )
                        }
                    }
                    }
                }
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).imePadding().padding(horizontal = 7.dp, vertical = 6.dp)) {
                if (item.conversation.conversationType == "channel" && item.conversation.createdBy != userId) {
                    Text(
                        "فقط سازندهٔ کانال می‌تواند پیام منتشر کند.",
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                } else {
                if (replyTo != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text("پاسخ به پیام", color = Color(0xFF6ABBEF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(replyTo?.body.orEmpty(), maxLines = 1, fontSize = 12.sp)
                        }
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Filled.Close, "لغو پاسخ") }
                    }
                    Spacer(Modifier.height(5.dp))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showCreatePollDialog = true }, enabled = !busy) {
                        Icon(Icons.Filled.Poll, null)
                        Spacer(Modifier.width(4.dp))
                        Text("نظرسنجی")
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { ttlMenuExpanded = true }) {
                            Icon(
                                Icons.Filled.Timer,
                                "زمان حذف خودکار",
                                tint = if (messageTtlSeconds > 0L) Color(0xFF6ABBEF) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(expanded = ttlMenuExpanded, onDismissRequest = { ttlMenuExpanded = false }) {
                            listOf(
                                0L to "بدون زمان",
                                60L to "۱ دقیقه",
                                3600L to "۱ ساعت",
                                86400L to "۱ روز",
                                604800L to "۷ روز"
                            ).forEach { (seconds, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        messageTtlSeconds = seconds
                                        ttlMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (messageTtlSeconds > 0L) {
                    Text(
                        "حذف خودکار پیام‌های جدید: " + when (messageTtlSeconds) {
                            60L -> "۱ دقیقه"
                            3600L -> "۱ ساعت"
                            86400L -> "۱ روز"
                            604800L -> "۷ روز"
                            else -> "$messageTtlSeconds ثانیه"
                        },
                        modifier = Modifier.padding(start = 9.dp, bottom = 4.dp),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (emojiVisible) {
                            emojiVisible = false
                            messageFocusRequester.requestFocus()
                            keyboardController?.show()
                        } else {
                            emojiVisible = true
                            keyboardController?.hide()
                        }
                    }) { Icon(Icons.Filled.Mood, "ایموجی", tint = Color(0xFF6ABBEF)) }
                    IconButton(onClick = { attachmentPicker.launch("*/*") }) { Icon(Icons.Filled.AttachFile, "پیوست") }
                    IconButton(onClick = { attachmentPicker.launch("image/*") }) { Icon(Icons.Filled.Image, "تصویر") }
                    OutlinedTextField(
                        value = messageFieldValue,
                        onValueChange = { messageFieldValue = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(messageFocusRequester)
                            .onFocusChanged { if (it.isFocused) emojiVisible = false },
                        placeholder = { Text("پیام...", fontSize = 14.sp) },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            textAlign = TextAlign.Start,
                            textDirection = TextDirection.ContentOrRtl
                        ),
                        visualTransformation = RtlEmojiVisualTransformation
                    )
                    if (messageText.isNotBlank()) {
                        IconButton(
                            enabled = !busy,
                            onClick = {
                                val text = messageText
                                messageFieldValue = TextFieldValue("")
                                busy = true
                                scope.launch {
                                    val sent = runCatching {
                                        repository.sendText(
                                            item.conversation.id,
                                            userId,
                                            text,
                                            replyTo?.id,
                                            ttlSeconds = messageTtlSeconds.takeIf { it > 0L }
                                        )
                                    }
                                    sent.onFailure {
                                        onError(it.message ?: "ارسال پیام ناموفق بود.")
                                        messageFieldValue = TextFieldValue(text, selection = TextRange(text.length))
                                    }
                                    sent.onSuccess { sentMessage ->
                                        val updatedMessages = (messages.filterNot { it.id == sentMessage.id } + sentMessage).takeLast(200)
                                        messages = updatedMessages
                                        autoScrollToLatest = true
                                        AMZBackgroundScope.scope.launch {
                                            runCatching { repository.saveCachedMessages(userId, item.conversation.id, updatedMessages) }
                                            runCatching { repository.notifyMessage(sentMessage.id, auth.accessToken()) }
                                        }
                                    }
                                    if (sent.isSuccess) {
                                        replyTo = null
                                        draftPreferences.edit().remove(draftKey).apply()
                                    }
                                    busy = false
                                }
                            }
                        ) { Icon(Icons.AutoMirrored.Filled.Send, "ارسال", tint = Color(0xFF6ABBEF)) }
                    } else {
                        IconButton(onClick = {
                            if (!recording) {
                                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                    audioPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                } else {
                                    startVoiceRecording(context, onError) { voiceRecorder = it; recording = true }
                                }
                            } else {
                                val file = voiceRecorder?.stop()
                                voiceRecorder = null
                                recording = false
                                if (file != null) scope.launch {
                                    runCatching {
                                        repository.uploadVoiceFile(file, item.conversation.id, userId, messageTtlSeconds.takeIf { it > 0L })
                                    }.onFailure {
                                        onError(it.message ?: "ارسال پیام صوتی ناموفق بود.")
                                    }.onSuccess { sentMessage ->
                                        val updatedMessages = (messages.filterNot { it.id == sentMessage.id } + sentMessage).takeLast(200)
                                        messages = updatedMessages
                                        autoScrollToLatest = true
                                        AMZBackgroundScope.scope.launch {
                                            runCatching { repository.saveCachedMessages(userId, item.conversation.id, updatedMessages) }
                                            runCatching { repository.notifyMessage(sentMessage.id, auth.accessToken()) }
                                        }
                                    }
                                    file.delete()
                                }
                            }
                        }) {
                            Icon(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, "ضبط پیام صوتی", tint = if (recording) MaterialTheme.colorScheme.error else Color(0xFF6ABBEF))
                        }
                    }
                }
                if (emojiVisible) {
                    MessengerEmojiPicker({ emoji ->
                        val current = messageFieldValue
                        val start = current.selection.min.coerceIn(0, current.text.length)
                        val end = current.selection.max.coerceIn(start, current.text.length)
                        val updated = current.text.replaceRange(start, end, emoji)
                        val cursor = start + emoji.length
                        messageFieldValue = TextFieldValue(updated, selection = TextRange(cursor))
                    }, { emojiVisible = false })
                }
                if (recording) Text("در حال ضبط پیام صوتی؛ برای پایان و ارسال دوباره لمس کن.", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                }
            }
        }
    ) { padding ->
        if (messages.isEmpty()) Box(Modifier.fillMaxSize().padding(padding)) { MessengerEmpty("گفتگو شروع نشده", "اولین پیام را بفرست.") }
        else LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp), contentPadding = PaddingValues(vertical = 9.dp)) {
            itemsIndexed(messages, key = { _, message -> message.id }, contentType = { _, message -> message.messageType }) { index, message ->
                if (index == 0 || messengerDateKey(messages[index - 1].createdAt) != messengerDateKey(message.createdAt)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.Center) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp)) {
                            Text(messengerDateLabel(message.createdAt), modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                MessengerMessageBubble(
                    message = message,
                    userId = userId,
                    repository = repository,
                    reactions = reactions,
                    read = message.id in readIds,
                    pollState = pollStates[message.id],
                    selected = message.id in selectedMessageIds,
                    onClick = { if (selectedMessageIds.isNotEmpty()) toggleMessageSelection(message.id) },
                    onLongClick = {
                        if (selectedMessageIds.isNotEmpty()) toggleMessageSelection(message.id)
                        else selectedMessage = message
                    },
                    onPollVote = { optionId ->
                        scope.launch {
                            runCatching { repository.voteInPoll(message.id, optionId, userId) }
                                .onFailure { onError(it.message ?: "ثبت رأی ناموفق بود.") }
                            repository.getPollState(message.id, userId)?.let { updated ->
                                pollStates = pollStates + (message.id to updated)
                            }
                        }
                    },
                    onReaction = { emoji ->
                        scope.launch {
                            runCatching { repository.toggleReaction(message.id, userId, emoji) }
                                .onFailure { onError(it.message ?: "ثبت واکنش ناموفق بود.") }
                            reactions = reactions + (message.id to runCatching { repository.getReactions(message.id, userId) }.getOrDefault(emptyList()))
                        }
                    }
                )
            }
        }
    }
}

private fun startVoiceRecording(
    context: android.content.Context,
    onError: (String) -> Unit,
    onStarted: (VoiceRecorder) -> Unit
) {
    runCatching {
        val recorder = VoiceRecorder(context)
        recorder.start()
        onStarted(recorder)
    }.onFailure { onError(it.message ?: "شروع ضبط صدا ناموفق بود.") }
}

private suspend fun refreshChat(
    repository: ChatRepository,
    conversationId: String,
    userId: String,
    onMessages: (List<ChatMessage>) -> Unit,
    onRead: (Set<String>) -> Unit
) {
    val latest = runCatching { repository.getMessages(conversationId, userId) }.getOrDefault(emptyList())
    onMessages(latest)
    runCatching { repository.markRead(conversationId, userId) }
    onRead(runCatching { repository.getReadMessageIds(latest.filter { it.senderId == userId }.map { it.id }) }.getOrDefault(emptySet()))
}

@Composable
private fun EditMessageDialog(message: ChatMessage, onDismiss: () -> Unit, onSave: (ChatMessage) -> Unit) {
    var text by remember(message.id) { mutableStateOf(message.body) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش پیام") },
        text = { OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 2) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(message.copy(body = text)) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun MessageActionsDialog(
    message: ChatMessage,
    userId: String,
    canPin: Boolean,
    onDismiss: () -> Unit,
    onReply: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onHistory: (ChatMessage) -> Unit,
    onSelect: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onSave: (ChatMessage) -> Unit,
    onDeleteMe: (ChatMessage) -> Unit,
    onDeleteAll: (ChatMessage) -> Unit,
    onPin: (ChatMessage) -> Unit,
    onReact: (String) -> Unit,
    onReport: (ChatMessage) -> Unit
) {
    val mine = message.senderId == userId
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مدیریت پیام") },
        text = {
            Column {
                Text(message.body, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                HorizontalDivider(Modifier.padding(vertical = 5.dp))
                MessageAction(Icons.AutoMirrored.Filled.Reply, "پاسخ", { onReply(message) })
                MessageAction(Icons.Filled.CheckCircleOutline, "انتخاب برای عملیات گروهی", { onSelect(message) })
                if (message.editedAt != null) MessageAction(Icons.Filled.History, "تاریخچهٔ ویرایش", { onHistory(message) })
                MessageAction(Icons.Filled.Forward, "فوروارد", { onForward(message) })
                MessageAction(Icons.Filled.BookmarkAdd, "ذخیره", { onSave(message) })
                if (canPin) MessageAction(Icons.Filled.PushPin, if (message.isPinned) "برداشتن سنجاق" else "سنجاق‌کردن", { onPin(message) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("👍", "❤️", "😂", "🔥", "👏", "😮").forEach { emoji -> TextButton(onClick = { onReact(emoji) }) { Text(emoji, fontSize = 18.sp) } }
                }
                if (mine) {
                    MessageAction(Icons.Filled.Edit, "ویرایش", { onEdit(message) })
                    MessageAction(Icons.Filled.DeleteOutline, "حذف برای من", { onDeleteMe(message) })
                    MessageAction(Icons.Filled.DeleteForever, "حذف برای همه", { onDeleteAll(message) }, MaterialTheme.colorScheme.error)
                } else {
                    MessageAction(Icons.Filled.Flag, "گزارش پیام", { onReport(message) }, MaterialTheme.colorScheme.error)
                    MessageAction(Icons.Filled.DeleteOutline, "حذف برای من", { onDeleteMe(message) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun MessageAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurface) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(8.dp))
        Text(label, color = tint, modifier = Modifier.weight(1f))
    }
}

private fun messengerPlaybackTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return "${totalSeconds / 60L}:${(totalSeconds % 60L).toString().padStart(2, '0')}"
}

@Composable
private fun MessengerInlineAudioPlayer(url: String, sizeLabel: String) {
    val context = LocalContext.current
    val player = remember(url) { ExoPlayer.Builder(context).build() }
    var isPlaying by remember(player) { mutableStateOf(false) }
    var position by remember(player) { mutableStateOf(0L) }
    var duration by remember(player) { mutableStateOf(0L) }
    var playbackError by remember(player) { mutableStateOf(false) }
    var isSeeking by remember(player) { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                    duration = player.duration.takeIf { it > 0L } ?: 0L
                    if (state == Player.STATE_ENDED) position = duration
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                isPlaying = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying, isSeeking) {
        while (isPlaying && !isSeeking) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it > 0L } ?: duration
            delay(250)
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            enabled = !playbackError,
            onClick = {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    if (player.mediaItemCount == 0) {
                        player.setMediaItem(MediaItem.fromUri(url))
                        player.prepare()
                    }
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    player.play()
                }
            }
        ) {
            Icon(
                if (isPlaying) Icons.Filled.PauseCircleFilled else Icons.Filled.PlayCircleFilled,
                contentDescription = if (isPlaying) "مکث پیام صوتی" else "پخش پیام صوتی",
                tint = if (playbackError) MaterialTheme.colorScheme.error else Color(0xFF6ABBEF),
                modifier = Modifier.size(34.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(if (playbackError) "پخش این فایل ممکن نیست" else "پیام صوتی", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            if (duration > 0L) {
                Slider(
                    value = position.coerceIn(0L, duration).toFloat() / duration.toFloat(),
                    onValueChange = {
                        isSeeking = true
                        position = (it * duration).toLong()
                    },
                    onValueChangeFinished = {
                        player.seekTo(position.coerceIn(0L, duration))
                        isSeeking = false
                    },
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            } else {
                Text(sizeLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (duration > 0L) "${messengerPlaybackTime(position)} / ${messengerPlaybackTime(duration)}" else sizeLabel,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(Icons.Filled.GraphicEq, null, tint = Color(0xFF6ABBEF))
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MessengerInlineVideoPlayer(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(url) { ExoPlayer.Builder(context).build() }
    DisposableEffect(player) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        onDispose { player.release() }
    }
    Column(Modifier.fillMaxWidth()) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = true
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp))
        )
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
            Icon(Icons.Filled.Close, null)
            Spacer(Modifier.width(4.dp))
            Text("بستن ویدئو")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessengerMessageBubble(
    message: ChatMessage,
    userId: String,
    repository: ChatRepository,
    reactions: Map<String, List<ReactionSummary>>,
    read: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    pollState: PollUiState?,
    onPollVote: (String) -> Unit,
    onReaction: (String) -> Unit
) {
    val mine = message.senderId == userId
    val layoutDirection = LocalLayoutDirection.current
    val context = LocalContext.current
    var url by remember(message.attachmentPath) { mutableStateOf<String?>(null) }
    var showInlineVideo by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(message.attachmentPath) {
        if (message.attachmentPath != null) url = runCatching { repository.getAttachmentUrl(message.attachmentPath) }.getOrNull()
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) { if (layoutDirection == LayoutDirection.Rtl) Alignment.Start else Alignment.End } else { if (layoutDirection == LayoutDirection.Rtl) Alignment.End else Alignment.Start }) {
        Surface(
            modifier = Modifier.padding(vertical = 3.dp).widthIn(max = 320.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = if (mine) RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 17.dp, bottomStart = 4.dp)
                else RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 4.dp, bottomStart = 17.dp),
            color = if (selected) Color(0xFF355F83) else if (mine) Color(0xFF2B5278) else MaterialTheme.colorScheme.surfaceVariant,
            shadowElevation = if (selected) 4.dp else 1.dp
        ) {
            Column(Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                if (message.forwardedFrom != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Forward, null, tint = Color(0xFF6ABBEF), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("فوروارد شده", color = Color(0xFF6ABBEF), fontSize = 10.sp)
                }
                if (message.deletedAt != null) {
                    Text("این پیام حذف شد", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else when (message.messageType) {
                    "poll" -> {
                        if (pollState == null) {
                            Text("در حال دریافت نظرسنجی...", fontSize = 12.sp)
                        } else {
                            MessengerPollCard(
                                question = message.body,
                                state = pollState,
                                onVote = onPollVote
                            )
                        }
                    }
                    "image" -> {
                        if (url != null) AsyncImage(
                            model = url, contentDescription = "تصویر پیام",
                            modifier = Modifier.widthIn(max = 250.dp).heightIn(max = 260.dp).clip(RoundedCornerShape(10.dp)).clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                            }
                        ) else CircularProgressIndicator(Modifier.size(22.dp))
                        if (message.body != "تصویر") Text(message.body, Modifier.padding(top = 5.dp))
                    }
                    "video" -> Column(Modifier.fillMaxWidth()) {
                        if (showInlineVideo && url != null) {
                            MessengerInlineVideoPlayer(url!!, onClose = { showInlineVideo = false })
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = url != null,
                                    onClick = { showInlineVideo = true }
                                ) {
                                    Icon(Icons.Filled.PlayCircleFilled, "پخش ویدئو", tint = Color(0xFF6ABBEF), modifier = Modifier.size(32.dp))
                                }
                                Column {
                                    Text(message.attachmentName ?: "ویدئو", fontWeight = FontWeight.SemiBold)
                                    Text(if (url == null) "در حال آماده‌سازی..." else "پخش داخل گفتگو", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    "voice" -> {
                        if (url != null) {
                            MessengerInlineAudioPlayer(
                                url = url!!,
                                sizeLabel = message.attachmentSize?.let {
                                    (it / 1024).coerceAtLeast(1).toString().plus(" KB")
                                } ?: "صوت"
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp))
                                Spacer(Modifier.width(9.dp))
                                Text("در حال آماده‌سازی پیام صوتی...", fontSize = 11.sp)
                            }
                        }
                    }
                    "file" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.InsertDriveFile, null, tint = Color(0xFF6ABBEF), modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            Text(message.attachmentName ?: message.body, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text(message.attachmentSize?.let { (it / 1024).coerceAtLeast(1).toString().plus(" KB") } ?: "فایل", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { url?.let { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it))) } } }) { Icon(Icons.Filled.Download, "بازکردن فایل") }
                    }
                    else -> Text(rtlEmojiDisplayText(if (message.deletedAt != null) "این پیام حذف شد" else message.body), fontSize = 14.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (message.editedAt != null) Text("ویرایش‌شده ", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (message.expiresAt != null) Text("زمان‌دار ", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary)
                    Text(messengerTime(message.createdAt), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mine) {
                        Spacer(Modifier.width(3.dp))
                        Icon(Icons.Filled.DoneAll, null, tint = if (read) Color(0xFF6ABBEF) else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        val chips = reactions[message.id].orEmpty()
        if (chips.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            items(chips, key = { it.emoji }) { reaction ->
                AssistChip(
                    onClick = { onReaction(reaction.emoji) },
                    label = { Text(reaction.emoji + " " + reaction.count, fontSize = 10.sp) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = if (reaction.mine) Color(0xFF6ABBEF).copy(alpha = .2f) else MaterialTheme.colorScheme.surfaceVariant)
                )
            }
        }
    }
}

@Composable
private fun ConversationMembersDialog(item: ConversationItem, repo: ChatRepository, userId: String, onDismiss: () -> Unit, onError: (String) -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var members by remember { mutableStateOf<List<Pair<Profile, MemberRow>>>(emptyList()) }
    LaunchedEffect(item.conversation.id) { members = runCatching { repo.getMembers(item.conversation.id) }.getOrDefault(emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اعضای گفتگو • " + members.size) },
        text = {
            LazyColumn(Modifier.heightIn(max = 350.dp)) {
                items(members, key = { it.second.userId }) { pair ->
                    val person = pair.first
                    val member = pair.second
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MessengerAvatar(person.avatarUrl, person.displayName, 38)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(person.displayName, fontSize = 13.sp)
                            Text(when (member.role) { "owner" -> "سازنده"; "admin" -> "مدیر"; else -> "@".plus(person.username) }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val canManageThisMember = if (item.conversation.conversationType == "channel") {
                            item.conversation.createdBy == userId && member.role == "member"
                        } else {
                            item.myRole == "owner" || (item.myRole == "admin" && item.adminPermissions["manage_members"]?.toString() == "true")
                        }
                        if (canManageThisMember && person.id != userId && member.role != "owner") {
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "مدیریت عضو") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(text = { Text(if (item.conversation.conversationType == "channel") "حذف از کانال" else "حذف از گروه") }, onClick = {
                                        menu = false
                                        scope.launch {
                                            runCatching { repo.manageMember(item.conversation.id, person.id, "remove") }
                                                .onSuccess { members = repo.getMembers(item.conversation.id); onChanged() }
                                                .onFailure { onError(it.message ?: "حذف عضو ناموفق بود.") }
                                        }
                                    })
                                    if (item.conversation.conversationType != "channel" && item.myRole == "owner") DropdownMenuItem(
                                        text = { Text(if (member.role == "admin") "تنزل به عضو" else "ارتقا به مدیر") },
                                        onClick = {
                                            menu = false
                                            scope.launch {
                                                runCatching {
                                                    if (member.role == "admin") {
                                                        repo.setConversationAdminRole(item.conversation.id, person.id, "member")
                                                    } else {
                                                        repo.setConversationAdminRole(
                                                            item.conversation.id,
                                                            person.id,
                                                            "admin",
                                                            mapOf(
                                                                "manage_members" to true,
                                                                "manage_topics" to true,
                                                                "manage_invites" to true,
                                                                "manage_info" to true,
                                                                "manage_messages" to true,
                                                                "delete_conversation" to false
                                                            )
                                                        )
                                                    }
                                                }
                                                    .onSuccess { members = repo.getMembers(item.conversation.id) }
                                                    .onFailure { onError(it.message ?: "تغییر نقش ناموفق بود.") }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )
}

@Composable
private fun ForwardMessageDialog(message: ChatMessage, chats: List<ConversationItem>, repo: ChatRepository, userId: String, accessToken: String?, onDismiss: () -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فوروارد به...") },
        text = {
            LazyColumn(Modifier.heightIn(max = 350.dp)) {
                items(chats, key = { it.conversation.id }) { item ->
                    Row(Modifier.fillMaxWidth().clickable {
                        scope.launch {
                            runCatching { repo.forwardMessage(message, item.conversation.id, userId) }
                                .onSuccess { forwarded ->
                                    AMZBackgroundScope.scope.launch {
                                        val cached = runCatching { repo.getCachedMessages(item.conversation.id, userId) }.getOrDefault(emptyList())
                                        runCatching {
                                            repo.saveCachedMessages(userId, item.conversation.id, (cached + forwarded).takeLast(200))
                                        }
                                        runCatching { repo.notifyMessage(forwarded.id, accessToken) }
                                    }
                                    onDone()
                                }
                                .onFailure { onError(it.message ?: "فوروارد انجام نشد.") }
                        }
                    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MessengerAvatar(item.avatarUrl, item.title, 36)
                        Spacer(Modifier.width(8.dp))
                        Text(item.title, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun MessageSearchDialog(query: String, results: List<ChatMessage>, onQuery: (String) -> Unit, onSearch: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جستجو در گفتگو") },
        text = {
            Column {
                OutlinedTextField(query, onQuery, modifier = Modifier.fillMaxWidth(), label = { Text("عبارت جستجو") })
                TextButton(onClick = onSearch) { Text("جستجو") }
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(results, key = { it.id }) { msg -> Text(msg.body, Modifier.fillMaxWidth().padding(7.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun MessengerEmojiPicker(onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val emojis = listOf("🙂","😀","😂","🤣","🥰","😍","😘","😎","🤔","😢","😭","😡","👍","👎","❤️","💙","🔥","👏","🙏","🎉","💯","✅","❌","🤝")
    Surface(Modifier.fillMaxWidth().padding(bottom = 5.dp), color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.padding(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ایموجی‌ها", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "بستن") }
            }
            emojis.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { emoji ->
                        Box(Modifier.weight(1f).clip(CircleShape).clickable { onSelect(emoji) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(emoji, fontSize = 23.sp)
                        }
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
@Composable
private fun MessengerPeerProfileDialog(profile: Profile, showPhoto: Boolean, lastSeen: String, onCopyUsername: () -> Unit, onCopyId: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پروفایل مخاطب") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MessengerAvatar(if (showPhoto) profile.avatarUrl else null, profile.displayName, 86)
                Spacer(Modifier.height(10.dp))
                Text(profile.displayName, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("@" + profile.username, color = Color(0xFF6ABBEF), fontSize = 13.sp, modifier = Modifier.clickable(onClick = onCopyUsername))
                    IconButton(onClick = onCopyUsername) { Icon(Icons.Filled.ContentCopy, "کپی نام کاربری", tint = Color(0xFF6ABBEF)) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("شناسه: " + profile.id, modifier = Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onCopyId) { Icon(Icons.Filled.ContentCopy, "کپی شناسه", tint = Color(0xFF6ABBEF)) }
                }
                if (!profile.bio.isNullOrBlank()) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("دربارهٔ من", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
                    Text(profile.bio.orEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(7.dp))
                    Text("آخرین بازدید", fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(lastSeen, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )
}

@Composable
private fun MessengerPollCard(
    question: String,
    state: PollUiState,
    onVote: (String) -> Unit
) {
    val denominator = state.totalVotes.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(question, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(7.dp))
        state.options.forEach { option ->
            val selected = option.id in state.myOptionIds
            val fraction = option.votes.toFloat() / denominator.toFloat()
            Column(
                Modifier.fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .clickable(enabled = !state.isClosed) { onVote(option.id) }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(option.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                    if (selected) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    Text(option.votes.toString(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${state.totalVotes} رأی", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (state.isClosed) Text("بسته شده", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
            else Text(if (state.allowMultiple) "امکان انتخاب چند گزینه" else "یک گزینه", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreate: (String, List<String>, Boolean) -> Unit
) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    var allowMultiple by remember { mutableStateOf(false) }
    val cleaned = options.map { it.trim() }.filter { it.isNotEmpty() }
    val valid = question.trim().length in 3..300 &&
        cleaned.size in 2..10 &&
        cleaned.map { it.lowercase() }.distinct().size == cleaned.size &&
        cleaned.all { it.length <= 100 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت نظرسنجی") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it.take(300) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("پرسش") },
                    minLines = 2
                )
                options.forEachIndexed { index, option ->
                    OutlinedTextField(
                        value = option,
                        onValueChange = { text ->
                            options = options.toMutableList().also { it[index] = text.take(100) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("گزینه ${index + 1}") },
                        trailingIcon = {
                            if (options.size > 2) {
                                IconButton(onClick = {
                                    options = options.toMutableList().also { it.removeAt(index) }
                                }) { Icon(Icons.Filled.Close, "حذف گزینه") }
                            }
                        }
                    )
                }
                if (options.size < 10) {
                    TextButton(onClick = { options = options + "" }) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text("افزودن گزینه")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                    Text("امکان انتخاب چند گزینه", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onCreate(question.trim(), cleaned, allowMultiple) }) { Text("ارسال نظرسنجی") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun ConversationSettingsDialog(
    item: ConversationItem,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, Boolean) -> Unit
) {
    var title by remember(item.conversation.id) { mutableStateOf(item.conversation.title.orEmpty()) }
    var description by remember(item.conversation.id) { mutableStateOf(item.conversation.description.orEmpty()) }
    var slowMode by remember(item.conversation.id) { mutableStateOf(item.conversation.slowModeSeconds.toString()) }
    var isPublic by remember(item.conversation.id) { mutableStateOf(item.conversation.isPublic) }
    val slowModeValue = slowMode.toIntOrNull()?.coerceIn(0, 3600) ?: 0
    val validSlowMode = slowMode.toIntOrNull()?.let { it in 0..3600 } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.conversation.conversationType == "channel") "اطلاعات کانال" else "اطلاعات گروه") },
        text = {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("نام گفتگو") },
                    singleLine = true,
                    readOnly = !canEdit
                )
                Spacer(Modifier.height(9.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("توضیحات") },
                    minLines = 3,
                    readOnly = !canEdit
                )
                Spacer(Modifier.height(10.dp))
                Text("حالت آهسته", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "فاصلهٔ مجاز بین دو پیام متوالی هر عضو، بر حسب ثانیه. صفر یعنی غیرفعال.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = slowMode,
                    onValueChange = { slowMode = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ثانیه (۰ تا ۳۶۰۰)") },
                    singleLine = true,
                    readOnly = !canEdit
                )
                if (item.conversation.conversationType == "group") {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("گروه عمومی", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("گروه عمومی در جستجو نمایش داده می‌شود؛ گروه خصوصی فقط با دعوت قابل دسترسی است.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isPublic, onCheckedChange = { isPublic = it }, enabled = canEdit)
                    }
                }
                if (!canEdit) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "فقط سازنده یا مدیر دارای مجوز می‌تواند این تنظیمات را تغییر دهد.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (canEdit) {
                TextButton(
                    enabled = title.trim().length in 2..60 && description.length <= 500 && validSlowMode,
                    onClick = { onSave(title.trim(), description.trim(), slowModeValue, isPublic) }
                ) { Text("ذخیره") }
            } else {
                TextButton(onClick = onDismiss) { Text("تمام") }
            }
        },
        dismissButton = { if (canEdit) TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

private fun messengerDateKey(value: String): LocalDate? = runCatching {
    Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDate()
}.getOrNull()

private fun messengerDateLabel(value: String): String = runCatching {
    val date = Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDate()
    when (date) {
        LocalDate.now() -> "امروز"
        LocalDate.now().minusDays(1) -> "دیروز"
        else -> DateTimeFormatter.ofPattern("yyyy/MM/dd").format(date)
    }
}.getOrDefault("")

private fun messengerIsRecentlyOnline(value: String?): Boolean {
    if (value.isNullOrBlank()) return false
    return runCatching {
        val seen = Instant.parse(value)
        val ageSeconds = java.time.Duration.between(seen, Instant.now()).seconds
        ageSeconds in 0..100
    }.getOrDefault(false)
}

private fun messengerLastSeen(value: String?): String {
    if (value.isNullOrBlank()) return "آخرین بازدید نامشخص"
    return runCatching {
        val time = Instant.parse(value).atZone(ZoneId.systemDefault())
        val today = LocalDate.now(ZoneId.systemDefault())
        val clock = time.format(DateTimeFormatter.ofPattern("HH:mm"))
        when (time.toLocalDate()) {
            today -> "امروز ساعت " + clock
            today.minusDays(1) -> "دیروز ساعت " + clock
            else -> time.format(DateTimeFormatter.ofPattern("yyyy/MM/dd، HH:mm"))
        }
    }.getOrDefault("آخرین بازدید نامشخص")
}
@Composable
fun MessengerEmpty(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = Color(0xFF6ABBEF).copy(alpha = .12f), modifier = Modifier.size(67.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.ChatBubbleOutline, null, tint = Color(0xFF6ABBEF), modifier = Modifier.size(31.dp)) }
            }
            Spacer(Modifier.height(14.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

/**
 * The Unicode bidi algorithm can visually pull a trailing emoji to the wrong side
 * of Persian/Arabic text. A trailing RLM gives that emoji the correct RTL boundary.
 * The marker is added only for rendering; message text sent to Supabase stays clean.
 */
private fun rtlEmojiDisplayText(value: String): String {
    if (value.isEmpty()) return value
    val hasRtlText = value.any { char ->
        when (Character.getDirectionality(char)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE -> true
            else -> false
        }
    }
    if (!hasRtlText) return value

    val normalized = buildString(value.length + value.count { it == '\n' } + 1) {
        value.forEach { char ->
            append(char)
            // Give every new paragraph an explicit RTL base direction.
            if (char == '\n') append('\u200F')
        }
    }
    return if (endsWithEmoji(value)) normalized + '\u200F' else normalized
}

private fun endsWithEmoji(value: String): Boolean {
    var index = value.length
    while (index > 0) {
        val codePoint = value.codePointBefore(index)
        index -= Character.charCount(codePoint)
        when {
            codePoint == 0x200F || codePoint == 0xFE0E || codePoint == 0xFE0F ||
                codePoint in 0x1F3FB..0x1F3FF || codePoint == 0x200D -> continue
            codePoint == 0x20E3 -> return true
            codePoint in 0x1F000..0x1FAFF || codePoint in 0x2300..0x27FF -> return true
            else -> return false
        }
    }
    return false
}

private object RtlEmojiVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val transformed = rtlEmojiDisplayText(original)
        if (transformed == original) return TransformedText(text, OffsetMapping.Identity)

        val originalLength = original.length
        val hasRtlText = original.any { char ->
            Character.getDirectionality(char) == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                Character.getDirectionality(char) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
        }
        val hasTrailingEmojiMarker = hasRtlText && endsWithEmoji(original)
        return TransformedText(
            AnnotatedString(transformed),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int {
                    val safe = offset.coerceIn(0, originalLength)
                    val paragraphMarks = original.take(safe).count { it == '\n' }
                    val trailingMark = if (safe == originalLength && hasTrailingEmojiMarker) 1 else 0
                    return (safe + paragraphMarks + trailingMark).coerceIn(0, transformed.length)
                }

                override fun transformedToOriginal(offset: Int): Int {
                    val safe = offset.coerceIn(0, transformed.length)
                    val insertedMarks = transformed.take(safe).count { it == '\u200F' }
                    return (safe - insertedMarks).coerceIn(0, originalLength)
                }
            }
        )
    }
}
