/*
 * Rozhinagram media viewer.
 *
 * The interaction model is inspired by Telegram Android's media viewer:
 * immersive image viewing, pinch zoom/pan, full-screen video playback,
 * captions and quick download access. This is a Compose/Media3 implementation;
 * it does not import Telegram's MTProto or media backend.
 */
package com.amz.messenger

import com.amz.messenger.data.ChatMessage
import com.amz.messenger.data.ChatRepository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.ui.PlayerView
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Rational


@Composable
internal fun MessengerSharedMediaGallery(
    messages: List<ChatMessage>,
    repository: ChatRepository,
    onDismiss: () -> Unit,
    onLoadOlder: suspend (String) -> List<ChatMessage>,
    onSelect: (ChatMessage, String, List<ChatMessage>) -> Unit
) {
    var allMessages by remember(messages) { mutableStateOf(messages) }
    var selectedCategory by remember { mutableStateOf("all") }
    var loadingOlder by remember { mutableStateOf(false) }
    val loadingOlderState by rememberUpdatedState(loadingOlder)
    var hasOlderHistory by remember { mutableStateOf(true) }
    val gridState = rememberLazyGridState()
    val allMediaMessages = remember(allMessages) {
        allMessages.filter {
            it.attachmentPath != null && it.messageType in setOf("image", "gif", "video")
        }.asReversed()
    }
    val mediaMessages = remember(allMediaMessages, selectedCategory) {
        when (selectedCategory) {
            "photos" -> allMediaMessages.filter { it.messageType in setOf("image", "gif") }
            "videos" -> allMediaMessages.filter { it.messageType == "video" }
            else -> allMediaMessages
        }
    }

    LaunchedEffect(gridState, hasOlderHistory, allMessages.size, mediaMessages.size) {
        snapshotFlow {
            Triple(
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1,
                mediaMessages.size,
                allMessages.size
            )
        }.collectLatest { (lastVisible, visibleCount, loadedCount) ->
            if (hasOlderHistory && !loadingOlderState &&
                (visibleCount == 0 || lastVisible >= visibleCount - 6)
            ) {
                val cursor = allMessages.minByOrNull {
                    runCatching { java.time.Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(Long.MAX_VALUE)
                }?.createdAt ?: return@collectLatest
                loadingOlder = true
                val older = runCatching { onLoadOlder(cursor) }.getOrDefault(emptyList())
                if (older.isEmpty()) {
                    hasOlderHistory = false
                } else {
                    allMessages = (older + allMessages).distinctBy { it.id }
                    if (older.size < 50) hasOlderHistory = false
                }
                loadingOlder = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(0.dp)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "بستن")
                    }
                    Column(Modifier.weight(1f)) {
                        Text("رسانه‌های گفتگو", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${mediaMessages.size} رسانه",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("all" to "همه", "photos" to "عکس‌ها", "videos" to "ویدئوها").forEach { (key, title) ->
                        androidx.compose.material3.FilterChip(
                            selected = selectedCategory == key,
                            onClick = { selectedCategory = key },
                            label = { Text(title) }
                        )
                    }
                }
                if (mediaMessages.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("هنوز رسانه‌ای در پیام‌های بارگذاری‌شده وجود ندارد.")
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        modifier = Modifier.fillMaxSize(),
                        state = gridState,
                        contentPadding = PaddingValues(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(mediaMessages, key = { it.id }) { message ->
                            MessengerSharedMediaTile(
                                message = message,
                                repository = repository,
                                onSelect = { url -> onSelect(message, url, allMediaMessages) }
                            )
                        }
                        if (loadingOlder) {
                            item(key = "loading-older-media") {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessengerSharedMediaTile(
    message: ChatMessage,
    repository: ChatRepository,
    onSelect: (String) -> Unit
) {
    var url by remember(message.id) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var failed by remember(message.id) { androidx.compose.runtime.mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(message.attachmentPath) {
        url = runCatching {
            repository.getAttachmentUrl(message.attachmentPath.orEmpty())
        }.getOrNull()
        failed = url == null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = url != null) { url?.let(onSelect) },
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            AMZAnimatedImage(
                model = url,
                contentDescription = message.attachmentName ?: "رسانهٔ گفتگو",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else if (failed) {
            Text("دریافت ناموفق", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
        } else {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }

        if (message.messageType == "video") {
            Icon(
                Icons.Filled.Videocam,
                contentDescription = "ویدئو",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(Color(0x88000000), CircleShape)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
internal fun MessengerMediaViewer(
    url: String,
    isVideo: Boolean,
    caption: String,
    fileName: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onShare: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
            shape = RoundedCornerShape(0.dp)
        ) {
            if (isVideo) {
                MessengerFullscreenVideo(
                    url = url,
                    caption = caption,
                    onDismiss = onDismiss,
                    onDownload = onDownload,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onShare = onShare
                )
            } else {
                MessengerFullscreenImage(
                    url = url,
                    caption = caption,
                    fileName = fileName,
                    onDismiss = onDismiss,
                    onDownload = onDownload,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onShare = onShare
                )
            }
        }
    }
}

@Composable
private fun MessengerFullscreenImage(
    url: String,
    caption: String,
    fileName: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShare: () -> Unit
) {
    var horizontalDrag by remember(url) { mutableFloatStateOf(0f) }
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offsetX by remember(url) { mutableFloatStateOf(0f) }
    var offsetY by remember(url) { mutableFloatStateOf(0f) }
    var controlsVisible by remember(url) { mutableFloatStateOf(1f) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = nextScale
        if (nextScale <= 1f) {
            offsetX = 0f
            offsetY = 0f
        } else {
            offsetX += panChange.x
            offsetY += panChange.y
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(url) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { _, amount -> horizontalDrag += amount },
                onDragEnd = {
                    if (scale <= 1.05f && kotlin.math.abs(horizontalDrag) > 80f) {
                        if (horizontalDrag < 0f) onNext() else onPrevious()
                    }
                    horizontalDrag = 0f
                },
                onDragCancel = { horizontalDrag = 0f }
            )
        }
    ) {
        AMZAnimatedImage(
            model = url,
            contentDescription = fileName,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
                .transformable(transformState)
                .pointerInput(url) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.5f
                            }
                        },
                        onTap = { controlsVisible = if (controlsVisible == 1f) 0f else 1f }
                    )
                },
            contentScale = ContentScale.Fit
        )

        if (controlsVisible > 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "بستن", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        fileName,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp
                    )
                    Text("نمایش تصویر", color = Color.LightGray, fontSize = 10.sp)
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "اشتراک‌گذاری تصویر", tint = Color.White)
                }
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = "دانلود تصویر", tint = Color.White)
                }
            }

            if (caption.isNotBlank()) {
                Text(
                    caption,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0x99000000))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MessengerFullscreenVideo(
    url: String,
    caption: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    var horizontalDrag by remember(url) { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(url) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(com.amz.messenger.media.MessengerMediaCache.mediaSourceFactory(context))
            .build()
    }

    DisposableEffect(player, lifecycleOwner) {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        player.setHandleAudioBecomingNoisy(true)
        var resumeAfterPause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    val activity = context.mediaViewerFindActivity()
                    if (activity?.isInPictureInPictureMode != true) {
                        resumeAfterPause = player.playWhenReady
                        player.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeAfterPause && player.mediaItemCount > 0 &&
                        player.playbackState != androidx.media3.common.Player.STATE_ENDED
                    ) {
                        player.play()
                    }
                    resumeAfterPause = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).pointerInput(url) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { _, amount -> horizontalDrag += amount },
                onDragEnd = {
                    if (kotlin.math.abs(horizontalDrag) > 80f) {
                        if (horizontalDrag < 0f) onNext() else onPrevious()
                    }
                    horizontalDrag = 0f
                },
                onDragCancel = { horizontalDrag = 0f }
            )
        },
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x99000000))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "بستن", tint = Color.White)
            }
            Text("پخش ویدئو", color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "اشتراک‌گذاری ویدئو", tint = Color.White)
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Filled.Download, contentDescription = "دانلود ویدئو", tint = Color.White)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                IconButton(onClick = {
                    val activity = context.mediaViewerFindActivity()
                    if (activity != null) {
                        runCatching {
                            activity.enterPictureInPictureMode(
                                PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                            )
                        }
                    }
                }) {
                    Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "تصویر در تصویر", tint = Color.White)
                }
            }
        }

        Spacer(Modifier.weight(1f))
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = true
                    keepScreenOn = true
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.weight(1f))

        if (caption.isNotBlank()) {
            Text(
                caption,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                fontSize = 14.sp
            )
        }
    }
}

private tailrec fun Context.mediaViewerFindActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.mediaViewerFindActivity()
    else -> null
}
