package com.amz.messenger

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.focus.onFocusChanged
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.amz.messenger.data.*
import com.amz.messenger.media.VoiceRecorder
import com.amz.messenger.media.MessengerAudioPlayback
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.decodeJoinsAs
import io.github.jan.supabase.realtime.decodeLeavesAs
import io.github.jan.supabase.realtime.track
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Physical alignments keep message bubbles fixed when the app language
// changes, regardless of the phone's RTL or LTR locale.
private object PhysicalLeftAlignment : Alignment.Horizontal {
    override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int = 0
}

private object PhysicalRightAlignment : Alignment.Horizontal {
    override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int = space - size
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MessengerChatScreen(
    item: ConversationItem,
    userId: String,
    profile: Profile?,
    connectionStatus: String,
    repository: ChatRepository,
    auth: AuthRepository,
    allConversations: List<ConversationItem>,
    initialMessageId: String? = null,
    onBack: () -> Unit,
    onError: (String) -> Unit,
    onChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val chatSnackbarHostState = remember(item.conversation.id) { SnackbarHostState() }
    var chatRetryRequested by remember(item.conversation.id) { mutableStateOf(false) }
    val reportChatMessage: (String) -> Unit = { rawMessage ->
        val message = safeUiError(rawMessage, "عملیات ناموفق بود. لطفاً دوباره تلاش کنید.")
        scope.launch {
            val isFailure = Regex("ناموفق|انجام نشد|خطا|دوباره تلاش").containsMatchIn(message)
            val result = chatSnackbarHostState.showSnackbar(
                message = localizeUiText(message),
                actionLabel = if (isFailure) localizeUiText("تلاش مجدد") else null,
                withDismissAction = true,
                duration = if (isFailure) SnackbarDuration.Indefinite else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) chatRetryRequested = true
        }
    }
    val context = LocalContext.current
    val notificationRuntimePreferences = remember(context) {
        context.getSharedPreferences("rozhinagram_notification_runtime", Context.MODE_PRIVATE)
    }
    DisposableEffect(item.conversation.id) {
        notificationRuntimePreferences.edit()
            .putString("active_conversation_id", item.conversation.id)
            .apply()
        onDispose {
            if (notificationRuntimePreferences.getString("active_conversation_id", null) == item.conversation.id) {
                notificationRuntimePreferences.edit().remove("active_conversation_id").apply()
            }
        }
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val draftPreferences = remember(context) { context.getSharedPreferences("amz_messenger_drafts", android.content.Context.MODE_PRIVATE) }
    val outbox = remember(context) { OutgoingOutbox(context) }
    val encryptedMessageCache = remember(context) { EncryptedMessageCache(context) }
    var pendingOutboxCount by remember(item.conversation.id) { mutableIntStateOf(outbox.pendingFor(item.conversation.id).size) }
    var pendingOutboxMessages by remember(item.conversation.id) {
        mutableStateOf(outbox.pendingFor(item.conversation.id))
    }
    var activeSendingMessages by remember(item.conversation.id) { mutableStateOf<List<PendingOutgoingMessage>>(emptyList()) }
    val draftKey = "$userId:${item.conversation.id}"
    var pendingRestorePosition by remember(item.conversation.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val chatParentCompositionContext = rememberCompositionContext()
    var chatRecyclerHost by remember(item.conversation.id) {
        mutableStateOf<com.amz.messenger.telegramport.TelegramChatRecyclerHost?>(null)
    }
    var hasOlderMessages by remember(item.conversation.id) { mutableStateOf(true) }
    var loadingOlderMessages by remember(item.conversation.id) { mutableStateOf(false) }
    var quickReactionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var showHistoryDeleteConfirm by remember { mutableStateOf(false) }
    var showChatDeleteConfirm by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var emojiVisible by remember { mutableStateOf(false) }
    var emojiPickerRequested by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(emojiPickerRequested, imeBottom) {
        if (emojiPickerRequested && imeBottom == 0) {
            emojiVisible = true
            emojiPickerRequested = false
        }
    }
    val directPeerId = item.peerId.takeIf { item.conversation.conversationType == "direct" }
    val isDirectConversation = item.conversation.conversationType == "direct"
    val isGroupConversation = item.conversation.conversationType == "group"
    val isChannelConversation = item.conversation.conversationType == "channel"
    val isChannelOwner = isChannelConversation && item.myRole == "owner"
    val canManageGroupMembers = isGroupConversation && item.hasConversationPermission("manage_members")
    val canManageGroupTopics = isGroupConversation && item.hasConversationPermission("manage_topics")
    val canManageGroupInvites = isGroupConversation && item.hasConversationPermission("manage_invites")
    val canManageGroupInfo = isGroupConversation && item.hasConversationPermission("manage_info")
    val canManageGroupMessages = isGroupConversation && item.hasConversationPermission("manage_messages")
    val canDeleteConversationForEveryone = when {
        isDirectConversation -> true
        isGroupConversation -> item.hasConversationPermission("delete_conversation")
        isChannelConversation -> isChannelOwner
        else -> false
    }
    var directBlockState by remember(directPeerId) { mutableIntStateOf(0) }
    var peerProfile by remember(directPeerId) { mutableStateOf<Profile?>(null) }
    var chatMemberProfiles by remember(item.conversation.id) { mutableStateOf<Map<String, Profile>>(emptyMap()) }
    var peerPhotos by remember(directPeerId) { mutableStateOf<List<ProfilePhoto>>(emptyList()) }
    var showPeerProfile by remember { mutableStateOf(false) }
    var presenceByUser by remember(item.conversation.id) { mutableStateOf<Map<String, ChatPresence>>(emptyMap()) }
    var fallbackTypingUsers by remember(item.conversation.id) { mutableStateOf<List<ChatTypingStatus>>(emptyList()) }
    var updateTypingPresence by remember { mutableStateOf<suspend (Boolean) -> Unit>({}) }
    var messages by remember(item.conversation.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var showSharedMediaGallery by remember(item.conversation.id) { mutableStateOf(false) }
    var selectedGalleryMedia by remember(item.conversation.id) { mutableStateOf<Pair<ChatMessage, String>?>(null) }
    var selectedGalleryItems by remember(item.conversation.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var selectedGalleryIndex by remember(item.conversation.id) { mutableIntStateOf(-1) }
    var replyPreviews by remember(item.conversation.id) { mutableStateOf<Map<String, ChatMessage>>(emptyMap()) }
    val refreshMutex = remember(item.conversation.id) { Mutex() }
    var lastMarkedIncomingMessageId by remember(item.conversation.id) { mutableStateOf<String?>(null) }
    var autoScrollToLatest by remember(item.conversation.id) { mutableStateOf(false) }
    var messageTtlSeconds by remember(item.conversation.id) { mutableStateOf(0L) }
    var ttlMenuExpanded by remember { mutableStateOf(false) }
    var attachmentMenuExpanded by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember(item.conversation.id) { mutableStateOf(false) }
    var showScheduleDialog by remember(item.conversation.id) { mutableStateOf(false) }
    var showScheduledList by remember(item.conversation.id) { mutableStateOf(false) }
    var showTopicsDialog by remember(item.conversation.id) { mutableStateOf(false) }
    var activeTopicId by remember(item.conversation.id) { mutableStateOf<String?>(null) }
    var activeTopicName by remember(item.conversation.id) { mutableStateOf<String?>(null) }
    val localPendingMessages = (pendingOutboxMessages + activeSendingMessages)
        .distinctBy { it.clientMessageId }
        .map { pending ->
            ChatMessage(
                id = pending.clientMessageId,
                conversationId = pending.conversationId,
                senderId = pending.senderId,
                body = pending.body,
                createdAt = Instant.ofEpochMilli(pending.queuedAt).toString(),
                replyTo = pending.replyTo,
                expiresAt = pending.ttlSeconds?.let {
                    Instant.ofEpochMilli(pending.queuedAt).plusSeconds(it).toString()
                },
                isSilent = pending.silent,
                topicId = pending.topicId
            )
        }
    var showJoinRequests by remember(item.conversation.id) { mutableStateOf(false) }
    var showAttachmentTransfers by remember(item.conversation.id) { mutableStateOf(false) }
    val telegramMediaGateway = remember(context) {
        com.amz.messenger.telegramport.RozhinagramTelegramMediaGateway(context)
    }
    var conversationTransfers by remember(item.conversation.id) {
        mutableStateOf<List<com.amz.messenger.telegramport.TelegramPortMediaTransfer>>(emptyList())
    }
    var pendingMediaUri by remember(item.conversation.id) { mutableStateOf<android.net.Uri?>(null) }
    var pendingMediaName by remember(item.conversation.id) { mutableStateOf("") }
    var pendingMediaMime by remember(item.conversation.id) { mutableStateOf("") }
    var pendingMediaCaption by remember(item.conversation.id) { mutableStateOf("") }
    LaunchedEffect(item.conversation.id) {
        // Transfer history is disk-backed: keep file I/O off the UI thread.
        while (isActive) {
            val snapshot = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    telegramMediaGateway.transfers(
                        conversationId = item.conversation.id,
                        userId = userId
                    )
                }
            }.getOrNull()
            if (snapshot != null && snapshot != conversationTransfers) {
                conversationTransfers = snapshot
            }
            val hasActiveTransfer = snapshot?.any {
                it.rawState in setOf("queued", "uploading", "retrying", "paused")
            } == true
            // Poll quickly only while an upload is active; idle chats should not
            // read SharedPreferences or trigger recomposition every 650 ms.
            delay(if (hasActiveTransfer) 1_200 else 4_000)
        }
    }
    val persistedMessageIdsForTransfers = remember(messages) { messages.map { it.id }.toSet() }
    val pendingAttachmentTransfers = conversationTransfers.filter { transfer ->
        transfer.userId == userId &&
            transfer.topicId == activeTopicId &&
            transfer.id !in persistedMessageIdsForTransfers &&
            (transfer.rawState in setOf("queued", "uploading", "retrying", "paused", "failed") ||
                (transfer.rawState == "completed" && System.currentTimeMillis() - transfer.createdAt < 180_000L))
    }
    val localAttachmentMessages = pendingAttachmentTransfers.map { transfer ->
        val mime = transfer.mimeType.orEmpty()
        val type = when {
            mime.startsWith("image/") -> if (mime == "image/gif") "gif" else "image"
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "voice"
            else -> "file"
        }
        val fallbackBody = when (type) {
            "image", "gif" -> "تصویر"
            "video" -> "ویدئو"
            "voice" -> "پیام صوتی"
            else -> transfer.fileName
        }
        ChatMessage(
            id = transfer.id,
            conversationId = transfer.conversationId,
            senderId = transfer.userId,
            body = transfer.caption.ifBlank { fallbackBody },
            createdAt = Instant.ofEpochMilli(transfer.createdAt).toString(),
            messageType = type,
            attachmentName = transfer.fileName,
            attachmentMime = mime,
            attachmentSize = transfer.totalBytes.takeIf { it > 0L },
            topicId = transfer.topicId
        )
    }
    val pendingTransferById = pendingAttachmentTransfers.associateBy { it.id }
    val displayedMessages = remember(messages, localPendingMessages, localAttachmentMessages, activeTopicId) {
        (messages + localPendingMessages + localAttachmentMessages)
            .distinctBy { it.id }
            .filter { it.deletedAt == null }
            .filter { activeTopicId == null || it.topicId == activeTopicId }
            .sortedBy { runCatching { Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(0L) }
    }

    // The Telegram-derived RecyclerView consumes only presentation models. The
    // existing Supabase chat state is bridged through this StateFlow so the
    // encrypted cache + Realtime reconciliation remain the source of truth.
    val telegramMessageSnapshots = remember(item.conversation.id) {
        MutableStateFlow<List<ChatMessage>>(emptyList())
    }
    LaunchedEffect(displayedMessages) {
        telegramMessageSnapshots.value = displayedMessages
    }
    val telegramChatGateway = remember(item.conversation.id, userId, profile) {
        com.amz.messenger.telegramport.RozhinagramTelegramChatGateway(
            item = item,
            userId = userId,
            currentProfile = profile,
            repository = repository,
            messageSnapshots = telegramMessageSnapshots
        )
    }
    val telegramPortMessages by produceState<List<com.amz.messenger.telegramport.TelegramPortMessage>>(
        initialValue = emptyList(),
        key1 = telegramChatGateway
    ) {
        telegramChatGateway.observeConversation(item.conversation.id).collect { value = it }
    }
    LaunchedEffect(telegramChatGateway) {
        runCatching { telegramChatGateway.getMembers(item.conversation.id) }
            .onFailure { Log.w("Rozhinagram-Chat", "Could not hydrate Telegram timeline sender profiles", it) }
    }
    var showChannelAnalytics by remember(item.conversation.id) { mutableStateOf(false) }
    var scheduleDelayMinutes by remember(item.conversation.id) { mutableStateOf("10") }
    var pollStates by remember(item.conversation.id) { mutableStateOf<Map<String, PollUiState>>(emptyMap()) }
    var silentNextMessage by remember(item.conversation.id) { mutableStateOf(false) }
    var messageText by remember(item.conversation.id) {
        mutableStateOf(draftPreferences.getString(draftKey, "").orEmpty())
    }
    var messageSelection by remember(item.conversation.id) {
        mutableStateOf(TextRange(messageText.length))
    }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageIds by remember(item.conversation.id) { mutableStateOf<Set<String>>(emptySet()) }
    var powderingMessageIds by remember(item.conversation.id) { mutableStateOf<Set<String>>(emptySet()) }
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
    var showPinned by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var reactions by remember { mutableStateOf<Map<String, List<ReactionSummary>>>(emptyMap()) }
    var messageStatuses by remember { mutableStateOf<Map<String, MessageDeliveryStatus>>(emptyMap()) }
    var deliveredAckIds by remember(item.conversation.id) { mutableStateOf<Set<String>>(emptySet()) }
    var showStickerPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var voiceUploadProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var voiceRecorder by remember { mutableStateOf<VoiceRecorder?>(null) }

    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) startVoiceRecording(context, reportChatMessage) { voiceRecorder = it; recording = true }
        else reportChatMessage("برای ضبط پیام صوتی، مجوز میکروفون لازم است.")
    }

    suspend fun refresh() = refreshMutex.withLock {
        var latest = runCatching { repository.getMessages(item.conversation.id, userId, pageSize = 50) }
            .getOrElse {
                Log.w("AMZ-Chat", "Message refresh failed; showing cached conversation", it)
                val cached = runCatching {
                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                        encryptedMessageCache.read(userId, item.conversation.id)
                    }
                }.getOrNull().orEmpty()
                if (cached.isNotEmpty()) messages = cached
                return@withLock
            }

        // A transient empty REST response must never wipe an already visible chat.
        // Confirm an empty snapshot with a second independent read before clearing
        // the conversation. If the confirmation request fails, keep the current UI.
        if (latest.isEmpty() && messages.isNotEmpty()) {
            delay(450)
            val confirmation = runCatching {
                repository.getMessages(item.conversation.id, userId, pageSize = 100)
            }.getOrNull() ?: run {
                Log.w("AMZ-Chat", "Ignoring unconfirmed empty message snapshot")
                return@withLock
            }
            if (confirmation.isEmpty()) {
                latest = emptyList()
            } else {
                latest = confirmation
            }
        }

        // Publish the actual messages before ancillary metadata, cache writes,
        // receipts, reactions and poll hydration. Those requests must not delay
        // the first visible frame when a conversation is opened.
        var messageListChanged = false
        if (messages.isEmpty()) {
            messages = latest
            hasOlderMessages = latest.size >= 50
            messageListChanged = true
        } else {
            // Reconcile messages outside the newest server page as well. A union-only
            // merge resurrected deleted bubbles forever, even after the database RPC
            // had successfully removed them.
            val latestIds = latest.map { it.id }.toSet()
            val missingFromLatest = messages.filterNot { it.id in latestIds }.map { it.id }
            // Reconcile cached older rows with ID-only metadata. Do not fetch
            // message bodies for history pages until the user actually scrolls up.
            val existingOlderIds = if (missingFromLatest.isEmpty()) emptySet() else {
                runCatching { repository.getExistingMessageIds(missingFromLatest, userId) }.getOrNull()
            }
            val retainedOlder = if (existingOlderIds == null) {
                messages.filterNot { it.id in latestIds }
            } else {
                messages.filter { it.id in existingOlderIds }
            }
            val merged = (retainedOlder + latest).distinctBy { it.id }
                .sortedBy { runCatching { Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(0L) }
            if (messages != merged) {
                messages = merged
                messageListChanged = true
            }
        }
        // Keep the optimistic bubble visible until the persisted row is actually
        // present in the refreshed server snapshot. This avoids a blank-frame flash
        // between the send acknowledgement and PostgREST visibility.
        val persistedMessageIds = latest.asSequence().map { it.id }.toSet()
        if (persistedMessageIds.isNotEmpty()) {
            activeSendingMessages = activeSendingMessages.filterNot {
                it.clientMessageId in persistedMessageIds
            }
        }

        // Persist only changed snapshots; repeated receipt/presence refreshes
        // must not re-encode the same encrypted message history.
        if (messageListChanged) {
            runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    encryptedMessageCache.write(userId, item.conversation.id, messages)
                }
            }.onFailure { Log.w("AMZ-Chat", "Could not persist message cache", it) }
        }

        runCatching { repository.getMessagesByIds(latest.mapNotNull { it.replyTo }.distinct(), userId) }
            .onSuccess { replyPreviews = it }
            .onFailure { Log.w("AMZ-Chat", "Reply previews unavailable", it) }

        // Hydrate only the newest polls once. Re-fetching every poll on every
        // four-second message refresh caused a large burst of redundant RPC calls.
        val currentPollIds = latest.asReversed()
            .asSequence().filter { it.messageType == "poll" }.take(10).map { it.id }.toSet()
        val refreshedPolls = pollStates.filterKeys { it in currentPollIds }.toMutableMap()
        currentPollIds.filterNot { it in refreshedPolls }.forEach { pollId ->
            runCatching { repository.getPollState(pollId, userId) }
                .getOrNull()?.let { refreshedPolls[pollId] = it }
        }
        pollStates = refreshedPolls
        runCatching { repository.getReactionsForMessages(latest.map { it.id }, userId) }
            .onSuccess { reactions = it }
        val shouldFollow = initialMessageId == null &&
            (chatRecyclerHost?.shouldFollowLatest() ?: true)
        val incomingIds = latest.filter { it.senderId != userId }.map { it.id }
        val notYetAcknowledged = incomingIds.filterNot { it in deliveredAckIds }
        if (notYetAcknowledged.isNotEmpty()) {
            runCatching { repository.markDelivered(notYetAcknowledged) }
                .onSuccess { deliveredAckIds = deliveredAckIds + notYetAcknowledged }
        }
        val newestIncomingId = latest.lastOrNull { it.senderId != userId }?.id
        if (newestIncomingId != null && newestIncomingId != lastMarkedIncomingMessageId) {
            runCatching { telegramChatGateway.markRead(item.conversation.id, newestIncomingId) }
                .onSuccess { lastMarkedIncomingMessageId = newestIncomingId }
                .onFailure { Log.w("AMZ-Receipts", "Could not advance the private read cursor", it) }
        }
        val fetchedStatuses = runCatching {
            repository.getMessageStatuses(latest.filter { it.senderId == userId }.map { it.id })
        }.getOrDefault(emptyMap())
        MessageStatusStore.update(fetchedStatuses)
        messageStatuses = MessageStatusStore.snapshot(latest.filter { it.senderId == userId }.map { it.id })
        if (shouldFollow && latest.isNotEmpty()) autoScrollToLatest = true
    }

    LaunchedEffect(directPeerId) {
        directBlockState = if (directPeerId == null) 0 else runCatching {
            repository.getDirectBlockState(directPeerId)
        }.getOrDefault(0)
    }



    LaunchedEffect(chatRetryRequested) {
        if (chatRetryRequested) {
            chatRetryRequested = false
            refresh()
        }
    }

    fun animateDeleteMessages(targets: List<ChatMessage>, forEveryone: Boolean) {
        val ids = targets.map { it.id }.toSet()
        if (ids.isEmpty() || ids.any { it in powderingMessageIds }) return
        powderingMessageIds = powderingMessageIds + ids
        scope.launch {
            // Let the same dissolve animation finish for both delete scopes.
            delay(680)
            val failed = targets.mapNotNull { message ->
                runCatching {
                    if (!telegramChatGateway.deleteMessages(listOf(message.id), forEveryone)) error("حذف پیام انجام نشد.")
                }.exceptionOrNull()?.let { message.id }
            }
            val deletedIds = ids - failed.toSet()
            messages = messages.filterNot { it.id in deletedIds }
            powderingMessageIds = powderingMessageIds - ids
            selectedMessageIds = selectedMessageIds - ids
            refresh()
            onChanged()
            if (failed.isNotEmpty()) {
                reportChatMessage("حذف ${failed.size} پیام انجام نشد؛ پیام‌های ناموفق باقی ماندند.")
            } else {
                reportChatMessage(if (forEveryone) "پیام برای همه حذف شد." else "پیام برای شما حذف شد.")
            }
        }
    }

    LaunchedEffect(imeBottom > 0, displayedMessages.size) {
        if (imeBottom > 0 && displayedMessages.isNotEmpty()) {
            // Wait for the IME resize, then keep the native RecyclerView at the latest message.
            kotlinx.coroutines.delay(140)
            if (chatRecyclerHost != null) chatRecyclerHost?.scrollToLatest()
            else autoScrollToLatest = true
        }
    }


    fun enqueueAttachment(uri: android.net.Uri?, caption: String = "", requestCaption: Boolean = true) {
        if (uri == null) return
        runCatching {
            if (uri.scheme == "content") {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        if (requestCaption && (mime.startsWith("image/") || mime.startsWith("video/"))) {
            pendingMediaUri = uri
            pendingMediaName = name
            pendingMediaMime = mime
            pendingMediaCaption = ""
            return
        }
        runCatching {
            telegramMediaGateway.enqueue(
                com.amz.messenger.telegramport.TelegramPortMediaRequest(
                    uri = uri,
                    conversationId = item.conversation.id,
                    userId = userId,
                    fileName = name,
                    ttlSeconds = messageTtlSeconds.takeIf { it > 0L },
                    topicId = activeTopicId,
                    caption = caption,
                    mimeType = mime
                )
            )
        }.onSuccess {
            conversationTransfers = telegramMediaGateway.transfers(conversationId = item.conversation.id, userId = userId)
            autoScrollToLatest = true
            reportChatMessage("رسانه به گفتگو اضافه شد و در حال ارسال است.")
        }.onFailure { reportChatMessage(it.message ?: "ثبت فایل برای ارسال ناموفق بود.") }
    }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        enqueueAttachment(uri)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        enqueueAttachment(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        enqueueAttachment(uri)
    }
    // Telegram-style multi-selection, backed by Android Photo Picker rather than
    // broad storage permissions or Telegram's media controller.
    val multipleMediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        uris.forEach { selected -> enqueueAttachment(selected, requestCaption = false) }
        if (uris.isNotEmpty()) reportChatMessage("${uris.size} رسانه به صف ارسال اضافه شد.")
    }
    val multipleFilesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { selected -> enqueueAttachment(selected, requestCaption = false) }
        if (uris.isNotEmpty()) reportChatMessage("${uris.size} فایل به صف ارسال اضافه شد.")
    }


    LaunchedEffect(showPeerProfile, peerProfile?.id) {
        val targetId = peerProfile?.id
        if (showPeerProfile && targetId != null) {
            peerPhotos = runCatching { repository.getProfilePhotos(targetId) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(directPeerId) {
        if (directPeerId != null) {
            peerProfile = runCatching { repository.getProfile(directPeerId) }.getOrNull()
            while (isActive) { delay(30_000); peerProfile = runCatching { repository.getProfile(directPeerId) }.getOrNull() ?: peerProfile }
        } else peerProfile = null
    }

    LaunchedEffect(item.conversation.id, isGroupConversation) {
        chatMemberProfiles = if (isGroupConversation) {
            runCatching { repository.getMembers(item.conversation.id).associate { it.first.id to it.first } }
                .onFailure { Log.w("Rozhinagram-Chat", "Could not load group sender labels", it) }
                .getOrDefault(emptyMap())
        } else emptyMap()
    }

    LaunchedEffect(messageText, item.conversation.id) {
        delay(300)
        draftPreferences.edit().putString(draftKey, messageText).apply()
    }

    // Retry persisted outgoing messages while this chat is active. Each retry
    // uses the original UUID, so a lost response cannot create duplicate rows.
    LaunchedEffect(item.conversation.id, userId) {
        while (isActive) {
            val queued = outbox.pendingFor(item.conversation.id)
            pendingOutboxMessages = queued
            pendingOutboxCount = queued.size
            for (pending in queued) {
                val sent = runCatching {
                    when (val result = telegramChatGateway.sendText(
                        conversationId = pending.conversationId,
                        text = pending.body,
                        replyToMessageId = pending.replyTo,
                        clientMessageId = pending.clientMessageId,
                        ttlSeconds = pending.ttlSeconds,
                        silent = pending.silent,
                        topicId = pending.topicId
                    )) {
                        is com.amz.messenger.telegramport.TelegramPortSendResult.Sent -> Unit
                        is com.amz.messenger.telegramport.TelegramPortSendResult.Rejected -> error(result.reason)
                    }
                }.isSuccess
                if (sent) {
                    outbox.remove(pending.clientMessageId)
                    pendingOutboxMessages = outbox.pendingFor(item.conversation.id)
                    refresh()
                    onChanged()
                }
            }
            pendingOutboxMessages = outbox.pendingFor(item.conversation.id)
            pendingOutboxCount = pendingOutboxMessages.size
            delay(5_000)
        }
    }

    // Typing presence is a conversation-level state, not a per-keystroke UI event.
    // Send one transition when the composer becomes non-empty/empty, then a slow
    // heartbeat while the user is still composing. This avoids restarting network
    // requests on every character and keeps message-list state independent.
    LaunchedEffect(item.conversation.id) {
        snapshotFlow { messageText.isNotBlank() }
            .distinctUntilChanged()
            .collectLatest { typing ->
                if (!typing) {
                    runCatching { updateTypingPresence(false) }
                } else {
                    delay(450)
                    runCatching { updateTypingPresence(true) }
                    while (isActive && messageText.isNotBlank()) {
                        delay(4_000)
                        if (messageText.isNotBlank()) runCatching { updateTypingPresence(true) }
                    }
                }
            }
    }

    LaunchedEffect(item.conversation.id) {
        // Paint the last encrypted local window immediately; the network refresh
        // reconciles it in the background without making offline launch wait.
        val cachedMessages = withContext(kotlinx.coroutines.Dispatchers.IO) {
            encryptedMessageCache.read(userId, item.conversation.id)
        }
        if (cachedMessages.isNotEmpty() && messages.isEmpty()) {
            messages = cachedMessages
            hasOlderMessages = cachedMessages.size >= 250
            autoScrollToLatest = true
        }
        refresh()
        val channel = SupabaseProvider.client.channel("amz:chat:" + item.conversation.id) { isPrivate = true }
        val events = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, item.conversation.id)
        }
        val readReceiptEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_read_receipts"
        }
        val deliveryReceiptEvents = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_delivery_receipts"
        }
        val presenceEvents = channel.presenceChangeFlow()
        // Coalesce event bursts. Message events refresh the open chat and list;
        // receipt events refresh only this chat to avoid repeated full-list reloads.
        val messageJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                events.debounce(300).collect {
                    runCatching { refresh(); onChanged() }
                        .onFailure { Log.w("AMZ-Realtime", "Message event refresh failed", it) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Realtime", "Message event stream stopped safely", error)
            }
        }
        val readReceiptJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                readReceiptEvents.debounce(400).collect {
                    runCatching { refresh() }
                        .onFailure { Log.w("AMZ-Realtime", "Read receipt refresh failed", it) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Realtime", "Read receipt stream stopped safely", error)
            }
        }
        val deliveryReceiptJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                deliveryReceiptEvents.debounce(400).collect {
                    runCatching { refresh() }
                        .onFailure { Log.w("AMZ-Realtime", "Delivery receipt refresh failed", it) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Realtime", "Delivery receipt stream stopped safely", error)
            }
        }
        val presenceJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                presenceEvents.collect { action ->
                    val joins = runCatching { action.decodeJoinsAs<ChatPresence>() }.getOrDefault(emptyList())
                    val leaves = runCatching { action.decodeLeavesAs<ChatPresence>() }.getOrDefault(emptyList())
                    val departedDeviceKeys = leaves.map { it.deviceId.ifBlank { it.userId } }.toSet()
                    val activeDevices = presenceByUser - departedDeviceKeys
                    presenceByUser = activeDevices + joins.associateBy { it.deviceId.ifBlank { it.userId } }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Realtime", "Presence stream stopped safely", error)
            }
        }
        val directChat = item.conversation.conversationType == "direct"
        val mayShareTyping = profile?.typingVisibility == "everyone" ||
            (profile?.typingVisibility == "contacts" && directChat)
        val mayShareLastSeen = profile?.lastSeenVisibility == "everyone" ||
            (profile?.lastSeenVisibility == "contacts" && directChat)
        var presenceSubscribed = false
        suspend fun trackPresenceSafely(presence: ChatPresence) {
            if (!presenceSubscribed) return
            try {
                channel.track(presence)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AMZ-Realtime", "Presence track skipped safely", error)
            }
        }
        try {
            val accessToken = auth.accessToken()
            if (accessToken.isNullOrBlank()) {
                Log.w("AMZ-Realtime", "Chat channel subscribe skipped: no current access token; REST polling remains active")
            } else {
                channel.updateAuth(accessToken)
                val subscribeResult = withTimeoutOrNull(5_000) {
                    runCatching { channel.subscribe(blockUntilSubscribed = true) }
                }
                presenceSubscribed = subscribeResult?.isSuccess == true
                if (!presenceSubscribed) {
                    Log.w("AMZ-Realtime", "Realtime subscribe failed or timed out; presence disabled and REST polling fallback stays active")
                }
            }
            val chatDeviceId = UUID.randomUUID().toString()
            if (presenceSubscribed && mayShareLastSeen) {
                trackPresenceSafely(ChatPresence(
                    userId = userId,
                    displayName = profile?.displayName ?: "کاربر",
                    typing = false,
                    deviceId = chatDeviceId
                ))
            }
            updateTypingPresence = { typing ->
                // Keep a short-lived database heartbeat as a fallback if the websocket is unavailable.
                runCatching {
                    telegramChatGateway.setTyping(item.conversation.id, typing && mayShareTyping)
                }.onFailure { Log.w("AMZ-Typing", "Typing heartbeat update failed", it) }
                when {
                    !presenceSubscribed -> Unit
                    typing && mayShareTyping -> trackPresenceSafely(ChatPresence(
                        userId = userId,
                        displayName = profile?.displayName ?: "کاربر",
                        typing = true,
                        deviceId = chatDeviceId
                    ))
                    mayShareLastSeen -> trackPresenceSafely(ChatPresence(
                        userId = userId,
                        displayName = profile?.displayName ?: "کاربر",
                        typing = false,
                        deviceId = chatDeviceId
                    ))
                    else -> {
                        try {
                            channel.untrack()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w("AMZ-Realtime", "Presence untrack skipped safely", error)
                        }
                    }
                }
            }
            // Realtime is the instant path; short REST fallback keeps chats live on weak networks.
            var lastMessagePoll = System.currentTimeMillis()
            var lastTypingPoll = System.currentTimeMillis()
            while (isActive) {
                delay(1_000)
                val now = System.currentTimeMillis()
                if (!MessengerNetworkState.hasValidatedInternet(context)) continue
                if (!presenceSubscribed && now - lastTypingPoll >= 3_500) {
                    runCatching {
                        fallbackTypingUsers = repository.getTypingUsers(item.conversation.id, userId)
                    }.onFailure { Log.w("AMZ-Typing", "Typing fallback read failed", it) }
                    lastTypingPoll = now
                }
                // A healthy Realtime subscription is the instant path. REST polling
                // is only a safety net, not a second high-frequency refresh loop.
                val fallbackInterval = if (presenceSubscribed) 12_000L else 4_000L
                if (now - lastMessagePoll >= fallbackInterval) {
                    runCatching { refresh() }
                        .onFailure { Log.w("AMZ-Chat", "Live message fallback refresh failed", it) }
                    lastMessagePoll = now
                }
            }
        } finally {
            updateTypingPresence = {}
            runCatching { telegramChatGateway.setTyping(item.conversation.id, false) }
            messageJob.cancel()
            readReceiptJob.cancel()
            deliveryReceiptJob.cancel()
            presenceJob.cancel()
            // Realtime shutdown must never hold the navigation coroutine indefinitely.
            withContext(NonCancellable) {
                if (presenceSubscribed) {
                    withTimeoutOrNull(1_200) { runCatching { channel.untrack() } }
                }
                withTimeoutOrNull(1_500) { runCatching { channel.unsubscribe() } }
            }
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
                    runCatching {
                        if (!telegramChatGateway.editText(updated.id, updated.body)) error("ویرایش پیام انجام نشد.")
                    }.onFailure { reportChatMessage(it.message ?: "ویرایش پیام انجام نشد.") }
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
            canPin = when {
                isDirectConversation -> true
                isGroupConversation -> canManageGroupMessages
                isChannelConversation -> isChannelOwner
                else -> false
            },
            canDeleteForEveryone = actionTarget.senderId == userId ||
                (isGroupConversation && canManageGroupMessages) ||
                (isChannelConversation && isChannelOwner),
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
                val messageToSave = it
                scope.launch {
                    runCatching { repository.saveMessage(userId, messageToSave.id) }
                        .onSuccess {
                            reportChatMessage("پیام در پیام‌های ذخیره‌شده قرار گرفت.")
                            onChanged()
                        }
                        .onFailure { e -> reportChatMessage(e.message ?: "ذخیره پیام ناموفق بود.") }
                }
                selectedMessage = null
            },
            onDeleteMe = {
                animateDeleteMessages(listOf(it), forEveryone = false)
                selectedMessage = null
            },
            onDeleteAll = {
                animateDeleteMessages(listOf(it), forEveryone = true)
                selectedMessage = null
            },
            onPin = {
                scope.launch {
                    runCatching { repository.pinMessage(it.id, !it.isPinned) }
                        .onFailure { e -> reportChatMessage(e.message ?: "سنجاق پیام ناموفق بود.") }
                    refresh()
                }
                selectedMessage = null
            },
            onReact = { emoji ->
                scope.launch {
                    runCatching {
                        if (!telegramChatGateway.toggleReaction(actionTarget.id, emoji)) error("ثبت واکنش ناموفق بود.")
                    }.onFailure { e -> reportChatMessage(e.message ?: "ثبت واکنش ناموفق بود.") }
                    val updated = runCatching { repository.getReactions(actionTarget.id, userId) }.getOrDefault(emptyList())
                    reactions = reactions + (actionTarget.id to updated)
                }
                selectedMessage = null
            },
            onReport = {
                scope.launch { runCatching { repository.reportUser(userId, it.senderId, it.id, "گزارش پیام") } }
                selectedMessage = null
                reportChatMessage("گزارش پیام ثبت شد.")
            }
        )
    }

    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("زمان‌بندی ارسال پیام") },
            text = {
                Column {
                    Text("پیام پس از این مدت، حتی اگر برنامه بسته باشد، ارسال می‌شود.")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = scheduleDelayMinutes,
                        onValueChange = { value -> scheduleDelayMinutes = value.filter(Char::isDigit).take(4) },
                        label = { Text("چند دقیقه دیگر؟") },
                        singleLine = true
                    )
                    Text("حداکثر ۳۰ روز", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val minutes = scheduleDelayMinutes.toLongOrNull()
                    if (minutes == null || minutes !in 1..43200) {
                        reportChatMessage("زمان باید بین ۱ دقیقه تا ۳۰ روز باشد.")
                    } else {
                        val scheduledAt = Instant.now().plusSeconds(minutes * 60).toString()
                        val body = messageText
                        scope.launch {
                            busy = true
                            runCatching {
                                repository.scheduleText(
                                    item.conversation.id,
                                    body,
                                    scheduledAt,
                                    replyTo?.id,
                                    messageTtlSeconds.takeIf { it > 0L }
                                )
                            }.onSuccess {
                                messageText = ""
                                messageSelection = TextRange(0)
                                replyTo = null
                                draftPreferences.edit().remove(draftKey).apply()
                                showScheduleDialog = false
                                reportChatMessage("پیام برای ${minutes} دقیقهٔ دیگر زمان‌بندی شد.")
                            }.onFailure { reportChatMessage(it.message ?: "زمان‌بندی پیام انجام نشد.") }
                            busy = false
                        }
                    }
                }, enabled = !busy && messageText.isNotBlank()) { Text("زمان‌بندی") }
            },
            dismissButton = {
                Row {
                    if (item.conversation.conversationType == "direct") TextButton(enabled = !busy && messageText.isNotBlank(), onClick = {
                        val body = messageText
                        scope.launch {
                            busy = true
                            runCatching { repository.scheduleWhenOnline(item.conversation.id, body, replyTo?.id, messageTtlSeconds.takeIf { it > 0L }) }
                                .onSuccess {
                                    messageText = ""
                                    messageSelection = TextRange(0)
                                    replyTo = null
                                    draftPreferences.edit().remove(draftKey).apply()
                                    showScheduleDialog = false
                                    reportChatMessage("پیام هنگام آنلاین‌شدن مخاطب ارسال می‌شود.")
                                }
                                .onFailure { reportChatMessage(it.message ?: "ثبت ارسال هنگام آنلاین‌شدن ناموفق بود.") }
                            busy = false
                        }
                    }) { Text("هنگام آنلاین‌شدن") }
                    TextButton(onClick = { showScheduleDialog = false }) { Text("انصراف") }
                }
            }
        )
    }

    if (pendingMediaUri != null) {
        val previewUri = pendingMediaUri!!
        val previewMime = pendingMediaMime
        AlertDialog(
            onDismissRequest = { pendingMediaUri = null },
            title = { Text(if (previewMime.startsWith("video/")) "ارسال ویدئو" else "ارسال تصویر") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (previewMime.startsWith("image/")) {
                        AMZAnimatedImage(
                            model = previewUri,
                            contentDescription = "پیش‌نمایش تصویر",
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                    } else {
                        Surface(
                            Modifier.fillMaxWidth().height(130.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PlayCircleFilled, "ویدئو", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(58.dp))
                            }
                        }
                    }
                    Text(pendingMediaName, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    OutlinedTextField(
                        value = pendingMediaCaption,
                        onValueChange = { pendingMediaCaption = it.take(1000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("توضیح (اختیاری)") },
                        minLines = 2,
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    enqueueAttachment(previewUri, pendingMediaCaption, requestCaption = false)
                    pendingMediaUri = null
                    pendingMediaCaption = ""
                }) { Text("ارسال") }
            },
            dismissButton = { TextButton(onClick = { pendingMediaUri = null }) { Text("لغو") } }
        )
    }

    if (showStickerPicker) StickerPickerDialog(
        onSelect = { sticker ->
            showStickerPicker = false
            scope.launch {
                runCatching { repository.sendSticker(item.conversation.id, userId, sticker, activeTopicId) }
                    .onSuccess { refresh(); onChanged() }
                    .onFailure { reportChatMessage(it.message ?: "ارسال استیکر ناموفق بود.") }
            }
        },
        onDismiss = { showStickerPicker = false }
    )

    if (showCreatePollDialog) {
        CreatePollDialog(
            onDismiss = { showCreatePollDialog = false },
            onCreate = { question, options, allowMultiple, quiz, correctPosition, explanation ->
                scope.launch {
                    busy = true
                    runCatching {
                        if (quiz) repository.createMessageQuiz(item.conversation.id, question, options, correctPosition, explanation, activeTopicId) else repository.createMessagePoll(item.conversation.id, question, options, allowMultiple, activeTopicId)
                    }.onSuccess {
                        showCreatePollDialog = false
                        refresh()
                        onChanged()
                    }.onFailure { reportChatMessage(it.message ?: "ساخت نظرسنجی ناموفق بود.") }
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
                                Text(messengerMessageTime(entry.editedAt), color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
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

    if (showTopicsDialog) {
        ConversationTopicsDialog(
            repository = repository,
            conversationId = item.conversation.id,
            canManage = canManageGroupTopics,
            onSelect = { topic -> activeTopicId = topic?.id; activeTopicName = topic?.name; showTopicsDialog = false },
            onDismiss = { showTopicsDialog = false },
            onError = reportChatMessage
        )
    }
    if (showJoinRequests) JoinRequestsDialog(repository, item.conversation.id, { showJoinRequests = false }, onChanged, reportChatMessage)
    if (showAttachmentTransfers) AttachmentTransfersDialog({ showAttachmentTransfers = false }, reportChatMessage)
    if (showChannelAnalytics) ChannelAnalyticsDialog(repository, item.conversation.id, { showChannelAnalytics = false }, reportChatMessage)

    if (showScheduledList) {
        ScheduledMessagesDialog(repository, item.conversation.id, { showScheduledList = false }, reportChatMessage)
    }

    if (showPeerProfile) {
        if (peerProfile != null) {
            val person = peerProfile!!
            val canShowPhoto = person.profilePhotoVisibility == "everyone" || (person.profilePhotoVisibility == "contacts" && directPeerId != null)
            val canShowLastSeen = person.lastSeenVisibility == "everyone" || (person.lastSeenVisibility == "contacts" && directPeerId != null)
            MessengerPeerProfileDialog(profile = person, photos = peerPhotos, showPhoto = canShowPhoto, lastSeen = if (canShowLastSeen) messengerLastSeen(person.lastSeenAt) else "مخفی‌شده",
                onCopyUsername = { clipboard.setText(AnnotatedString("@" + person.username)); reportChatMessage("شناسهٔ کاربر کپی شد.") },
                onDismiss = { showPeerProfile = false })
        } else AlertDialog(onDismissRequest = { showPeerProfile = false }, title = { Text("پروفایل مخاطب") },
            text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Text("در حال دریافت پروفایل...") } },
            confirmButton = { TextButton(onClick = { showPeerProfile = false }) { Text("بستن") } })
    }
    if (showMembers) {
        ConversationMembersDialog(item, repository, userId, { showMembers = false }, reportChatMessage, onChanged)
    }

    if (showConversationSettings) {
        ConversationSettingsDialog(
            item = item,
            repository = repository,
            userId = userId,
            canEdit = canManageGroupInfo || isChannelOwner,
            canManageMembers = canManageGroupMembers || isChannelOwner,
            canManageInvites = canManageGroupInvites || isChannelOwner,
            onChanged = onChanged,
            onError = reportChatMessage,
            onManageMembers = { showConversationSettings = false; showMembers = true },
            onDismiss = { showConversationSettings = false },
            onSave = { title, description, slowMode, requiresApproval, isPublic ->
                scope.launch {
                    runCatching {
                        if (canManageGroupInfo || isChannelOwner) {
                            repository.updateConversationMetadata(item.conversation.id, title, description, slowMode)
                        }
                        if (isGroupConversation) {
                            if (canManageGroupInfo) repository.setGroupVisibility(item.conversation.id, isPublic)
                            if (canManageGroupInvites) repository.setInviteApproval(item.conversation.id, requiresApproval)
                        }
                    }.onSuccess {
                        showConversationSettings = false
                        onChanged()
                        reportChatMessage("تنظیمات گفتگو ذخیره شد.")
                    }.onFailure { reportChatMessage(it.message ?: "ذخیره تنظیمات گفتگو ناموفق بود.") }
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
                    searchResults = runCatching { repository.searchMessages(item.conversation.id, searchText, userId) }.getOrDefault(emptyList())
                }
            },
            onDismiss = { showSearch = false }
        )
    }

    quickReactionMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { quickReactionMessage = null },
            title = { Text("واکنش سریع") },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("👍", "❤️", "😂", "🔥", "👏", "😮").forEach { emoji ->
                        TextButton(onClick = {
                            quickReactionMessage = null
                            scope.launch {
                                runCatching {
                                    if (!telegramChatGateway.toggleReaction(target.id, emoji)) error("ثبت واکنش ناموفق بود.")
                                }.onFailure { reportChatMessage(it.message ?: "ثبت واکنش ناموفق بود.") }
                                reactions = reactions + (target.id to runCatching { repository.getReactions(target.id, userId) }.getOrDefault(emptyList()))
                            }
                        }) { Text(emoji, fontSize = 21.sp) }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { replyTo = target; quickReactionMessage = null }) { Text("پاسخ") }
                    TextButton(onClick = { selectedMessage = target; quickReactionMessage = null }) { Text("بیشتر") }
                }
            },
            dismissButton = { TextButton(onClick = { quickReactionMessage = null }) { Text("بستن") } }
        )
    }

    if (showDeleteSelectedConfirm) {
        val selected = messages.filter { it.id in selectedMessageIds }
        val canDeleteEveryone = selected.isNotEmpty() && selected.all { message ->
            message.senderId == userId ||
                (isGroupConversation && canManageGroupMessages) ||
                (isChannelConversation && isChannelOwner)
        }
        AlertDialog(
            onDismissRequest = { showDeleteSelectedConfirm = false },
            title = { Text("حذف پیام‌های انتخاب‌شده") },
            text = { Text("برای حذف پیام‌ها مشخص کن فقط از گفتگوی خودت پاک شوند یا برای همه حذف شوند.") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        showDeleteSelectedConfirm = false
                        animateDeleteMessages(selected, forEveryone = false)
                        selectedMessageIds = emptySet()
                    }) { Text("فقط من") }
                    if (canDeleteEveryone) TextButton(onClick = {
                        showDeleteSelectedConfirm = false
                        scope.launch {
                            animateDeleteMessages(selected, forEveryone = true)
                            selectedMessageIds = emptySet()
                        }
                    }) { Text("برای همه") }
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteSelectedConfirm = false }) { Text("انصراف") } }
        )
    }

    if (showHistoryDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showHistoryDeleteConfirm = false },
            title = { Text("پاک‌کردن تاریخچه") },
            text = { Text("تاریخچهٔ این گفتگو از کدام طرف پاک شود؟") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        showHistoryDeleteConfirm = false
                        scope.launch {
                            runCatching { repository.clearConversationHistoryForMe(item.conversation.id) }
                                .onSuccess { refresh(); reportChatMessage("تاریخچه فقط برای شما پاک شد.") }
                                .onFailure { reportChatMessage(it.message ?: "پاک‌کردن تاریخچه ناموفق بود.") }
                        }
                    }) { Text("فقط من") }
                    if (item.conversation.conversationType == "direct") TextButton(onClick = {
                        showHistoryDeleteConfirm = false
                        scope.launch {
                            runCatching { repository.clearDirectHistoryForEveryone(item.conversation.id) }
                                .onSuccess { refresh(); reportChatMessage("تاریخچه برای هر دو طرف پاک شد.") }
                                .onFailure { reportChatMessage(it.message ?: "پاک‌کردن تاریخچه ناموفق بود.") }
                        }
                    }) { Text("هر دو طرف") }
                }
            },
            dismissButton = { TextButton(onClick = { showHistoryDeleteConfirm = false }) { Text("انصراف") } }
        )
    }

    if (showChatDeleteConfirm) {
        val isDirect = isDirectConversation
        val canDeleteAll = isDirect || canDeleteConversationForEveryone
        val kind = if (isChannelConversation) "کانال" else "گروه"
        AlertDialog(
            onDismissRequest = { showChatDeleteConfirm = false },
            title = { Text(if (isDirect) "حذف گفتگوی خصوصی" else if (canDeleteAll) "حذف $kind" else "ترک $kind") },
            text = {
                Text(
                    when {
                        isDirect -> "گفتگو فقط از حساب تو حذف شود یا برای هر دو طرف پاک شود؟"
                        canDeleteAll -> "این $kind به‌طور کامل برای همهٔ اعضا حذف می‌شود. این عملیات قابل بازگشت نیست."
                        else -> "با تأیید، از این $kind خارج می‌شوی و گفتگو از فهرست تو حذف می‌شود."
                    }
                )
            },
            confirmButton = {
                if (isDirect) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            showChatDeleteConfirm = false
                            scope.launch {
                                runCatching { repository.deleteDirectChatForMe(item.conversation.id) }
                                    .onSuccess { onChanged(); onBack() }
                                    .onFailure { reportChatMessage(it.message ?: "حذف گفتگو ناموفق بود.") }
                            }
                        }) { Text("حذف برای من") }
                        TextButton(onClick = {
                            showChatDeleteConfirm = false
                            scope.launch {
                                runCatching { repository.deleteDirectChatForEveryone(item.conversation.id) }
                                    .onSuccess { onChanged(); onBack() }
                                    .onFailure { reportChatMessage(it.message ?: "حذف گفتگو ناموفق بود.") }
                            }
                        }) { Text("حذف برای هر دو", color = MaterialTheme.colorScheme.error) }
                    }
                } else {
                    TextButton(onClick = {
                        showChatDeleteConfirm = false
                        scope.launch {
                            runCatching {
                                if (canDeleteAll) repository.deleteGroupChannelForEveryone(item.conversation.id)
                                else repository.leaveConversation(item.conversation.id, userId)
                            }.onSuccess { onChanged(); onBack() }
                                .onFailure { reportChatMessage(it.message ?: "حذف گفتگو ناموفق بود.") }
                        }
                    }) {
                        Text(
                            if (canDeleteAll) "حذف کامل برای همه" else "ترک و حذف از فهرست",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showChatDeleteConfirm = false }) { Text("انصراف") } }
        )
    }

    if (forwardingMessage != null) {
        ForwardMessageDialog(
            message = forwardingMessage!!,
            chats = allConversations,
            repo = repository,
            userId = userId,
            onDismiss = { forwardingMessage = null },
            onDone = {
                forwardingMessage = null
                scope.launch { refresh() }
                reportChatMessage("پیام فوروارد شد.")
            },
            onError = reportChatMessage
        )
    }

    if (showSharedMediaGallery) {
        MessengerSharedMediaGallery(
            messages = messages,
            repository = repository,
            onDismiss = { showSharedMediaGallery = false },
            onLoadOlder = { beforeCreatedAt ->
                val accumulated = mutableListOf<ChatMessage>()
                var cursor = beforeCreatedAt
                var exhausted = false
                var pages = 0
                // Search older message pages until media is found or history ends.
                while (accumulated.none {
                    it.attachmentPath != null && it.messageType in setOf("image", "gif", "video")
                } && !exhausted && pages < 8) {
                    val page = repository.getOlderMessages(item.conversation.id, userId, cursor, 50)
                    if (page.isEmpty()) {
                        exhausted = true
                    } else {
                        accumulated += page
                        cursor = page.first().createdAt
                        exhausted = page.size < 50
                    }
                    pages++
                }
                accumulated
            },
            onSelect = { mediaMessage, mediaUrl, mediaItems ->
                selectedGalleryItems = mediaItems
                selectedGalleryIndex = mediaItems.indexOfFirst { it.id == mediaMessage.id }
                selectedGalleryMedia = mediaMessage to mediaUrl
                showSharedMediaGallery = false
            }
        )
    }
    selectedGalleryMedia?.let { (mediaMessage, mediaUrl) ->
        MessengerMediaViewer(
            url = mediaUrl,
            isVideo = mediaMessage.messageType == "video",
            caption = mediaMessage.body.takeIf {
                it.isNotBlank() && it !in setOf("تصویر", "ویدئو")
            }.orEmpty(),
            fileName = mediaMessage.attachmentName ?: if (mediaMessage.messageType == "video") "video.mp4" else "image",
            onDismiss = { selectedGalleryMedia = null },
            onPrevious = {
                val target = selectedGalleryIndex - 1
                if (target >= 0) scope.launch {
                    val nextMessage = selectedGalleryItems[target]
                    val nextUrl = runCatching { repository.getAttachmentUrl(nextMessage.attachmentPath.orEmpty()) }.getOrNull()
                    if (nextUrl != null) {
                        selectedGalleryIndex = target
                        selectedGalleryMedia = nextMessage to nextUrl
                    }
                }
            },
            onNext = {
                val target = selectedGalleryIndex + 1
                if (target in selectedGalleryItems.indices) scope.launch {
                    val nextMessage = selectedGalleryItems[target]
                    val nextUrl = runCatching { repository.getAttachmentUrl(nextMessage.attachmentPath.orEmpty()) }.getOrNull()
                    if (nextUrl != null) {
                        selectedGalleryIndex = target
                        selectedGalleryMedia = nextMessage to nextUrl
                    }
                }
            },
            onDownload = {
                downloadAttachment(
                    context,
                    mediaUrl,
                    mediaMessage.attachmentName ?: if (mediaMessage.messageType == "video") "video.mp4" else "image.jpg"
                )
            }
        )
    }

    Scaffold(
        containerColor = MessengerChatStyleState.wallpaperColor(),
        snackbarHost = { SnackbarHost(chatSnackbarHostState) },
        topBar = {
            TopAppBar(
                // Keep the full Material app-bar height; 56dp compressed the header on IME resize.
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                title = {
                    if (selectedMessageIds.isNotEmpty()) {
                        Text("${selectedMessageIds.size} پیام انتخاب‌شده", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    } else {
                        val canShowPeerPhoto = peerProfile?.let { it.profilePhotoVisibility == "everyone" || (it.profilePhotoVisibility == "contacts" && directPeerId != null) } ?: false
                        val canShowPeerLastSeen = peerProfile?.let { it.lastSeenVisibility == "everyone" || (it.lastSeenVisibility == "contacts" && directPeerId != null) } ?: false
                        val canSeePeerTyping = item.conversation.conversationType == "group" ||
                            (peerProfile?.typingVisibility == "everyone" ||
                                (peerProfile?.typingVisibility == "contacts" && item.conversation.conversationType == "direct"))

                        val typingPresence = if (canSeePeerTyping) presenceByUser.values.firstOrNull {
                            it.userId != userId && it.typing && (directPeerId == null || it.userId == directPeerId)
                        } else null
                        val fallbackTyping = if (canSeePeerTyping) fallbackTypingUsers.firstOrNull {
                            directPeerId == null || it.userId == directPeerId
                        } else null
                        val peerTyping = typingPresence != null || fallbackTyping != null
                        val recentPeerHeartbeat = peerProfile?.lastSeenAt?.let { timestamp ->
            runCatching {
                val lastSeenMillis = Instant.parse(timestamp).toEpochMilli()
                System.currentTimeMillis() - lastSeenMillis in 0..90_000L
            }.getOrDefault(false)
        } == true
        val peerOnline = directPeerId != null && canShowPeerLastSeen &&
            (presenceByUser.values.any { it.userId == directPeerId } ||
                GlobalPresenceStore.isOnline(directPeerId) || recentPeerHeartbeat)
                        val onlineGroupMembers = presenceByUser.values.map { it.userId }.filter { it != userId }.distinct().size
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .clickable {
                                    if (directPeerId != null) showPeerProfile = true
                                    else showConversationSettings = true
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val headerAvatarUrl = if (directPeerId == null) item.avatarUrl
                                else if (canShowPeerPhoto) (peerProfile?.avatarUrl ?: item.avatarUrl) else null
                            TelegramChatHeaderAvatar(headerAvatarUrl, item.title, 42, online = peerOnline && canShowPeerLastSeen)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    modifier = Modifier.fillMaxWidth(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    when {
                                        connectionStatus != "Rozhinagram" -> "Connecting…"
                                        directPeerId != null && directBlockState == 1 -> "شما توسط ${item.title} بلاک شده‌اید"
                                        directPeerId != null && directBlockState == 2 -> "این مخاطب توسط شما بلاک شده است"
                                        isChannelConversation -> if (item.conversation.isPublic) "کانال عمومی" else "کانال خصوصی"
                                        peerTyping -> if (directPeerId == null) "${typingPresence?.displayName ?: fallbackTyping?.displayName ?: "یکی از اعضا"} در حال نوشتن..." else "در حال نوشتن..."
                                        directPeerId == null && item.conversation.conversationType == "group" -> "${onlineGroupMembers} نفر آنلاین • ${item.subtitle}"
                                        peerOnline && canShowPeerLastSeen -> "آنلاین"
                                        canShowPeerLastSeen -> messengerLastSeen(peerProfile?.lastSeenAt)
                                        directPeerId != null -> "آخرین بازدید مخفی است"
                                        else -> item.subtitle
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = when {
                                        connectionStatus != "Rozhinagram" -> MaterialTheme.colorScheme.error
                                        peerTyping -> Color(0xFF4CAF83)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedMessageIds.isNotEmpty()) selectedMessageIds = emptySet() else onBack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", tint = MaterialTheme.colorScheme.primary) }
                },
                actions = {
                    if (selectedMessageIds.isNotEmpty()) {
                        IconButton(onClick = {
                            val copied = messages.filter { it.id in selectedMessageIds }.joinToString("\n") { it.body }
                            clipboard.setText(AnnotatedString(copied))
                            selectedMessageIds = emptySet()
                            reportChatMessage("متن پیام‌های انتخاب‌شده کپی شد.")
                        }) { Icon(Icons.Filled.ContentCopy, "کپی پیام‌ها", tint = MaterialTheme.colorScheme.primary) }
                        IconButton(onClick = {
                            messages.firstOrNull { it.id in selectedMessageIds }?.let { replyTo = it }
                            selectedMessageIds = emptySet()
                        }) { Icon(Icons.AutoMirrored.Filled.Reply, "پاسخ", tint = MaterialTheme.colorScheme.primary) }
                        IconButton(onClick = {
                            messages.firstOrNull { it.id in selectedMessageIds }?.let { forwardingMessage = it }
                            selectedMessageIds = emptySet()
                        }) { Icon(Icons.Filled.Forward, "فوروارد", tint = MaterialTheme.colorScheme.primary) }
                        IconButton(onClick = { showDeleteSelectedConfirm = true }) { Icon(Icons.Filled.DeleteOutline, "حذف", tint = MaterialTheme.colorScheme.error) }
                        IconButton(onClick = { selectedMessageIds = emptySet() }) { Icon(Icons.Filled.Close, "لغو انتخاب", tint = MaterialTheme.colorScheme.primary) }
                    } else {
                    if (item.conversation.conversationType != "direct") IconButton(onClick = { showMembers = true }) { Icon(Icons.Filled.Group, "اعضای گفتگو", tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = { showSearch = true }) { Icon(Icons.Filled.Search, "جستجو", tint = MaterialTheme.colorScheme.primary) }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "بیشتر", tint = MaterialTheme.colorScheme.primary) }
                        DropdownMenu(menu, { menu = false }) {
                            if (messages.any { it.attachmentPath != null && it.messageType in setOf("image", "gif", "video") }) {
                                DropdownMenuItem(
                                    text = { Text("رسانه‌های گفتگو") },
                                    leadingIcon = { Icon(Icons.Filled.Collections, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { menu = false; showSharedMediaGallery = true }
                                )
                            }
                            if (isGroupConversation) {
                                DropdownMenuItem(
                                    text = { Text("موضوعات گروه") },
                                    leadingIcon = { Icon(Icons.Filled.Forum, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { menu = false; showTopicsDialog = true }
                                )
                                if (canManageGroupMembers) DropdownMenuItem(
                                    text = { Text("درخواست‌های عضویت") },
                                    leadingIcon = { Icon(Icons.Filled.PersonAddAlt, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { menu = false; showJoinRequests = true }
                                )
                            }
                            if (isDirectConversation || isGroupConversation || isChannelOwner) {
                                DropdownMenuItem(
                                    text = { Text("پیام‌های زمان‌بندی‌شده") },
                                    leadingIcon = { Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { menu = false; showScheduledList = true }
                                )
                            }
                            if (isChannelOwner) DropdownMenuItem(
                                text = { Text("آمار کانال") },
                                leadingIcon = { Icon(Icons.Filled.Analytics, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { menu = false; showChannelAnalytics = true }
                            )
                            if (!isChannelConversation || isChannelOwner) DropdownMenuItem(
                                text = { Text("مدیریت انتقال فایل‌ها") },
                                leadingIcon = { Icon(Icons.Filled.CloudUpload, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { menu = false; showAttachmentTransfers = true }
                            )
                            if ((isGroupConversation && canManageGroupInvites) || isChannelOwner) {
                                DropdownMenuItem(
                                    text = { Text("ساخت لینک دعوت") },
                                    leadingIcon = { Icon(Icons.Filled.Link, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        menu = false
                                        scope.launch {
                                            runCatching { repository.createInvite(item.conversation.id) }
                                                .onSuccess { clipboard.setText(AnnotatedString("https://amz.chat/join/" + it)); reportChatMessage("لینک دعوت کپی شد.") }
                                                .onFailure { reportChatMessage(it.message ?: "ساخت لینک دعوت ناموفق بود.") }
                                        }
                                    }
                                )
                            }
                            if (!isDirectConversation) DropdownMenuItem(
                                text = { Text(if (isChannelConversation) "اطلاعات کانال" else "اطلاعات گروه") },
                                leadingIcon = { Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menu = false
                                    showConversationSettings = true
                                }
                            )
                            if (isDirectConversation) DropdownMenuItem(
                                text = { Text("پاک‌کردن تاریخچه") },
                                leadingIcon = { Icon(Icons.Filled.DeleteSweep, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { menu = false; showHistoryDeleteConfirm = true }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            isDirectConversation -> "حذف گفتگو"
                                            isGroupConversation && canDeleteConversationForEveryone -> "حذف کامل گروه"
                                            isChannelOwner -> "حذف کانال"
                                            isChannelConversation -> "ترک کانال"
                                            isGroupConversation -> "ترک گروه"
                                            else -> "حذف گفتگو"
                                        },
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; showChatDeleteConfirm = true }
                            )
                            DropdownMenuItem(
                                text = { Text(if (item.muted) "فعال‌کردن اعلان‌ها" else "بی‌صداکردن گفتگو") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsOff, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.setConversationPreference(item.conversation.id, userId, muted = !item.muted) }
                                            .onSuccess { onChanged() }
                                            .onFailure { reportChatMessage(it.message ?: "تغییر اعلان‌ها ناموفق بود.") }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("بایگانی گفتگو") },
                                leadingIcon = { Icon(Icons.Filled.Archive, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.setConversationPreference(item.conversation.id, userId, archived = true) }
                                        onChanged()
                                        onBack()
                                    }
                                }
                            )
                            if (isDirectConversation && item.peerId != null) DropdownMenuItem(
                                text = { Text("مسدودکردن کاربر") },
                                leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menu = false
                                    scope.launch {
                                        runCatching { repository.blockUser(userId, item.peerId) }
                                            .onSuccess { directBlockState = 2; reportChatMessage("این مخاطب مسدود شد.") }
                                            .onFailure { reportChatMessage(it.message ?: "مسدودسازی ناموفق بود.") }
                                    }
                                }
                            )
                        }                    }
                    }
                }
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                if (directPeerId != null && directBlockState != 0) {
                    Text(
                        if (directBlockState == 1) "شما توسط ${item.title} بلاک شده‌اید؛ امکان ارسال پیام وجود ندارد." else "این مخاطب توسط شما بلاک شده است؛ برای گفتگو ابتدا او را از بلاک خارج کنید.",
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                    if (directBlockState == 2) TextButton(onClick = {
                        scope.launch {
                            runCatching { repository.unblockUser(userId, directPeerId) }
                                .onSuccess { directBlockState = 0; reportChatMessage("بلاک کاربر برداشته شد.") }
                                .onFailure { reportChatMessage(it.message ?: "رفع بلاک ناموفق بود.") }
                        }
                    }) { Text("رفع مسدودیت") }
                } else if (isChannelConversation && !isChannelOwner) {
                    Text(
                        "فقط مالک کانال می‌تواند پست منتشر کند.",
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                } else {
                if (directBlockState == 0 && pendingOutboxCount > 0) {
                    Text(
                        "در صف ارسال: $pendingOutboxCount پیام • تلاش مجدد خودکار",
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.sp
                    )
                }
                if (directBlockState == 0 && replyTo != null) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(start = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text("پاسخ به پیام", color = Color(0xFF8DB9DC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(replyTo?.body.orEmpty(), maxLines = 1, fontSize = 12.sp)
                        }
                        IconButton(onClick = { replyTo = null }) {
                            Icon(Icons.Filled.Close, "لغو پاسخ", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                }

                if (directBlockState == 0 && messageTtlSeconds > 0L) {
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

                if (directBlockState == 0) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (emojiVisible || emojiPickerRequested) {
                            emojiVisible = false
                            emojiPickerRequested = false
                            focusManager.clearFocus(force = true)
                        } else {
                            emojiVisible = false
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            emojiPickerRequested = true
                        }
                    }) {
                        Icon(Icons.Outlined.Mood, "ایموجی", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides if (AMZLanguageState.isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl) {
                    OutlinedTextField(
                        value = TextFieldValue(text = messageText, selection = messageSelection),
                        onValueChange = {
                            messageText = it.text
                            messageSelection = it.selection
                            emojiVisible = false
                            emojiPickerRequested = false
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    emojiVisible = false
                                    emojiPickerRequested = false
                                }
                            },
                        placeholder = { Text("پیام\u200E...", fontSize = 14.sp) },
                        maxLines = 5,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            cursorColor = Color(0xFF8DB9DC)
                        )
                    )
                    }

                    Box {
                        IconButton(onClick = { attachmentMenuExpanded = true }) {
                            Icon(Icons.Outlined.AttachFile, "پیوست و امکانات", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        DropdownMenu(
                            expanded = attachmentMenuExpanded,
                            onDismissRequest = { attachmentMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("ارسال فایل") },
                                leadingIcon = { Icon(Icons.Outlined.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    attachmentPicker.launch(arrayOf("*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("انتخاب چند فایل") },
                                leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    multipleFilesPicker.launch(arrayOf("*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("انتخاب چند عکس و ویدئو") },
                                leadingIcon = { Icon(Icons.Outlined.Collections, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    multipleMediaPicker.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                        )
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ارسال تصویر") },
                                leadingIcon = { Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ارسال ویدئو") },
                                leadingIcon = { Icon(Icons.Filled.Videocam, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    videoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("نظرسنجی") },
                                leadingIcon = { Icon(Icons.Filled.Poll, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    showCreatePollDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("استیکرها") },
                                leadingIcon = { Icon(Icons.Outlined.Stars, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    showStickerPicker = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("زمان حذف خودکار") },
                                leadingIcon = { Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    attachmentMenuExpanded = false
                                    ttlMenuExpanded = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("زمان‌بندی ارسال") },
                                leadingIcon = { Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.primary) },
                                enabled = messageText.isNotBlank() && !busy,
                                onClick = {
                                    attachmentMenuExpanded = false
                                    showScheduleDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (silentNextMessage) "غیرفعال‌کردن ارسال بی‌صدا" else "ارسال بی‌صدا") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsOff, null, tint = MaterialTheme.colorScheme.primary) },
                                enabled = messageText.isNotBlank() && !busy,
                                onClick = {
                                    silentNextMessage = !silentNextMessage
                                    attachmentMenuExpanded = false
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = ttlMenuExpanded,
                            onDismissRequest = { ttlMenuExpanded = false }
                        ) {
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

                    IconButton(
                        enabled = !busy,
                        onClick = {
                            if (messageText.isNotBlank()) {
                                val text = messageText.trim()
                                val pending = PendingOutgoingMessage(
                                    clientMessageId = UUID.randomUUID().toString(),
                                    conversationId = item.conversation.id,
                                    senderId = userId,
                                    body = text,
                                    replyTo = replyTo?.id,
                                    ttlSeconds = messageTtlSeconds.takeIf { it > 0L },
                                    silent = silentNextMessage,
                                    topicId = activeTopicId
                                )
                                activeSendingMessages = activeSendingMessages + pending
                                autoScrollToLatest = true
                                messageText = ""
                                messageSelection = TextRange(0)
                                silentNextMessage = false
                                busy = true
                                scope.launch {
                                    var confirmedSent = false
                                    try {
                                        val sendError = try {
                                            when (val result = telegramChatGateway.sendText(
                                                conversationId = pending.conversationId,
                                                text = pending.body,
                                                replyToMessageId = pending.replyTo,
                                                clientMessageId = pending.clientMessageId,
                                                ttlSeconds = pending.ttlSeconds,
                                                silent = pending.silent,
                                                topicId = pending.topicId
                                            )) {
                                                is com.amz.messenger.telegramport.TelegramPortSendResult.Sent -> null
                                                is com.amz.messenger.telegramport.TelegramPortSendResult.Rejected -> IllegalStateException(result.reason)
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            error
                                        }

                                        // Do not remove the optimistic bubble on acknowledgement.
                                        // refresh() removes it only after the server row is visible.

                                        if (sendError != null) {
                                            val queued = runCatching { outbox.enqueue(pending) }
                                            if (queued.isSuccess) {
                                                pendingOutboxMessages = outbox.pendingFor(item.conversation.id)
                                                pendingOutboxCount = pendingOutboxMessages.size
                                                Log.w("AMZ-Chat", "Message queued after send failure", sendError)
                                                reportChatMessage("پیام در صف ارسال ذخیره شد و با وصل‌شدن اینترنت دوباره ارسال می‌شود.")
                                            } else {
                                                Log.e("AMZ-Chat", "Could not persist failed outgoing message", queued.exceptionOrNull())
                                                activeSendingMessages = activeSendingMessages + pending
                                                reportChatMessage("ارسال پیام ناموفق بود؛ لطفاً دوباره تلاش کن.")
                                            }
                                        } else {
                                            confirmedSent = true
                                            replyTo = null
                                            runCatching { draftPreferences.edit().remove(draftKey).apply() }
                                            scope.launch { runCatching { refresh() } }
                                            scope.launch { runCatching { onChanged() } }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Throwable) {
                                        Log.e("AMZ-Chat", "Unexpected error in outgoing message flow", error)
                                        if (!confirmedSent) {
                                            val queued = runCatching { outbox.enqueue(pending) }
                                            if (queued.isSuccess) {
                                                activeSendingMessages = activeSendingMessages.filterNot {
                                                    it.clientMessageId == pending.clientMessageId
                                                }
                                                pendingOutboxMessages = outbox.pendingFor(item.conversation.id)
                                                pendingOutboxCount = pendingOutboxMessages.size
                                                reportChatMessage("پیام در صف ارسال ذخیره شد و دوباره تلاش می‌شود.")
                                            } else {
                                                activeSendingMessages = activeSendingMessages + pending
                                                reportChatMessage("ارسال پیام کامل نشد؛ پیام در همین صفحه نگه داشته شده است.")
                                            }
                                        }
                                    } finally {
                                        busy = false
                                    }
                                }
                            } else {
                                if (!recording) {
                                    if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                        audioPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        startVoiceRecording(context, reportChatMessage) {
                                            voiceRecorder = it
                                            recording = true
                                        }
                                    }
                                } else {
                                    val completedRecorder = voiceRecorder
                                    val file = completedRecorder?.stop()
                                    val audioWaveform = completedRecorder?.waveform
                                    voiceRecorder = null
                                    recording = false
                                    if (file != null) {
                                        runCatching {
                                            telegramMediaGateway.enqueue(
                                                com.amz.messenger.telegramport.TelegramPortMediaRequest(
                                                    uri = android.net.Uri.fromFile(file),
                                                    conversationId = item.conversation.id,
                                                    userId = userId,
                                                    fileName = "voice.m4a",
                                                    ttlSeconds = messageTtlSeconds.takeIf { it > 0L },
                                                    topicId = activeTopicId,
                                                    mimeType = "audio/mp4",
                                                    waveform = audioWaveform
                                                )
                                            )
                                        }.onSuccess {
                                            conversationTransfers = telegramMediaGateway.transfers(conversationId = item.conversation.id, userId = userId)
                                            autoScrollToLatest = true
                                            reportChatMessage("پیام صوتی به گفتگو اضافه شد و در حال ارسال است.")
                                        }.onFailure {
                                            reportChatMessage(it.message ?: "ثبت پیام صوتی برای ارسال ناموفق بود.")
                                            file.delete()
                                        }
                                    } else {
                                        reportChatMessage("ضبط ویس خیلی کوتاه بود یا ضبط صدا با خطا روبه‌رو شد. دوباره تلاش کن.")
                                    }
                                }
                            }
                        }
                    ) {
                        if (messageText.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.Send, "ارسال", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        } else {
                            Icon(
                                if (recording) Icons.Filled.Stop else Icons.Outlined.Mic,
                                if (recording) "پایان ضبط" else "ضبط پیام صوتی",
                                tint = if (recording) MaterialTheme.colorScheme.error else Color(0xFF8FA9BF),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                }
                AnimatedVisibility(emojiVisible) {
                    MessengerEmojiPicker({ emoji ->
                        // Match Telegram-style composer behavior: chosen emoji is appended
                        // after the current draft instead of being inserted at an old cursor.
                        val updated = messageText + emoji
                        messageText = updated
                        messageSelection = TextRange(updated.length)
                        draftPreferences.edit().putString(draftKey, updated).apply()
                    }, {
                        emojiVisible = false
                    })
                }
                conversationTransfers.filter { it.rawState in setOf("queued", "uploading", "retrying", "paused") }.take(2).forEach { transfer ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CloudUpload, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(transfer.fileName, modifier = Modifier.weight(1f), maxLines = 1, fontSize = 11.sp)
                            Text(transfer.progress.toString() + "٪", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        LinearProgressIndicator(
                            progress = { transfer.progress / 100f },
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                        if (transfer.totalBytes > 0L) {
                            Text(
                                "${transfer.uploadedBytes / 1024} / ${transfer.totalBytes / 1024} KB",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (recording) {
                    Text(
                        "در حال ضبط پیام صوتی؛ برای پایان و ارسال دوباره لمس کن.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 10.sp
                    )
                }
                voiceUploadProgress?.let { (sent, total) ->
                    val fraction = if (total > 0L) (sent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("در حال ارسال پیام صوتی: ${(fraction * 100).toInt()}٪", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(3.dp))
                    }
                }
                }
            }
        },
    ) { padding ->
        if (displayedMessages.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(padding)
                    .rozhinagramDoodleWallpaper(MessengerChatStyleState.wallpaperColor())
            ) {
                MessengerEmpty(
                    if (activeTopicName == null) "گفتگو شروع نشده" else "موضوع خالی است",
                    if (activeTopicName == null) "اولین پیام را بفرست." else "در این موضوع هنوز پیامی نیست."
                )
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (activeTopicName != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("موضوع: " + activeTopicName, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { activeTopicId = null; activeTopicName = null }) { Text("نمایش همه") }
                    }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                        .rozhinagramDoodleWallpaper(MessengerChatStyleState.wallpaperColor()),
                    factory = { context ->
                        com.amz.messenger.telegramport.TelegramChatRecyclerHost(context).also { chatRecyclerHost = it }
                    },
                    update = { host ->
                        chatRecyclerHost = host
                        host.setPadding(0, (9 * host.resources.displayMetrics.density).toInt(), 0, (9 * host.resources.displayMetrics.density).toInt())
                        host.onNearTop = { firstVisible, offsetPx ->
                            if (
                                firstVisible <= 1 && messages.isNotEmpty() && hasOlderMessages &&
                                !loadingOlderMessages && initialMessageId == null
                            ) {
                                loadingOlderMessages = true
                                scope.launch {
                                    try {
                                        val cursor = messages.firstOrNull()?.createdAt
                                        if (cursor == null) {
                                            hasOlderMessages = false
                                        } else {
                                            val older = runCatching {
                                                repository.getOlderMessages(item.conversation.id, userId, cursor, 50)
                                            }.getOrDefault(emptyList())
                                            if (older.isEmpty()) {
                                                hasOlderMessages = false
                                            } else {
                                                val distinct = older.filterNot { old -> messages.any { it.id == old.id } }
                                                if (distinct.isEmpty()) {
                                                    hasOlderMessages = false
                                                } else {
                                                    messages = (distinct + messages).distinctBy { it.id }
                                                    pendingRestorePosition = (firstVisible + distinct.size) to offsetPx
                                                    runCatching {
                                                        withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                            encryptedMessageCache.write(userId, item.conversation.id, messages)
                                                        }
                                                    }.onFailure { Log.w("AMZ-Chat", "Could not update offline cache after history paging", it) }
                                                    if (distinct.size < 50) hasOlderMessages = false
                                                }
                                            }
                                        }
                                    } finally {
                                        loadingOlderMessages = false
                                    }
                                }
                            }
                        }
                        host.submitMessages(
                            messages = telegramPortMessages,
                            scrollToLatest = autoScrollToLatest && initialMessageId == null,
                            jumpToMessageId = initialMessageId,
                            restorePosition = pendingRestorePosition,
                            onRestoreApplied = { pendingRestorePosition = null },
                            parentCompositionContext = chatParentCompositionContext,
                            renderItem = { portMessage, portIndex ->
                                val index = displayedMessages.indexOfFirst { it.id == portMessage.id }
                                val message = displayedMessages.getOrNull(index)
                                if (message != null && index >= 0) Column(Modifier.fillMaxWidth()) {
                                    if (index == 0 || messengerDateKey(displayedMessages[index - 1].createdAt) != messengerDateKey(message.createdAt)) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = RoundedCornerShape(20.dp)
                                            ) {
                                                Text(
                                                    messengerDateLabel(message.createdAt),
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Box {
                                        MessengerMessageBubble(
                                            message = message,
                                            replyPreview = message.replyTo?.let { replyPreviews[it] },
                                            userId = userId,
                                            repository = repository,
                                            reactions = reactions,
                                            messageStatus = if (localPendingMessages.any { it.id == message.id } || message.id in pendingTransferById) {
                                                MessageDeliveryStatus.SENDING
                                            } else {
                                                MessageStatusStore.status(message.id, messageStatuses[message.id] ?: MessageDeliveryStatus.SENT)
                                            },
                                            groupFirst = index == 0 ||
                                                displayedMessages[index - 1].senderId != message.senderId ||
                                                messengerDateKey(displayedMessages[index - 1].createdAt) != messengerDateKey(message.createdAt),
                                            groupLast = index == displayedMessages.lastIndex ||
                                                displayedMessages[index + 1].senderId != message.senderId ||
                                                messengerDateKey(displayedMessages[index + 1].createdAt) != messengerDateKey(message.createdAt),
                                            pollState = pollStates[message.id],
                                            selected = message.id in selectedMessageIds,
                                            powdering = message.id in powderingMessageIds,
                                            onReply = { replyTo = it; selectedMessage = null },
                                            onClick = {
                                                if (selectedMessageIds.isNotEmpty()) toggleMessageSelection(message.id)
                                                else quickReactionMessage = message
                                            },
                                            onLongClick = {
                                                selectedMessageIds = if (message.id in selectedMessageIds) selectedMessageIds - message.id else selectedMessageIds + message.id
                                            },
                                            onPollVote = { optionId ->
                                                scope.launch {
                                                    runCatching { repository.voteInPoll(message.id, optionId, userId) }
                                                        .onFailure { reportChatMessage(it.message ?: "ثبت رأی ناموفق بود.") }
                                                    repository.getPollState(message.id, userId)?.let { updated ->
                                                        pollStates = pollStates + (message.id to updated)
                                                    }
                                                }
                                            },
                                            onReaction = { emoji ->
                                                scope.launch {
                                                    runCatching {
                                                        if (!telegramChatGateway.toggleReaction(message.id, emoji)) error("ثبت واکنش ناموفق بود.")
                                                    }.onFailure { reportChatMessage(it.message ?: "ثبت واکنش ناموفق بود.") }
                                                    reactions = reactions + (message.id to runCatching { repository.getReactions(message.id, userId) }.getOrDefault(emptyList()))
                                                }
                                            },
                                            attachmentTransfer = pendingTransferById[message.id],
                                            senderDisplayName = chatMemberProfiles[message.senderId]?.displayName,
                                            senderAvatarUrl = chatMemberProfiles[message.senderId]
                                                ?.takeIf { it.profilePhotoVisibility == "everyone" }?.avatarUrl,
                                            showGroupAvatar = isGroupConversation && message.senderId != userId &&
                                                (index == displayedMessages.lastIndex ||
                                                    displayedMessages[index + 1].senderId != message.senderId ||
                                                    messengerDateKey(displayedMessages[index + 1].createdAt) != messengerDateKey(message.createdAt))
                                        )
                                    }
                                }
                            }
                        )
                        if (autoScrollToLatest && initialMessageId == null && telegramPortMessages.isNotEmpty()) {
                            autoScrollToLatest = false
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
    canDeleteForEveryone: Boolean,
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
                Text(message.body, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MessengerChatStyleState.messageFontSize.sp)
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
                } else {
                    MessageAction(Icons.Filled.Flag, "گزارش پیام", { onReport(message) }, MaterialTheme.colorScheme.error)
                }
                MessageAction(Icons.Filled.DeleteOutline, "حذف برای من", { onDeleteMe(message) })
                if (canDeleteForEveryone) {
                    MessageAction(Icons.Filled.DeleteForever, "حذف برای همه", { onDeleteAll(message) }, MaterialTheme.colorScheme.error)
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
private fun MessengerInlineAudioPlayer(url: String, sizeLabel: String, waveform: List<Int>? = null) {
    val context = LocalContext.current
    val mediaGateway = remember(context.applicationContext) {
        com.amz.messenger.telegramport.RozhinagramTelegramMediaGateway(context)
    }
    // Player listeners observe the shared Media3 instance; playback commands
    // are routed through the media port boundary.
    val player = remember(context.applicationContext) { MessengerAudioPlayback.player(context) }
    var isPlaying by remember(player) { mutableStateOf(false) }
    var position by remember(player) { mutableStateOf(0L) }
    var duration by remember(player) { mutableStateOf(0L) }
    var playbackError by remember(player) { mutableStateOf(false) }
    var isSeeking by remember(player) { mutableStateOf(false) }

    DisposableEffect(player, url) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing && MessengerAudioPlayback.isCurrent(url)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (MessengerAudioPlayback.isCurrent(url) &&
                    (state == Player.STATE_READY || state == Player.STATE_ENDED)
                ) {
                    duration = player.duration.takeIf { it > 0L } ?: 0L
                    if (state == Player.STATE_ENDED) position = duration
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (MessengerAudioPlayback.isCurrent(url)) {
                    isPlaying = player.isPlaying
                    duration = player.duration.takeIf { it > 0L } ?: 0L
                    position = player.currentPosition.coerceAtLeast(0L)
                    playbackError = false
                } else {
                    isPlaying = false
                    position = 0L
                    duration = 0L
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (MessengerAudioPlayback.isCurrent(url)) {
                    playbackError = true
                    isPlaying = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            // The shared player outlives individual lazy-list message cells.
            // Releasing it here would break playback when a row is recycled.
            player.removeListener(listener)
        }
    }

    LaunchedEffect(player, isPlaying, isSeeking, url) {
        while (isPlaying && !isSeeking && MessengerAudioPlayback.isCurrent(url)) {
            position = mediaGateway.voicePosition(url)
            duration = mediaGateway.voiceDuration(url).takeIf { it > 0L } ?: duration
            delay(250)
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            enabled = !playbackError,
            onClick = {
                if (player.isPlaying && MessengerAudioPlayback.isCurrent(url)) {
                    mediaGateway.pauseVoice(url)
                } else {
                    playbackError = false
                    mediaGateway.playVoice(url)
                }
            }
        ) {
            Icon(
                if (isPlaying) Icons.Filled.PauseCircleFilled else Icons.Filled.PlayCircleFilled,
                contentDescription = localizeUiText(if (isPlaying) "مکث پیام صوتی" else "پخش پیام صوتی"),
                tint = if (playbackError) MaterialTheme.colorScheme.error else Color(0xFF6ABBEF),
                modifier = Modifier.size(34.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(if (playbackError) "پخش این فایل ممکن نیست" else "پیام صوتی", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            if (duration > 0L) {
                val seekBarColors = MaterialTheme.colorScheme
                if (!waveform.isNullOrEmpty()) {
                    AndroidView(
                        factory = { viewContext ->
                            TelegramWaveformSeekBarView(viewContext).apply {
                                setWaveform(waveform.toIntArray())
                                setListener(object : TelegramWaveformSeekBarView.Listener {
                                    override fun onDragStarted() {
                                        isSeeking = true
                                    }

                                    override fun onProgressChanged(progress: Float) {
                                        position = (progress * duration).toLong().coerceIn(0L, duration)
                                    }

                                    override fun onDragFinished(progress: Float) {
                                        mediaGateway.seekVoice(url, (progress * duration).toLong().coerceIn(0L, duration))
                                        isSeeking = false
                                    }
                                })
                            }
                        },
                        update = { seekBar ->
                            seekBar.setColors(
                                Color(0xFF55A9E8).toArgb(),
                                seekBarColors.onSurfaceVariant.copy(alpha = 0.34f).toArgb()
                            )
                            if (!isSeeking) {
                                seekBar.setProgress(
                                    position.coerceIn(0L, duration).toFloat() / duration.toFloat()
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                    )
                } else {
                    AndroidView(
                        factory = { viewContext ->
                            TelegramSeekBarView(viewContext).apply {
                                setListener(object : TelegramSeekBarView.Listener {
                                    override fun onDragStarted() {
                                        isSeeking = true
                                    }

                                    override fun onProgressChanged(progress: Float) {
                                        position = (progress * duration).toLong().coerceIn(0L, duration)
                                    }

                                    override fun onDragFinished(progress: Float) {
                                        MessengerAudioPlayback.seekTo(url, (progress * duration).toLong().coerceIn(0L, duration))
                                        isSeeking = false
                                    }
                                })
                            }
                        },
                        update = { seekBar ->
                            seekBar.setColors(
                                seekBarColors.onSurfaceVariant.copy(alpha = 0.24f).toArgb(),
                                seekBarColors.onSurfaceVariant.copy(alpha = 0.42f).toArgb(),
                                Color(0xFF55A9E8).toArgb(),
                                seekBarColors.onSurface.toArgb(),
                                seekBarColors.onSurfaceVariant.copy(alpha = 0.24f).toArgb()
                            )
                            if (!isSeeking) {
                                seekBar.setProgress(
                                    position.coerceIn(0L, duration).toFloat() / duration.toFloat()
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(32.dp)
                    )
                }
            } else {
                Text(sizeLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (duration > 0L) "${messengerPlaybackTime(position)} / ${messengerPlaybackTime(duration)}" else sizeLabel,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(Icons.Filled.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                TextButton(onClick = {
                    context.findActivity()?.let { activity ->
                        runCatching {
                            activity.enterPictureInPictureMode(
                                PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                            )
                        }
                    }
                }) {
                    Icon(Icons.Filled.PictureInPictureAlt, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("تصویر در تصویر")
                }
            }
            TextButton(onClick = onClose) {
                Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text("بستن ویدئو")
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun downloadAttachment(context: android.content.Context, url: String, fileName: String) {
    runCatching { DownloadHistoryStore(context).enqueue(url, fileName) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessengerMessageBubble(
    message: ChatMessage,
    replyPreview: ChatMessage?,
    userId: String,
    repository: ChatRepository,
    reactions: Map<String, List<ReactionSummary>>,
    messageStatus: MessageDeliveryStatus,
    groupFirst: Boolean,
    groupLast: Boolean,
    selected: Boolean,
    powdering: Boolean,
    onReply: (ChatMessage) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    pollState: PollUiState?,
    onPollVote: (String) -> Unit,
    onReaction: (String) -> Unit,
    attachmentTransfer: com.amz.messenger.telegramport.TelegramPortMediaTransfer? = null,
    senderDisplayName: String? = null,
    senderAvatarUrl: String? = null,
    showGroupAvatar: Boolean = false
) {
    // Telegram removes deleted messages from the timeline; never render a tombstone.
    if (message.deletedAt != null) return
    val mine = message.senderId == userId
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val imageScope = rememberCoroutineScope()
    val emojiOnly =
        message.messageType == "sticker" || (message.messageType == "text" && isEmojiOnlyMessage(message.body))
    val inlineTextMetadata =
        message.messageType !in setOf("sticker", "poll", "image", "gif", "video", "voice", "file") &&
        !emojiOnly
    val maxBubbleWidth = (configuration.screenWidthDp.dp - 16.dp) * 0.80f
    var dragOffset by remember(message.id) { mutableFloatStateOf(0f) }
    val swipeScope = rememberCoroutineScope()
    val powderProgress by animateFloatAsState(
        targetValue = if (powdering) 1f else 0f,
        animationSpec = tween(durationMillis = 680, easing = TelegramEasings.easeInOutSine),
        label = "message-powder"
    )
    val timeColor = if (mine) Color(0xFFB7CDE0) else MaterialTheme.colorScheme.onSurfaceVariant
    // Telegram-style read receipts stay blue regardless of the app's selected theme color.
    val statusTextColor =
        if (messageStatus == MessageDeliveryStatus.READ) Color(0xFF63B8F4) else timeColor
    val bubbleShape = TelegramMessageBubbleShape(
        outgoing = mine,
        firstInGroup = groupFirst,
        lastInGroup = groupLast,
        hasTail = message.messageType !in setOf("image", "gif", "video", "voice", "file", "sticker")
    )
    val bubbleBaseColor = when {
        emojiOnly -> Color.Transparent
        mine -> MessengerChatStyleState.accentColor()
        else -> Color(0xFF182533)
    }
    var url by remember(message.attachmentPath) { mutableStateOf<String?>(null) }
    var imageLoading by remember(message.id) { mutableStateOf(false) }
    var imageFailed by remember(message.id) { mutableStateOf(false) }
    var showMediaViewer by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(message.attachmentPath) {
        if (message.attachmentPath != null) {
            url = runCatching { repository.getAttachmentUrl(message.attachmentPath) }.getOrNull()
            imageFailed = url == null
            imageLoading = url != null
        }
    }
    Column(
        Modifier.fillMaxWidth(),
        // Physical anchors are stable on both RTL and LTR system locales.
        horizontalAlignment = if (mine) PhysicalRightAlignment else PhysicalLeftAlignment
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
        ) {
        if (showGroupAvatar && !mine) {
            Box(Modifier.align(Alignment.BottomStart).padding(bottom = 4.dp)) {
                MessengerAvatar(
                    url = senderAvatarUrl,
                    name = senderDisplayName.orEmpty(),
                    size = 28
                )
            }
        }
        Surface(
            modifier = Modifier
                .padding(top = if (groupFirst) 5.dp else 2.dp, bottom = 0.dp)
                .padding(start = if (showGroupAvatar && !mine) 34.dp else 0.dp)
                .widthIn(max = maxBubbleWidth)
                // Physically drag the bubble from right to left; snap back with a spring.
                .graphicsLayer {
                    translationX = dragOffset
                    scaleX = 1f - .08f * powderProgress
                    scaleY = 1f - .10f * powderProgress
                    rotationZ = (if (mine) 2.5f else -2.5f) * powderProgress
                }
                .drawWithContent {
                    if (powderProgress <= 0f) {
                        drawContent()
                    } else {
                        // Fade the bubble in its own layer; keep the dust visible above it.
                        val layerPaint = Paint().apply { alpha = 1f - powderProgress }
                        drawContext.canvas.saveLayer(
                            Rect(0f, 0f, size.width, size.height),
                            layerPaint
                        )
                        drawContent()
                        drawContext.canvas.restore()

                        val count = 150
                        for (particle in 0 until count) {
                            val xSeed = ((particle * 37) % 101) / 100f
                            val ySeed = ((particle * 61) % 97) / 96f
                            val angle = particle * 2.3999632f
                            val distance = powderProgress * (18f + (particle % 13) * 5.2f).dp.toPx()
                            val startX = xSeed * size.width
                            val startY = ySeed * size.height
                            val driftX = cos(angle) * distance
                            val driftY = sin(angle) * distance - powderProgress * (particle % 5) * 2.5f.dp.toPx()
                            val radius = (0.55f + (particle % 5) * .32f).dp.toPx() * (1f - .35f * powderProgress)
                            val alpha = ((1f - powderProgress) * (0.72f + (particle % 4) * .07f)).coerceIn(0f, 1f)
                            drawCircle(
                                color = if (particle % 3 == 0) Color(0xFFB7C9D8).copy(alpha = alpha)
                                    else Color(0xFFE6EEF4).copy(alpha = alpha),
                                radius = radius,
                                center = Offset(startX + driftX, startY + driftY)
                            )
                        }
                    }
                }
                .telegramMessageSelectionBackground(
                    shape = bubbleShape,
                    backgroundColor = bubbleBaseColor,
                    selectedColor = Color(0xFFA85F34),
                    selected = selected && !emojiOnly
                )
                .pointerInput(message.id) {
                    var horizontalDistance = 0f
                    val replyThreshold = 72.dp.toPx()
                    val maxDrag = 104.dp.toPx()
                    fun settleBack() {
                        swipeScope.launch {
                            Animatable(dragOffset).animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
) { dragOffset = this.value }
                        }
                    }
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            horizontalDistance += dragAmount
                            dragOffset = horizontalDistance.coerceIn(-maxDrag, maxDrag)
                            change.consume()
                        },
                        onDragEnd = {
                            if (abs(horizontalDistance) >= replyThreshold) onReply(message)
                            horizontalDistance = 0f
                            settleBack()
                        },
                        onDragCancel = {
                            horizontalDistance = 0f
                            settleBack()
                        }
                    )
                }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = bubbleShape,
            color = Color.Transparent,
            contentColor = Color.White,
            shadowElevation = when {
                emojiOnly -> 0.dp
                selected -> 6.dp
                else -> 2.dp
            },
            tonalElevation = if (mine) 2.dp else 1.dp
        ) {
            Column(Modifier.padding(horizontal = if (emojiOnly) 0.dp else 9.dp, vertical = if (emojiOnly) 0.dp else 7.dp)) {
                if (!mine && groupFirst && !senderDisplayName.isNullOrBlank()) {
                    Text(
                        senderDisplayName,
                        color = Color(0xFF67B8E8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                if (message.forwardedFrom != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Forward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("فوروارد شده", color = Color(0xFF6ABBEF), fontSize = 10.sp)
                }
                if (replyPreview != null) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                            .padding(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF6ABBEF)))
                        Spacer(Modifier.width(7.dp))
                        Column {
                            Text("پاسخ به پیام", color = Color(0xFF6ABBEF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(replyPreview.body, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                }
                when (message.messageType) {
                    "sticker" -> Text(
                        message.body,
                        fontSize = if (emojiOnly) 40.sp else 46.sp,
                        lineHeight = 54.sp
                    )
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
                    "image", "gif" -> {
                        Box(
                            modifier = Modifier.widthIn(max = configuration.screenWidthDp.dp * .70f)
                                .fillMaxWidth().heightIn(min = 140.dp, max = 300.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (attachmentTransfer != null) {
                                Box(contentAlignment = Alignment.Center) {
                                    AMZAnimatedImage(
                                        model = attachmentTransfer.uri,
                                        contentDescription = "در حال ارسال تصویر",
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                    Surface(
                                        color = Color(0xB9000000),
                                        shape = CircleShape,
                                        modifier = Modifier.size(58.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (attachmentTransfer.rawState == "failed") {
                                                Icon(Icons.Filled.ErrorOutline, "ارسال ناموفق", tint = Color.White, modifier = Modifier.size(28.dp))
                                            } else {
                                                CircularProgressIndicator(
                                                    progress = { attachmentTransfer.progress / 100f },
                                                    modifier = Modifier.size(42.dp),
                                                    color = Color.White,
                                                    trackColor = Color.White.copy(alpha = .25f),
                                                    strokeWidth = 3.dp
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        if (attachmentTransfer.rawState == "failed") "ناموفق" else "${attachmentTransfer.progress}٪",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                                            .background(Color(0x99000000), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (url != null) {
                                AMZAnimatedImage(
                                    model = url,
                                    contentDescription = localizeUiText("تصویر پیام"),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp)
                                        .clickable { showMediaViewer = true },
                                    onLoading = { imageLoading = true; imageFailed = false },
                                    onSuccess = { imageLoading = false; imageFailed = false },
                                    onError = { imageLoading = false; imageFailed = true }
                                )
                                if (imageLoading) {
                                    LinearProgressIndicator(
                                        Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(3.dp),
                                        color = Color.White,
                                        trackColor = Color.White.copy(alpha = .25f)
                                    )
                                }
                                if (imageFailed) {
                                    Surface(
                                        modifier = Modifier.align(Alignment.Center),
                                        color = Color(0xCC182533),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        TextButton(onClick = {
                                            imageScope.launch {
                                                imageLoading = true
                                                imageFailed = false
                                                url = runCatching { repository.getAttachmentUrl(message.attachmentPath.orEmpty()) }.getOrNull()
                                                if (url == null) { imageLoading = false; imageFailed = true }
                                            }
                                        }) { Text("بارگذاری دوبارهٔ تصویر", color = Color.White) }
                                    }
                                }
                                Surface(
                                    modifier = Modifier.align(Alignment.BottomEnd),
                                    color = Color(0xB9000000),
                                    shape = RoundedCornerShape(topStart = 9.dp)
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(messengerMessageTime(message.createdAt), fontSize = 9.sp, color = Color.White)
                                        if (mine) {
                                            Spacer(Modifier.width(4.dp))
                                            MessengerAnimatedDeliveryTick(messageStatus, Modifier.size(13.dp), Color.White, Color(0xFF8FD0FF))
                                        }
                                    }
                                }
                            } else if (imageFailed) {
                                TextButton(onClick = {
                                    imageScope.launch {
                                        imageLoading = true
                                        imageFailed = false
                                        url = runCatching { repository.getAttachmentUrl(message.attachmentPath.orEmpty()) }.getOrNull()
                                        if (url == null) { imageLoading = false; imageFailed = true }
                                    }
                                }) { Text("تلاش دوباره برای دریافت تصویر") }
                            } else {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                        }
                        if (message.body != "تصویر" && message.body.isNotBlank()) {
                            Text(message.body, Modifier.padding(top = 5.dp), fontSize = MessengerChatStyleState.messageFontSize.sp)
                        }
                    }
                    "video" -> Column(Modifier.fillMaxWidth()) {
                        if (attachmentTransfer != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { attachmentTransfer.progress / 100f },
                                        modifier = Modifier.size(40.dp),
                                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                                        strokeWidth = 3.dp
                                    )
                                    Icon(Icons.Filled.Videocam, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(attachmentTransfer.fileName, maxLines = 1, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (attachmentTransfer.rawState == "failed") "ارسال ناموفق" else "در حال ارسال ویدئو · ${attachmentTransfer.progress}٪",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = url != null,
                                    onClick = { showMediaViewer = true }
                                ) {
                                    Icon(Icons.Filled.PlayCircleFilled, "پخش ویدئو", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(message.attachmentName ?: localizeUiText("ویدئو"), fontWeight = FontWeight.SemiBold)
                                    Text(if (url == null) "در حال آماده‌سازی..." else "پخش داخل گفتگو", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(enabled = url != null, onClick = { url?.let { downloadAttachment(context, it, message.attachmentName ?: "video.mp4") } }) { Icon(Icons.Filled.Download, "دانلود ویدئو", tint = MaterialTheme.colorScheme.primary) }
                            }
                        }
                        if (message.body.isNotBlank() && message.body != "ویدئو") {
                            Text(message.body, Modifier.padding(top = 5.dp), fontSize = MessengerChatStyleState.messageFontSize.sp)
                        }
                    }
                    "voice" -> {
                        if (attachmentTransfer != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { attachmentTransfer.progress / 100f },
                                        modifier = Modifier.size(40.dp),
                                        strokeWidth = 3.dp
                                    )
                                    Icon(Icons.Filled.Mic, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("پیام صوتی", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (attachmentTransfer.rawState == "failed") "ارسال ناموفق" else "در حال ارسال ویس · ${attachmentTransfer.progress}٪",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else if (url != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    MessengerInlineAudioPlayer(
                                        url = url!!,
                                        sizeLabel = message.attachmentSize?.let {
                                            (it / 1024).coerceAtLeast(1).toString().plus(" KB")
                                        } ?: "صوت",
                                        waveform = message.audioWaveform
                                    )
                                }
                                IconButton(onClick = { downloadAttachment(context, url!!, message.attachmentName ?: "audio.m4a") }) { Icon(Icons.Filled.Download, "دانلود صوت", tint = MaterialTheme.colorScheme.primary) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp))
                                Spacer(Modifier.width(9.dp))
                                Text("در حال آماده‌سازی پیام صوتی...", fontSize = 11.sp)
                            }
                        }
                    }
                    "file" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        if (attachmentTransfer != null) {
                            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = { attachmentTransfer.progress / 100f },
                                    modifier = Modifier.size(38.dp),
                                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                                    strokeWidth = 3.dp
                                )
                                Icon(Icons.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                Text(attachmentTransfer.fileName, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                Text(
                                    if (attachmentTransfer.rawState == "failed") "ارسال ناموفق" else "در حال ارسال · ${attachmentTransfer.progress}٪",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Icon(Icons.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                Text(message.attachmentName ?: message.body, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                Text(message.attachmentSize?.let { (it / 1024).coerceAtLeast(1).toString().plus(" KB") } ?: "فایل", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { url?.let { downloadAttachment(context, it, message.attachmentName ?: message.body) } }, enabled = url != null) { Icon(Icons.Filled.Download, "دانلود فایل", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    else -> {
                        if (emojiOnly) {
                            Text(
                                message.body,
                                fontSize = 40.sp,
                                lineHeight = 54.sp,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        } else if (inlineTextMetadata) {
                            Text(
                                buildAnnotatedString {
                                    append(message.body)
                                    append("  ")
                                    withStyle(SpanStyle(fontSize = 9.sp, color = timeColor)) {
                                        append("\u200E")
                                        append(messengerMessageTime(message.createdAt))
                                        append("\u200E")
                                        if (message.editedAt != null) append("  ویرایش‌شده")
                                        if (message.expiresAt != null) append("  زمان‌دار")
                                    }
                                    if (mine) {
                                        withStyle(SpanStyle(fontSize = 9.sp, color = statusTextColor)) {
                                            append("  ")
                                            append(
                                                when (messageStatus) {
                                                    MessageDeliveryStatus.SENDING -> "◷"
                                                    MessageDeliveryStatus.READ -> "✓✓"
                                                    MessageDeliveryStatus.DELIVERED -> "✓✓"
                                                    MessageDeliveryStatus.SENT -> "✓"
                                                }
                                            )
                                        }
                                    }
                                },
                                fontSize = MessengerChatStyleState.messageFontSize.sp
                            )
                        } else {
                            Text(message.body, fontSize = MessengerChatStyleState.messageFontSize.sp)
                        }
                    }
                }
                if ((!inlineTextMetadata || emojiOnly) && message.messageType !in setOf("image", "gif")) {
                    Row(
                        Modifier.align(Alignment.End).padding(top = if (emojiOnly) 1.dp else 2.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.editedAt != null && !emojiOnly) {
                            Text("ویرایش‌شده ", fontSize = 9.sp, color = timeColor)
                        }
                        if (message.expiresAt != null && !emojiOnly) {
                            Text("زمان‌دار ", fontSize = 9.sp, color = timeColor)
                        }
                        Text(
                            messengerMessageTime(message.createdAt),
                            fontSize = 9.sp,
                            color = timeColor
                        )
                        if (mine) {
                            Spacer(Modifier.width(3.dp))
                            MessengerAnimatedDeliveryTick(messageStatus, Modifier.size(14.dp), timeColor, Color(0xFF63B8F4))
                        }
                    }
                }
            }
        }
        }
        if (showMediaViewer && url != null) {
            MessengerMediaViewer(
                url = url!!,
                isVideo = message.messageType == "video",
                caption = when (message.messageType) {
                    "image", "gif" -> message.body.takeIf { it.isNotBlank() && it != "تصویر" }.orEmpty()
                    "video" -> message.body.takeIf { it.isNotBlank() && it != "ویدئو" }.orEmpty()
                    else -> ""
                },
                fileName = message.attachmentName ?: if (message.messageType == "video") "video.mp4" else "image",
                onDismiss = { showMediaViewer = false },
                onDownload = {
                    downloadAttachment(
                        context,
                        url!!,
                        message.attachmentName ?: if (message.messageType == "video") "video.mp4" else "image.jpg"
                    )
                }
            )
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
    val isGroup = item.conversation.conversationType == "group"
    val isChannelOwner = item.conversation.conversationType == "channel" && item.myRole == "owner"
    val canManageGroupMembers = isGroup && item.hasConversationPermission("manage_members")
    var members by remember { mutableStateOf<List<Pair<Profile, MemberRow>>>(emptyList()) }
    var permissionTarget by remember { mutableStateOf<Pair<Profile, MemberRow>?>(null) }
    var ownerCandidate by remember { mutableStateOf<Profile?>(null) }

    LaunchedEffect(item.conversation.id) {
        members = runCatching { repo.getMembers(item.conversation.id) }.getOrDefault(emptyList())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (item.conversation.conversationType == "channel") "مشترکان کانال • ${members.size}"
                else "اعضای گروه • ${members.size}"
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 350.dp)) {
                items(members, key = { it.second.userId }) { pair ->
                    val person = pair.first
                    val member = pair.second
                    val canShowActions = person.id != userId &&
                        member.role != "owner" &&
                        !(isGroup && item.myRole == "admin" && member.role == "admin") &&
                        ((isChannelOwner && member.role == "member") || canManageGroupMembers)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MessengerAvatar(person.avatarUrl, person.displayName, 38)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(person.displayName, fontSize = 13.sp)
                            Text(
                                when (member.role) {
                                    "owner" -> "سازنده"
                                    "admin" -> "مدیر"
                                    else -> messengerUsername(person.username)
                                },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canShowActions) {
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        if (isChannelOwner) "مدیریت مشترک" else "مدیریت عضو",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (isChannelOwner) "حذف مشترک از کانال" else "حذف عضو از گروه") },
                                        onClick = {
                                            menu = false
                                            scope.launch {
                                                runCatching { repo.manageMember(item.conversation.id, person.id, "remove") }
                                                    .onSuccess {
                                                        members = repo.getMembers(item.conversation.id)
                                                        onChanged()
                                                    }
                                                    .onFailure { onError(it.message ?: "حذف عضو ناموفق بود.") }
                                            }
                                        }
                                    )
                                    if (isGroup && item.myRole == "owner") {
                                        DropdownMenuItem(
                                            text = { Text("واگذاری مالکیت") },
                                            onClick = { menu = false; ownerCandidate = person }
                                        )
                                        if (member.role == "admin") {
                                            DropdownMenuItem(
                                                text = { Text("دسترسی‌های مدیر") },
                                                onClick = { menu = false; permissionTarget = person to member }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(if (member.role == "admin") "تنزل به عضو" else "ارتقا به مدیر") },
                                            onClick = {
                                                menu = false
                                                scope.launch {
                                                    runCatching {
                                                        if (member.role == "admin") {
                                                            repo.setConversationAdminRole(item.conversation.id, person.id, "member", emptyMap())
                                                        } else {
                                                            repo.setConversationAdminRole(
                                                                item.conversation.id,
                                                                person.id,
                                                                "admin",
                                                                mapOf(
                                                                    "manage_members" to false,
                                                                    "manage_topics" to false,
                                                                    "manage_invites" to false,
                                                                    "manage_info" to false,
                                                                    "manage_messages" to false,
                                                                    "delete_conversation" to false
                                                                )
                                                            )
                                                        }
                                                    }.onSuccess {
                                                        members = repo.getMembers(item.conversation.id)
                                                        onChanged()
                                                    }.onFailure { onError(it.message ?: "تغییر نقش ناموفق بود.") }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )

    ownerCandidate?.let { person ->
        AlertDialog(
            onDismissRequest = { ownerCandidate = null },
            title = { Text("واگذاری مالکیت گروه") },
            text = { Text("مالکیت گروه به ${person.displayName} منتقل می‌شود. شما مدیر باقی می‌مانید.") },
            confirmButton = {
                TextButton(onClick = {
                    ownerCandidate = null
                    scope.launch {
                        runCatching { repo.transferConversationOwnership(item.conversation.id, person.id) }
                            .onSuccess { onChanged(); onDismiss() }
                            .onFailure { onError(it.message ?: "واگذاری مالکیت ناموفق بود.") }
                    }
                }) { Text("تأیید و انتقال") }
            },
            dismissButton = { TextButton(onClick = { ownerCandidate = null }) { Text("انصراف") } }
        )
    }

    permissionTarget?.let { (person, member) ->
        AdminPermissionsDialog(
            conversationId = item.conversation.id,
            person = person,
            member = member,
            repository = repo,
            onDismiss = { permissionTarget = null },
            onSaved = { scope.launch { members = runCatching { repo.getMembers(item.conversation.id) }.getOrDefault(members); onChanged() } },
            onError = onError
        )
    }
}

@Composable
private fun ForwardMessageDialog(message: ChatMessage, chats: List<ConversationItem>, repo: ChatRepository, userId: String, onDismiss: () -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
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
                                .onSuccess { onDone() }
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
    val emojis = remember { buildRozhinagramEmojiList() }
    val emojiCategories = remember(emojis) {
        fun inRanges(codePoint: Int, ranges: List<IntRange>) = ranges.any { codePoint in it }
        val base = listOf(
            "😀" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F466..0x1F487, 0x1F600..0x1F64F, 0x1F910..0x1F97A, 0x1F9B0..0x1F9E6)) },
            "🐻" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F400..0x1F43F, 0x1F980..0x1F9AE)) },
            "🍎" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F345..0x1F37F, 0x1F950..0x1F96F)) },
            "⚽" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F3A0..0x1F3FF, 0x1F93C..0x1F945)) },
            "🚗" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F680..0x1F6FF)) },
            "💡" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F4A0..0x1F4FF, 0x1F5A4..0x1F5FF)) },
            "❤️" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x2600..0x27BF, 0x1F300..0x1F32F, 0x1F500..0x1F5FF, 0x1F700..0x1F77F)) },
            "🏳️" to emojis.filter { inRanges(it.codePointAt(0), listOf(0x1F1E6..0x1F1FF, 0x1F3F4..0x1F3F4)) }
        )
        val covered = base.flatMap { it.second }.toSet()
        base.mapIndexed { index, (icon, values) ->
            icon to if (index == 6) (values + emojis.filterNot { it in covered }).distinct() else values.ifEmpty { emojis }
        }
    }
    var selectedEmojiCategory by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("rozhinagram_emoji", Context.MODE_PRIVATE) }
    var recentEmojis by remember {
        mutableStateOf(preferences.getString("recent", "").orEmpty().split("\u001F").filter { it.isNotBlank() }.take(24))
    }
    fun chooseEmoji(emoji: String) {
        recentEmojis = (listOf(emoji) + recentEmojis.filterNot { it == emoji }).take(24)
        preferences.edit().putString("recent", recentEmojis.joinToString("\u001F")).apply()
        onSelect(emoji)
    }
    Surface(Modifier.fillMaxWidth().padding(bottom = 5.dp), color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.padding(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("😀  ایموجی‌ها · ${emojis.size}", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "بستن", tint = MaterialTheme.colorScheme.primary) }
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(42.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(emojiCategories.size) { index ->
                    val (categoryIcon, _) = emojiCategories[index]
                    Box(
                        Modifier.size(38.dp).clip(CircleShape)
                            .background(if (selectedEmojiCategory == index) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else Color.Transparent)
                            .clickable { selectedEmojiCategory = index },
                        contentAlignment = Alignment.Center
                    ) { Text(categoryIcon, fontSize = 23.sp) }
                }
            }
            if (recentEmojis.isNotEmpty()) {
                Text("اخیر", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 3.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(recentEmojis) { emoji ->
                        Box(Modifier.size(38.dp).clip(CircleShape).clickable { chooseEmoji(emoji) },
                            contentAlignment = Alignment.Center) { Text(emoji, fontSize = 24.sp) }
                    }
                }
            }
            Text("😀 آدمک‌ها و شکلک‌ها", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 3.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 38.dp),
                modifier = Modifier.fillMaxWidth().height(184.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(emojiCategories[selectedEmojiCategory].second) { emoji ->
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
                            .clickable { chooseEmoji(emoji) },
                        contentAlignment = Alignment.Center
                    ) { Text(emoji, fontSize = 23.sp) }
                }
            }
        }
    }
}

private fun buildRozhinagramEmojiList(): List<String> {
    val result = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= 28) {
        val ranges = listOf(0x2300..0x2BFF, 0x1F000..0x1FAFF)
        ranges.forEach { range ->
            range.forEach { codePoint ->
                if (UCharacter.hasBinaryProperty(codePoint, UProperty.EMOJI) &&
                    !UCharacter.hasBinaryProperty(codePoint, UProperty.EMOJI_COMPONENT) &&
                    !UCharacter.hasBinaryProperty(codePoint, UProperty.EMOJI_MODIFIER)
                ) {
                    val base = String(Character.toChars(codePoint))
                    result += if (UCharacter.hasBinaryProperty(codePoint, UProperty.EMOJI_PRESENTATION)) base else base + "\uFE0F"
                }
            }
        }
        val modifierBases = result.toList().filter { emoji ->
            val first = emoji.codePointAt(0)
            UCharacter.hasBinaryProperty(first, UProperty.EMOJI_MODIFIER_BASE)
        }
        val skinTones = (0x1F3FB..0x1F3FF).map { String(Character.toChars(it)) }
        modifierBases.forEach { base -> skinTones.forEach { tone -> result += base + tone } }
    } else {
        result += listOf("🙂","😀","😂","🤣","🥰","😍","😘","😎","🤔","😢","😭","😡","👍","👎","❤️","💙","🔥","👏","🙏","🎉","💯","✅","❌","🤝")
    }

    val flags = listOf("US","GB","DE","FR","IR","TR","CA","AU","JP","KR","IN","BR","IT","ES","SA","AE","PK","UA","PL","NL","SE","NO","CH","GR","MX","AR","ZA","EG","IL","CN")
    flags.forEach { code ->
        result += code.map { char -> String(Character.toChars(0x1F1E6 + (char - 'A'))) }.joinToString("")
    }
    result += listOf(
        "👨‍👩‍👧‍👦","👩‍👩‍👧‍👦","👨‍👨‍👦","👩‍❤️‍👨","👩‍❤️‍💋‍👨","👨‍❤️‍💋‍👨",
        "👩‍🦰","👨‍🦰","👩‍🦱","👨‍🦱","👩‍🦳","👨‍🦳","👩‍🦲","👨‍🦲",
        "🧑‍⚕️","🧑‍🎓","🧑‍🏫","🧑‍⚖️","🧑‍🌾","🧑‍🍳","🧑‍🔧","🧑‍🚀","🧑‍🎤",
        "🏳️‍🌈","🏳️‍⚧️","🏴‍☠️","❤️‍🔥","❤️‍🩹","☠️","‼️","⁉️",
        "0️⃣","1️⃣","2️⃣","3️⃣","4️⃣","5️⃣","6️⃣","7️⃣","8️⃣","9️⃣","#️⃣","*️⃣"
    )
    return result.distinct()
}

@Composable
private fun MessengerPeerProfileDialog(profile: Profile, photos: List<ProfilePhoto>, showPhoto: Boolean, lastSeen: String, onCopyUsername: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }
    MessengerFullScreenPage("پروفایل مخاطب", onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.clickable(enabled = showPhoto && !profile.avatarUrl.isNullOrBlank()) { previewPhotoUrl = profile.avatarUrl }) {
                MessengerAvatar(if (showPhoto) profile.avatarUrl else null, profile.displayName, 176)
            }
            Spacer(Modifier.height(16.dp))
            Text(profile.displayName, fontWeight = FontWeight.Bold, fontSize = 23.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(messengerUsername(profile.username), color = Color(0xFF6ABBEF), fontSize = 14.sp, modifier = Modifier.clickable(onClick = onCopyUsername))
                IconButton(onClick = onCopyUsername) { Icon(Icons.Filled.ContentCopy, "کپی شناسه", tint = MaterialTheme.colorScheme.primary) }
            }
        }
        if (photos.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 14.dp))
            Text("عکس‌های پروفایل", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            photos.chunked(3).forEach { photoRow ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    photoRow.forEach { photo ->
                        Box(Modifier.clickable(enabled = !photo.signedUrl.isNullOrBlank()) { previewPhotoUrl = photo.signedUrl }) {
                            MessengerAvatar(photo.signedUrl, profile.displayName, 76)
                        }
                    }
                }
            }
        }
        if (!profile.bio.isNullOrBlank()) {
            HorizontalDivider(Modifier.padding(vertical = 14.dp))
            Text("دربارهٔ من", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(6.dp))
            Text(profile.bio.orEmpty(), modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(9.dp))
            Text("آخرین بازدید", fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(lastSeen, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(18.dp))
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("بازگشت به گفتگو") }
    }
    previewPhotoUrl?.let { url ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { previewPhotoUrl = null }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(10.dp)) {
                    AMZAnimatedImage(
                        url,
                        profile.displayName,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 480.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { downloadAttachment(context, url, "Rozhinagram_profile.jpg") }) {
                            Icon(Icons.Filled.Download, null, tint = MaterialTheme.colorScheme.primary)
                            Text("دانلود عکس")
                        }
                        TextButton(onClick = { previewPhotoUrl = null }) { Text("بستن") }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessengerPollCard(
    question: String,
    state: PollUiState,
    onVote: (String) -> Unit
) {
    val denominator = state.totalVotes.coerceAtLeast(1)
    val showResults = !state.hideResultsUntilVote || state.myOptionIds.isNotEmpty()
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (state.pollType == "quiz") AssistChip(onClick = {}, label = { Text("آزمون") })
        }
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
                    if (showResults) Text(option.votes.toString(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.pollType == "quiz" && state.myOptionIds.isNotEmpty() && option.id == state.correctOptionId) Text("درست", color = Color(0xFF4CAF83), fontSize = 10.sp)
                    else if (state.pollType == "quiz" && option.id in state.myOptionIds && state.correctOptionId != null) Text("نادرست", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                }
                if (showResults) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (showResults) "${state.totalVotes} رأی" else "نتایج پس از پاسخ نمایش داده می‌شود", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (state.isClosed) Text("بسته شده", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
            else Text(if (state.allowMultiple) "امکان انتخاب چند گزینه" else "یک گزینه", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreate: (String, List<String>, Boolean, Boolean, Int, String) -> Unit
) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    var allowMultiple by remember { mutableStateOf(false) }
    var quiz by remember { mutableStateOf(false) }
    var correctPosition by remember { mutableIntStateOf(1) }
    var explanation by remember { mutableStateOf("") }
    val cleaned = options.map { it.trim() }.filter { it.isNotEmpty() }
    val valid = question.trim().length in 3..300 &&
        cleaned.size in 2..10 &&
        cleaned.map { it.lowercase() }.distinct().size == cleaned.size &&
        cleaned.all { it.length <= 100 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (quiz) "ساخت آزمون" else "ساخت نظرسنجی") },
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
                                }) { Icon(Icons.Filled.Close, "حذف گزینه", tint = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    )
                }
                if (options.size < 10) {
                    TextButton(onClick = { options = options + "" }) {
                        Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("افزودن گزینه")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = quiz, onCheckedChange = { quiz = it; if (it) allowMultiple = false })
                    Text("حالت آزمون با پاسخ صحیح", fontSize = 12.sp)
                }
                if (quiz) {
                    Text("پاسخ صحیح را انتخاب کن:", fontSize = 12.sp)
                    options.forEachIndexed { index, option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = correctPosition == index + 1, onClick = { correctPosition = index + 1 })
                            Text(option.ifBlank { "گزینه " + (index + 1) }, fontSize = 12.sp)
                        }
                    }
                    OutlinedTextField(explanation, { explanation = it.take(500) }, modifier = Modifier.fillMaxWidth(), label = { Text("توضیح پاسخ (اختیاری)") })
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                        Text("امکان انتخاب چند گزینه", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onCreate(question.trim(), cleaned, allowMultiple, quiz, correctPosition.coerceIn(1, cleaned.size.coerceAtLeast(1)), explanation) }) { Text(if (quiz) "ارسال آزمون" else "ارسال نظرسنجی") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun ConversationSettingsDialog(
    item: ConversationItem,
    repository: ChatRepository,
    userId: String,
    canEdit: Boolean,
    canManageMembers: Boolean,
    canManageInvites: Boolean,
    onChanged: () -> Unit,
    onError: (String) -> Unit,
    onManageMembers: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, Boolean, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var avatarUrl by remember(item.conversation.id) { mutableStateOf(item.avatarUrl) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching { repository.updateConversationAvatar(item.conversation.id, userId, uri, context) }
                .onSuccess { avatarUrl = it; onChanged() }
                .onFailure { onError(it.message ?: "آپلود عکس گروه ناموفق بود.") }
        }
    }
    var title by remember(item.conversation.id) { mutableStateOf(item.conversation.title.orEmpty()) }
    var description by remember(item.conversation.id) { mutableStateOf(item.conversation.description.orEmpty()) }
    var slowMode by remember(item.conversation.id) { mutableStateOf(item.conversation.slowModeSeconds.toString()) }
    var requiresApproval by remember(item.conversation.id) { mutableStateOf(item.conversation.requiresInviteApproval) }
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MessengerAvatar(avatarUrl, title, 64)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (item.conversation.conversationType == "channel") "عکس کانال" else "عکس گروه", fontWeight = FontWeight.SemiBold)
                        if (canEdit) TextButton(onClick = { avatarPicker.launch("image/*") }) { Text("تغییر عکس") }
                    }
                    if (canEdit && item.conversation.avatarPath != null) {
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { repository.deleteConversationAvatar(item.conversation.id) }
                                    .onSuccess { avatarUrl = null; onChanged() }
                                    .onFailure { onError(it.message ?: "حذف عکس گفتگو ناموفق بود.") }
                            }
                        }) { Icon(Icons.Filled.DeleteOutline, "حذف عکس گفتگو", tint = MaterialTheme.colorScheme.error) }
                    }
                }
                if (canManageMembers) {
                    OutlinedButton(onClick = onManageMembers, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Group, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(if (item.conversation.conversationType == "channel") "مدیریت مشترکان کانال" else "مدیریت اعضا و مدیران")
                    }
                    Spacer(Modifier.height(9.dp))
                }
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
                    Spacer(Modifier.height(10.dp))
                    Text("نوع گروه", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !isPublic, onClick = { if (canEdit) isPublic = false }, enabled = canEdit)
                        Text("خصوصی", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        RadioButton(selected = isPublic, onClick = { if (canEdit) isPublic = true }, enabled = canEdit)
                        Text("عمومی", fontSize = 12.sp)
                    }
                    Text(
                        if (isPublic) "در جستجوی گروه‌ها نمایش داده می‌شود."
                        else "در جستجو نمایش داده نمی‌شود و فقط با لینک دعوت قابل دسترسی است.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (canManageInvites) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("تأیید عضویت با لینک دعوت", fontSize = 12.sp)
                                Text("درخواست‌های جدید باید توسط مدیر تأیید شوند.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = requiresApproval, onCheckedChange = { requiresApproval = it }, enabled = canManageInvites, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF5288C1), checkedBorderColor = Color(0xFF5288C1), uncheckedThumbColor = Color(0xFFD4DDE5), uncheckedTrackColor = Color(0xFF344453), uncheckedBorderColor = Color(0xFF526879)))
                        }
                    } else {
                        Text(
                            if (requiresApproval) "عضویت با لینک دعوت نیازمند تأیید مدیر است."
                            else "عضویت با لینک دعوت بدون تأیید مدیر انجام می‌شود.",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!canEdit && !canManageInvites) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "مجوز لازم برای ویرایش این تنظیمات را نداری.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (canEdit || canManageInvites) {
                TextButton(
                    enabled = (!canEdit || (title.trim().length in 2..60 && description.length <= 500 && validSlowMode)),
                    onClick = { onSave(title.trim(), description.trim(), slowModeValue, requiresApproval, isPublic) }
                ) { Text("ذخیره") }
            } else {
                TextButton(onClick = onDismiss) { Text("تمام") }
            }
        },
        dismissButton = { if (canEdit) TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

private val emojiOnlyMessageRegex = Regex("^[\\p{So}\\p{Sk}\\p{M}\\s\\u200D\\uFE0F\\u20E3]+$")
 
private fun isEmojiOnlyMessage(value: String): Boolean =
    value.isNotBlank() && emojiOnlyMessageRegex.matches(value.trim())

private fun messengerMessageTime(value: String): String = messengerClock(value)

private fun messengerDateKey(value: String): LocalDate? = runCatching {
    Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDate()
}.getOrNull()

private fun messengerDateLabel(value: String): String = messengerDateDividerLabel(value)

private fun messengerLastSeen(value: String?): String = messengerLastSeenLabel(value)

@Composable
fun MessengerEmpty(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = Color(0xFF6ABBEF).copy(alpha = .12f), modifier = Modifier.size(67.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.ChatBubbleOutline, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(31.dp)) }
            }
            Spacer(Modifier.height(14.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}


@Composable
private fun MessengerAnimatedDeliveryTick(
    status: MessageDeliveryStatus,
    modifier: Modifier = Modifier,
    normalTint: Color,
    readTint: Color
) {
    Crossfade(targetState = status, animationSpec = tween(180), label = "message-delivery") { current ->
        Icon(
            imageVector = when (current) {
                MessageDeliveryStatus.SENDING -> Icons.Filled.Schedule
                MessageDeliveryStatus.SENT -> Icons.Filled.Done
                MessageDeliveryStatus.DELIVERED, MessageDeliveryStatus.READ -> Icons.Filled.DoneAll
            },
            contentDescription = localizeUiText(when (current) {
                MessageDeliveryStatus.SENDING -> "در حال ارسال"
                MessageDeliveryStatus.SENT -> "ارسال‌شده"
                MessageDeliveryStatus.DELIVERED -> "تحویل‌شده"
                MessageDeliveryStatus.READ -> "خوانده‌شده"
            }),
            tint = if (current == MessageDeliveryStatus.READ) readTint else normalTint,
            modifier = modifier
        )
    }
}
