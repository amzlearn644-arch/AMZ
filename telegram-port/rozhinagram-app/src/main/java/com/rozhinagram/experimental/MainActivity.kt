package com.rozhinagram.experimental

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.rozhinagram.port.data.LocalMockRepositories
import com.rozhinagram.port.domain.ChatMessage
import com.rozhinagram.port.domain.ChatSummary
import com.rozhinagram.port.domain.RepositoryResult
import com.rozhinagram.port.domain.SendMessageCommand
import kotlinx.coroutines.launch

private val Navy = Color(0xFF0E1621)
private val Panel = Color(0xFF17212B)
private val Accent = Color(0xFF229ED9)
private val Incoming = Color(0xFF182533)
private val Outgoing = Color(0xFF24435A)
private val Muted = Color(0xFF9EAFBE)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(14, 22, 33)
        window.navigationBarColor = android.graphics.Color.rgb(14, 22, 33)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Accent,
                        background = Navy,
                        surface = Panel,
                        onBackground = Color(0xFFE7EEF5),
                        onSurface = Color(0xFFE7EEF5)
                    )
                ) { RozhinagramPrototype() }
            }
        }
    }
}

@Composable
private fun RozhinagramPrototype() {
    val repository = remember { LocalMockRepositories() }
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf(emptyList<ChatSummary>()) }
    var selected by remember { mutableStateOf<ChatSummary?>(null) }
    var messages by remember { mutableStateOf(emptyList<ChatMessage>()) }
    var draft by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val messageListState = rememberLazyListState()

    LaunchedEffect(repository) {
        val subscription = repository.observeChats { chats = it }
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            subscription.close()
        }
    }

    LaunchedEffect(selected?.id) {
        val chat = selected ?: return@LaunchedEffect
        loading = true
        error = null
        when (val result = repository.loadMessages(chat.id, 500)) {
            is RepositoryResult.Success -> messages = result.value
            is RepositoryResult.Failure -> { messages = emptyList(); error = result.reason }
        }
        repository.markChatRead(chat.id)
        loading = false
    }

    LaunchedEffect(messages.size, selected?.id) {
        if (messages.isNotEmpty()) messageListState.animateScrollToItem(messages.lastIndex)
    }

    fun sendCurrentMessage() {
        val chat = selected ?: return
        val value = draft.trim()
        if (value.isEmpty() || chat.isChannel) return
        draft = ""
        scope.launch {
            when (val result = repository.sendMessage(SendMessageCommand(chat.id, value))) {
                is RepositoryResult.Success -> {
                    messages = messages + result.value
                    error = null
                }
                is RepositoryResult.Failure -> {
                    draft = value
                    error = result.reason
                }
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
                    IconButton(onClick = {
                        selected = null
                        messages = emptyList()
                        draft = ""
                        error = null
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                } else {
                    Icon(Icons.Default.Chat, contentDescription = null, tint = Accent, modifier = Modifier.padding(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(selected?.title ?: "Rozhinagram", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            selected == null -> "نسخهٔ آزمایشی مستقل"
                            selected?.isChannel == true -> "کانال محلی · فقط مشاهده"
                            else -> "گفتگوی آزمایشی محلی"
                        },
                        color = Muted, fontSize = 12.sp
                    )
                }
                if (selected == null) {
                    IconButton(onClick = { searchOpen = !searchOpen; search = "" }) {
                        Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "جستجو", tint = Color.LightGray)
                    }
                }
            }

            if (selected == null) {
                if (searchOpen) {
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                            .background(Incoming, RoundedCornerShape(20.dp)).padding(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Start),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        decorationBox = { inner ->
                            if (search.isEmpty()) Text("جستجوی گفتگوها", color = Muted)
                            inner()
                        }
                    )
                }
                if (visibleChats.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("گفتگویی پیدا نشد", color = Muted)
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                        items(visibleChats, key = { it.id }) { chat ->
                            Row(
                                Modifier.fillMaxWidth().clickable { selected = chat }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(52.dp).background(Accent.copy(alpha = .22f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(chat.title.take(1), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(chat.title, fontWeight = FontWeight.SemiBold)
                                    Text(chat.lastMessage, color = Muted, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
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
            } else {
                LazyColumn(
                    state = messageListState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (loading) item { Text("در حال بارگذاری...", color = Muted) }
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message)
                    }
                }
                if (selected?.isChannel == true) {
                    Text(
                        "در این نمونهٔ محلی، ارسال پیام در کانال غیرفعال است.",
                        color = Muted, modifier = Modifier.fillMaxWidth().background(Panel)
                            .padding(14.dp), textAlign = TextAlign.Center, fontSize = 12.sp
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().imePadding().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.weight(1f).background(Color(0xFF243342), RoundedCornerShape(22.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Start
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrentMessage() }),
                            decorationBox = { inner ->
                                if (draft.isEmpty()) Text("پیام...", color = Muted)
                                inner()
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { sendCurrentMessage() }, enabled = draft.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال", tint = Accent)
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.outgoing) Arrangement.Start else Arrangement.End
    ) {
        Column(
            Modifier.widthIn(max = 320.dp)
                .background(
                    if (message.outgoing) Outgoing else Incoming,
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            Text(message.text, color = Color(0xFFE7EEF5), fontSize = 15.sp, textAlign = TextAlign.Start)
            Text(
                if (message.outgoing) "ارسال‌شده" else "نمونه",
                color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.Start)
            )
        }
    }
}
