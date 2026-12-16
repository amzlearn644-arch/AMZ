package com.amz.music

import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF171E2A)
private val InkSoft = Color(0xFF202A39)
private val Paper = Color(0xFFF4F0E8)
private val PaperCard = Color(0xFFFFFCF6)
private val Gold = Color(0xFFC6A16D)
private val GoldDark = Color(0xFF977346)
private val TextLight = Color(0xFFF3EEE5)
private val TextMuted = Color(0xFF9BA5B3)
private val TextDark = Color(0xFF252B34)
private val TextDarkMuted = Color(0xFF717987)
private val Green = Color(0xFF65B99C)

private fun tr(en: String, fa: String, persian: Boolean) = if (persian) fa else en
private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun AMZMusicApp(
    controller: MediaController?,
    onPlayExternalFile: (Uri) -> Unit
) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context.applicationContext) }
    var persian by remember { mutableStateOf(store.isPersian) }
    var darkTheme by remember { mutableStateOf(store.isDarkTheme) }
    var hasAudioPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED)
    }
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var scanKey by remember { mutableIntStateOf(0) }
    var favorites by remember { mutableStateOf(store.favorites()) }
    var playlists by remember { mutableStateOf(store.playlists()) }
    var recentIds by remember { mutableStateOf(store.recentIds()) }

    var mainTab by rememberSaveable { mutableStateOf("Library") }
    var libraryTab by rememberSaveable { mutableStateOf("Songs") }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("Title") }
    var currentId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0L) }
    var currentDuration by remember { mutableStateOf(0L) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var shuffleEnabled by remember { mutableStateOf(false) }

    var pendingPlaylistTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var lyricText by remember { mutableStateOf("") }
    var lyricLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var currentSpeed by remember { mutableFloatStateOf(1f) }
    var eqPresetNames by remember { mutableStateOf<List<Pair<Short, String>>>(emptyList()) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
        if (granted) scanKey++
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPlayExternalFile(uri)
    }
    val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && currentId != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                store.saveLyrics(currentId!!, text)
                lyricText = text
                lyricLines = parseLyrics(text)
                mainTab = "Lyrics"
            }
        }
    }

    LaunchedEffect(hasAudioPermission, scanKey) {
        if (hasAudioPermission) {
            tracks = withContext(Dispatchers.IO) { runCatching { MediaCatalog(context).scan() }.getOrDefault(emptyList()) }
            favorites = store.favorites()
            playlists = store.playlists()
            recentIds = store.recentIds()
        } else {
            tracks = emptyList()
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentId = mediaItem?.mediaId?.toLongOrNull()
                currentId?.let { store.addRecent(it); recentIds = store.recentIds() }
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onRepeatModeChanged(mode: Int) { repeatMode = mode }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffleEnabled = shuffleModeEnabled }
            override fun onPlaybackStateChanged(playbackState: Int) {
                currentDuration = controller?.duration?.coerceAtLeast(0L) ?: 0L
            }
        }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }

    LaunchedEffect(controller) {
        if (controller != null) {
            while (true) {
                currentId = controller.currentMediaItem?.mediaId?.toLongOrNull()
                isPlaying = controller.isPlaying
                currentPosition = controller.currentPosition.coerceAtLeast(0L)
                currentDuration = controller.duration.coerceAtLeast(0L)
                repeatMode = controller.repeatMode
                shuffleEnabled = controller.shuffleModeEnabled
                delay(350L)
            }
        }
    }

    LaunchedEffect(currentId) {
        lyricText = currentId?.let { store.lyrics(it).orEmpty() }.orEmpty()
        lyricLines = parseLyrics(lyricText)
    }

    val currentTrack = tracks.firstOrNull { it.id == currentId }
    val currentTitle = currentTrack?.title
        ?: controller?.currentMediaItem?.mediaMetadata?.title?.toString()
        ?: tr("Nothing playing", "چیزی در حال پخش نیست", persian)
    val currentArtist = currentTrack?.artist
        ?: controller?.currentMediaItem?.mediaMetadata?.artist?.toString()
        ?: tr("Choose a song from your library", "از کتابخانه یک آهنگ انتخاب کن", persian)
    val artworkUri = currentTrack?.artworkUri

    BackHandler(enabled = mainTab == "Player" || mainTab == "Queue" || mainTab == "Lyrics" || mainTab == "PlaylistDetail") {
        mainTab = when (mainTab) {
            "Lyrics", "Queue" -> "Player"
            "PlaylistDetail" -> "Playlists"
            else -> "Library"
        }
    }

    val colors = if (darkTheme) darkColorScheme(
        primary = Gold,
        secondary = Green,
        background = Ink,
        surface = InkSoft,
        onPrimary = Ink,
        onBackground = TextLight,
        onSurface = TextLight
    ) else lightColorScheme(
        primary = GoldDark,
        secondary = Green,
        background = Paper,
        surface = PaperCard,
        onPrimary = Color.White,
        onBackground = TextDark,
        onSurface = TextDark
    )

    androidx.compose.runtime.CompositionLocalProvider(
        LocalLayoutDirection provides if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        MaterialTheme(colorScheme = colors) {
            val bg = if (darkTheme) Ink else Paper
            val panel = if (darkTheme) InkSoft else PaperCard
            val fg = if (darkTheme) TextLight else TextDark
            val muted = if (darkTheme) TextMuted else TextDarkMuted

            Scaffold(
                containerColor = bg,
                bottomBar = {
                    Column {
                        if (controller?.currentMediaItem != null && mainTab != "Player" && mainTab != "Queue" && mainTab != "Lyrics") {
                            MiniPlayer(
                                title = currentTitle,
                                artist = currentArtist,
                                playing = isPlaying,
                                dark = darkTheme,
                                artwork = artworkUri,
                                onOpen = { mainTab = "Player" },
                                onPlayPause = { if (controller.isPlaying) controller.pause() else controller.play() },
                                onNext = { controller.seekToNext() }
                            )
                        }
                        NavigationBar(containerColor = panel, contentColor = fg) {
                            val destinations = listOf(
                                Triple("Library", Icons.Filled.LibraryMusic, tr("Library", "کتابخانه", persian)),
                                Triple("Playlists", Icons.Filled.PlaylistPlay, tr("Playlists", "پلی‌لیست‌ها", persian)),
                                Triple("Settings", Icons.Filled.Settings, tr("Settings", "تنظیمات", persian))
                            )
                            destinations.forEach { item ->
                                NavigationBarItem(
                                    selected = mainTab == item.first || (mainTab == "PlaylistDetail" && item.first == "Playlists"),
                                    onClick = { mainTab = item.first },
                                    icon = { Icon(item.second, contentDescription = item.third) },
                                    label = { Text(item.third, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (mainTab) {
                        "Library" -> LibraryScreen(
                            tracks = tracks,
                            favorites = favorites,
                            recentIds = recentIds,
                            selectedTab = libraryTab,
                            search = search,
                            sortMode = sortMode,
                            hasPermission = hasAudioPermission,
                            persian = persian,
                            dark = darkTheme,
                            onSearch = { search = it },
                            onSelectTab = { libraryTab = it },
                            onRequestPermission = { permissionLauncher.launch(audioPermission()) },
                            onPlay = { list, index -> playTracks(controller, list, index, store) },
                            onFavorite = { id -> favorites = store.toggleFavorite(id) },
                            onAddQueue = { track ->
                                controller?.let { player ->
                                    if (player.mediaItemCount == 0) {
                                        player.setMediaItem(mediaItem(track))
                                        player.prepare()
                                    } else {
                                        player.addMediaItem(player.mediaItemCount, mediaItem(track))
                                    }
                                }
                            },
                            onPlayNext = { track ->
                                controller?.let { player ->
                                    if (player.mediaItemCount == 0) {
                                        player.setMediaItem(mediaItem(track))
                                        player.prepare()
                                        player.play()
                                    } else {
                                        val insertAt = (player.currentMediaItemIndex + 1).coerceAtLeast(0)
                                        player.addMediaItem(insertAt, mediaItem(track))
                                    }
                                }
                            },
                            onAddToPlaylist = { pendingPlaylistTrack = it; showAddToPlaylist = true },
                            onImport = { audioPicker.launch(arrayOf("audio/*")) },
                            onSort = { showSortDialog = true }
                        )
                        "Playlists" -> PlaylistsScreen(
                            playlists = playlists,
                            tracks = tracks,
                            persian = persian,
                            dark = darkTheme,
                            onCreate = { showCreatePlaylist = true },
                            onOpen = { id -> selectedPlaylistId = id; mainTab = "PlaylistDetail" },
                            onDelete = { id -> playlists = store.deletePlaylist(id) }
                        )
                        "PlaylistDetail" -> {
                            val playlist = playlists.firstOrNull { it.id == selectedPlaylistId }
                            PlaylistDetailScreen(
                                playlist = playlist,
                                tracks = tracks.filter { it.id in (playlist?.trackIds ?: emptyList()) },
                                favorites = favorites,
                                persian = persian,
                                dark = darkTheme,
                                onBack = { mainTab = "Playlists" },
                                onPlay = { list, index -> playTracks(controller, list, index, store) },
                                onRemove = { id ->
                                    selectedPlaylistId?.let { playlists = store.removeFromPlaylist(it, id) }
                                },
                                onFavorite = { id -> favorites = store.toggleFavorite(id) },
                                onAdd = { mainTab = "Library" }
                            )
                        }
                        "Settings" -> SettingsScreen(
                            persian = persian,
                            dark = darkTheme,
                            hasPermission = hasAudioPermission,
                            onLanguage = { value -> persian = value; store.isPersian = value },
                            onTheme = { value -> darkTheme = value; store.isDarkTheme = value },
                            onPermission = { permissionLauncher.launch(audioPermission()) },
                            onOpenSystemSettings = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
                            },
                            onRescan = { scanKey++ },
                            onImport = { audioPicker.launch(arrayOf("audio/*")) }
                        )
                        "Player" -> FullPlayerScreen(
                            title = currentTitle,
                            artist = currentArtist,
                            artwork = artworkUri,
                            playing = isPlaying,
                            position = currentPosition,
                            duration = currentDuration,
                            repeatMode = repeatMode,
                            shuffle = shuffleEnabled,
                            persian = persian,
                            dark = darkTheme,
                            onBack = { mainTab = "Library" },
                            onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                            onPrevious = { controller?.seekToPrevious() },
                            onNext = { controller?.seekToNext() },
                            onSeek = { controller?.seekTo(it) },
                            onShuffle = { controller?.shuffleModeEnabled = !shuffleEnabled },
                            onRepeat = {
                                controller?.repeatMode = when (repeatMode) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                            },
                            onQueue = { mainTab = "Queue" },
                            onEqualizer = {
                                eqPresetNames = PlaybackService.instance?.audioEffectPresets().orEmpty()
                                showEqualizer = true
                            },
                            onSleep = { showSleepDialog = true },
                            onSpeed = { showSpeedDialog = true },
                            onLyrics = {
                                if (lyricText.isBlank()) lyricsPicker.launch(arrayOf("*/*"))
                                else mainTab = "Lyrics"
                            },
                            persianLyricsAvailable = lyricText.isNotBlank()
                        )
                        "Queue" -> QueueScreen(
                            controller = controller,
                            tracks = tracks,
                            persian = persian,
                            dark = darkTheme,
                            onBack = { mainTab = "Player" },
                            onSelect = { index -> controller?.seekTo(index, 0L); controller?.play() },
                            onRemove = { index -> controller?.removeMediaItem(index) },
                            onClear = { controller?.clearMediaItems(); mainTab = "Library" },
                            onMove = { from, to -> controller?.moveMediaItem(from, to) }
                        )
                        "Lyrics" -> LyricsScreen(
                            lines = lyricLines,
                            position = currentPosition,
                            title = currentTitle,
                            persian = persian,
                            dark = darkTheme,
                            onBack = { mainTab = "Player" },
                            onImport = { lyricsPicker.launch(arrayOf("*/*")) }
                        )
                    }
                }
            }

            if (showCreatePlaylist) {
                AlertDialog(
                    onDismissRequest = { showCreatePlaylist = false; playlistName = "" },
                    title = { Text(tr("New playlist", "پلی‌لیست جدید", persian)) },
                    text = {
                        OutlinedTextField(
                            value = playlistName,
                            onValueChange = { playlistName = it },
                            singleLine = true,
                            label = { Text(tr("Playlist name", "نام پلی‌لیست", persian)) }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (playlistName.isNotBlank()) {
                                val existingIds = playlists.map { it.id }.toSet()
                                val selectedTrack = pendingPlaylistTrack
                                playlists = store.createPlaylist(playlistName)
                                val newPlaylist = playlists.firstOrNull { it.id !in existingIds }
                                if (selectedTrack != null && newPlaylist != null) {
                                    playlists = store.addToPlaylist(newPlaylist.id, selectedTrack.id)
                                }
                                pendingPlaylistTrack = null
                                showAddToPlaylist = false
                                showCreatePlaylist = false
                                playlistName = ""
                            }
                        }) { Text(tr("Create", "ساختن", persian)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCreatePlaylist = false; playlistName = "" }) {
                            Text(tr("Cancel", "انصراف", persian))
                        }
                    }
                )
            }

            if (showAddToPlaylist && pendingPlaylistTrack != null) {
                AlertDialog(
                    onDismissRequest = { showAddToPlaylist = false; pendingPlaylistTrack = null },
                    title = { Text(tr("Add to playlist", "افزودن به پلی‌لیست", persian)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (playlists.isEmpty()) {
                                Text(tr("You have no playlists yet.", "هنوز پلی‌لیستی نساخته‌ای.", persian))
                            } else {
                                playlists.forEach { playlist ->
                                    TextButton(
                                        onClick = {
                                            playlists = store.addToPlaylist(playlist.id, pendingPlaylistTrack!!.id)
                                            showAddToPlaylist = false
                                            pendingPlaylistTrack = null
                                        }
                                    ) {
                                        Text("${playlist.name}  •  ${playlist.trackIds.size}")
                                    }
                                }
                            }
                            OutlinedButton(onClick = {
                                showAddToPlaylist = false
                                showCreatePlaylist = true
                            }) { Text(tr("Create playlist", "ساخت پلی‌لیست", persian)) }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showAddToPlaylist = false; pendingPlaylistTrack = null }) { Text(tr("Done", "تمام", persian)) }
                    }
                )
            }

            if (showSortDialog) {
                AlertDialog(
                    onDismissRequest = { showSortDialog = false },
                    title = { Text(tr("Sort music", "مرتب‌سازی آهنگ‌ها", persian)) },
                    text = {
                        Column {
                            listOf("Title", "Artist", "Recently added", "Duration").forEach { option ->
                                TextButton(onClick = { sortMode = option; showSortDialog = false }) {
                                    Text(tr(option, when (option) {
                                        "Artist" -> "هنرمند"
                                        "Recently added" -> "تازه اضافه‌شده"
                                        "Duration" -> "مدت زمان"
                                        else -> "عنوان"
                                    }, persian))
                                }
                            }
                        }
                    },
                    confirmButton = {}
                )
            }

            if (showSleepDialog) {
                AlertDialog(
                    onDismissRequest = { showSleepDialog = false },
                    title = { Text(tr("Sleep timer", "تایمر خواب", persian)) },
                    text = {
                        Column {
                            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                                TextButton(onClick = {
                                    PlaybackService.instance?.setSleepTimer(minutes)
                                    showSleepDialog = false
                                }) { Text(tr("$minutes minutes", "$minutes دقیقه", persian)) }
                            }
                            TextButton(onClick = {
                                PlaybackService.instance?.cancelSleepTimer()
                                showSleepDialog = false
                            }) { Text(tr("Cancel timer", "لغو تایمر", persian)) }
                        }
                    },
                    confirmButton = {}
                )
            }

            if (showSpeedDialog) {
                AlertDialog(
                    onDismissRequest = { showSpeedDialog = false },
                    title = { Text(tr("Playback speed", "سرعت پخش", persian)) },
                    text = {
                        Column {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                                TextButton(onClick = {
                                    currentSpeed = speed
                                    controller?.setPlaybackParameters(PlaybackParameters(speed))
                                    showSpeedDialog = false
                                }) { Text("${speed}×") }
                            }
                        }
                    },
                    confirmButton = {}
                )
            }

            if (showEqualizer) {
                AlertDialog(
                    onDismissRequest = { showEqualizer = false },
                    title = { Text(tr("Equalizer", "اکولایزر", persian)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("Choose an audio preset", "حالت صدای دلخواه را انتخاب کن", persian), color = muted)
                            eqPresetNames.forEach { (id, name) ->
                                TextButton(onClick = { PlaybackService.instance?.useAudioEffectPreset(id) }) { Text(name) }
                            }
                            if (eqPresetNames.isEmpty()) {
                                Text(tr("Equalizer is not supported by this device or audio session.", "اکولایزر در این دستگاه یا نشست صوتی پشتیبانی نمی‌شود.", persian))
                            }
                            var bassOn by remember { mutableStateOf(PlaybackService.instance?.isBassBoostEnabled() == true) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Bass boost", "تقویت بیس", persian), modifier = Modifier.weight(1f))
                                Switch(checked = bassOn, onCheckedChange = {
                                    bassOn = it
                                    PlaybackService.instance?.setBassBoostEnabled(it)
                                })
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showEqualizer = false }) {
                            Text(tr("Close", "بستن", persian))
                        }
                    }
                )
            }
        }
    }
}

private fun playTracks(
    controller: MediaController?,
    tracks: List<MusicTrack>,
    startIndex: Int,
    store: LibraryStore
) {
    if (controller == null || tracks.isEmpty()) return
    val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
    val items = tracks.map { mediaItem(it) }
    controller.setMediaItems(items, safeIndex, 0L)
    controller.prepare()
    controller.play()
    store.addRecent(tracks[safeIndex].id)
}

private fun mediaItem(track: MusicTrack): MediaItem =
    MediaItem.Builder()
        .setMediaId(track.id.toString())
        .setUri(track.contentUri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.artworkUri)
                .build()
        )
        .build()

private fun parseLyrics(raw: String): List<LyricLine> {
    val pattern = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\](.*)")
    return raw.lineSequence().flatMap { line ->
        pattern.findAll(line).map { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fractionText = match.groupValues[3]
            val fraction = when (fractionText.length) {
                1 -> fractionText.toLongOrNull()?.times(100L) ?: 0L
                2 -> fractionText.toLongOrNull()?.times(10L) ?: 0L
                3 -> fractionText.toLongOrNull() ?: 0L
                else -> 0L
            }
            LyricLine((minutes * 60_000L) + (seconds * 1_000L) + fraction, match.groupValues[4].trim())
        }
    }.toList().sortedBy { it.timeMs }
}

@Composable
private fun LibraryScreen(
    tracks: List<MusicTrack>,
    favorites: Set<Long>,
    recentIds: List<Long>,
    selectedTab: String,
    search: String,
    sortMode: String,
    hasPermission: Boolean,
    persian: Boolean,
    dark: Boolean,
    onSearch: (String) -> Unit,
    onSelectTab: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onPlay: (List<MusicTrack>, Int) -> Unit,
    onFavorite: (Long) -> Unit,
    onAddQueue: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onImport: () -> Unit,
    onSort: () -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    val filtered = remember(tracks, favorites, recentIds, selectedTab, search, sortMode) {
        val base = when (selectedTab) {
            "Favorites" -> tracks.filter { it.id in favorites }
            "Recently played" -> recentIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
            else -> tracks
        }
        val textFiltered = base.filter {
            it.title.contains(search, true) || it.artist.contains(search, true) ||
                it.album.contains(search, true) || it.folder.contains(search, true)
        }
        when (sortMode) {
            "Artist" -> textFiltered.sortedBy { it.artist.lowercase() }
            "Recently added" -> textFiltered.sortedByDescending { it.dateAddedSeconds }
            "Duration" -> textFiltered.sortedByDescending { it.durationMs }
            else -> textFiltered.sortedBy { it.title.lowercase() }
        }
    }
    val tabs = listOf(
        "Songs" to tr("Songs", "آهنگ‌ها", persian),
        "Albums" to tr("Albums", "آلبوم‌ها", persian),
        "Artists" to tr("Artists", "هنرمندان", persian),
        "Folders" to tr("Folders", "پوشه‌ها", persian),
        "Favorites" to tr("Favorites", "علاقه‌مندی‌ها", persian),
        "Recently played" to tr("Recent", "اخیر", persian)
    )
    var openedGroup by remember { mutableStateOf<String?>(null) }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AMZ MUSIC", color = Gold, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text(tr("Your music, your way", "موسیقی تو، به سبک تو", persian), color = fg, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    Text("Made by Amin", color = muted, fontSize = 10.sp)
                }
                IconButton(onClick = onImport) {
                    Icon(Icons.Filled.Add, contentDescription = tr("Play a file", "پخش فایل", persian), tint = Gold)
                }
                IconButton(onClick = onSort) {
                    Icon(Icons.Filled.Sort, contentDescription = tr("Sort", "مرتب‌سازی", persian), tint = fg)
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(panel).padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = muted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                BasicTextField(
                    value = search,
                    onValueChange = onSearch,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = fg, fontSize = 13.sp),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (search.isEmpty()) Text(tr("Search songs, artists, albums…", "جست‌وجوی آهنگ، هنرمند، آلبوم…", persian), color = muted, fontSize = 13.sp)
                        inner()
                    }
                )
                if (search.isNotEmpty()) IconButton(onClick = { onSearch("") }, modifier = Modifier.size(25.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = muted, modifier = Modifier.size(16.dp))
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                tabs.forEach { (key, label) ->
                    val selected = selectedTab == key
                    FilledTonalButton(
                        onClick = { openedGroup = null; onSelectTab(key) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (selected) Gold else panel,
                            contentColor = if (selected) Ink else fg
                        ),
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                    ) { Text(label, fontSize = 11.sp) }
                }
            }
        }

        if (!hasPermission) {
            item {
                PermissionCard(persian, dark, onRequestPermission)
            }
        } else if (tracks.isEmpty()) {
            item {
                EmptyLibraryCard(persian, dark, onImport)
            }
        } else if (selectedTab == "Albums" || selectedTab == "Artists" || selectedTab == "Folders") {
            if (openedGroup == null) {
                val grouped = when (selectedTab) {
                    "Albums" -> tracks.groupBy { it.album }
                    "Artists" -> tracks.groupBy { it.artist }
                    else -> tracks.groupBy { it.folder }
                }.toList().filter { (name, list) ->
                    name.contains(search, true) || list.any {
                        it.title.contains(search, true) || it.artist.contains(search, true)
                    }
                }.sortedBy { it.first.lowercase() }
                item {
                    Text(
                        tr("${grouped.size} collections", "${grouped.size} مجموعه", persian),
                        color = muted, fontSize = 11.sp
                    )
                }
                items(grouped, key = { it.first }) { (name, list) ->
                    CollectionRow(
                        name = name,
                        subtitle = when (selectedTab) {
                            "Albums" -> list.firstOrNull()?.artist ?: ""
                            "Artists" -> tr("${list.size} tracks", "${list.size} آهنگ", persian)
                            else -> tr("${list.size} tracks", "${list.size} آهنگ", persian)
                        },
                        track = list.firstOrNull(),
                        dark = dark,
                        onClick = { openedGroup = name }
                    )
                }
            } else {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openedGroup = null }) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = fg) }
                        Text(openedGroup ?: "", color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                val selectedTracks = tracks.filter {
                    when (selectedTab) {
                        "Albums" -> it.album == openedGroup
                        "Artists" -> it.artist == openedGroup
                        else -> it.folder == openedGroup
                    }
                }.sortedBy { it.title }
                items(selectedTracks, key = { it.id }) { track ->
                    TrackRow(
                        track, track.id in favorites, persian, dark,
                        onClick = { onPlay(selectedTracks, selectedTracks.indexOf(track)) },
                        onFavorite = { onFavorite(track.id) },
                        onMore = { menuTrack = track }
                    )
                }
            }
        } else {
            item {
                Text(
                    tr("${filtered.size} tracks", "${filtered.size} آهنگ", persian),
                    color = muted, fontSize = 11.sp
                )
            }
            items(filtered, key = { it.id }) { track ->
                TrackRow(
                    track, track.id in favorites, persian, dark,
                    onClick = { onPlay(filtered, filtered.indexOf(track)) },
                    onFavorite = { onFavorite(track.id) },
                    onMore = { menuTrack = track }
                )
            }
        }
    }

    if (menuTrack != null) {
        val track = menuTrack!!
        AlertDialog(
            onDismissRequest = { menuTrack = null },
            title = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    TextButton(onClick = { onPlayNext(track); menuTrack = null }) {
                        Text(tr("Play next", "پخش بعدی", persian))
                    }
                    TextButton(onClick = { onAddQueue(track); menuTrack = null }) {
                        Text(tr("Add to queue", "افزودن به صف پخش", persian))
                    }
                    TextButton(onClick = { onAddToPlaylist(track); menuTrack = null }) {
                        Text(tr("Add to playlist", "افزودن به پلی‌لیست", persian))
                    }
                    TextButton(onClick = { onFavorite(track.id); menuTrack = null }) {
                        Text(if (track.id in favorites) tr("Remove favorite", "حذف از علاقه‌مندی‌ها", persian) else tr("Add to favorites", "افزودن به علاقه‌مندی‌ها", persian))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuTrack = null }) { Text(tr("Close", "بستن", persian)) } }
        )
    }
}

@Composable
private fun PermissionCard(persian: Boolean, dark: Boolean, onGrant: () -> Unit) {
    val panel = if (dark) InkSoft else PaperCard
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(19.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = Gold, modifier = Modifier.size(28.dp))
            Text(tr("Allow music access", "اجازه دسترسی به موسیقی", persian), color = fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                tr("AMZ Music needs audio permission to scan songs stored on your device. Your music stays on your phone.",
                    "برای اسکن آهنگ‌های ذخیره‌شده در گوشی، AMZ Music به مجوز فایل‌های صوتی نیاز دارد. موسیقی تو روی گوشی خودت می‌ماند.", persian),
                color = muted, fontSize = 12.sp, lineHeight = 18.sp
            )
            Button(onClick = onGrant, colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                Text(tr("Grant permission", "دادن مجوز", persian), color = Ink)
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(persian: Boolean, dark: Boolean, onImport: () -> Unit) {
    val panel = if (dark) InkSoft else PaperCard
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Headphones, contentDescription = null, tint = Gold, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(12.dp))
            Text(tr("Your library is empty", "کتابخانه خالی است", persian), color = fg, fontWeight = FontWeight.Bold)
            Text(tr("Add audio files to your phone or open one directly.", "فایل صوتی به گوشی اضافه کن یا یک فایل را مستقیم باز کن.", persian), color = muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onImport) { Text(tr("Open audio file", "باز کردن فایل صوتی", persian)) }
        }
    }
}

@Composable
private fun TrackRow(
    track: MusicTrack,
    favorite: Boolean,
    persian: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onMore: () -> Unit
) {
    val panel = if (dark) InkSoft else PaperCard
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(panel).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumCover(track.artworkUri, track.title, 48.dp, dark)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${track.artist}  •  ${track.album}", color = muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatDuration(track.durationMs), color = muted, fontSize = 9.sp)
        }
        IconButton(onClick = onFavorite) {
            Icon(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Favorite", tint = if (favorite) Color(0xFFE17C7C) else muted, modifier = Modifier.size(19.dp))
        }
        Box {
            var expanded by remember { mutableStateOf(false) }
            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = muted) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text(tr("More options", "گزینه‌های بیشتر", persian)) }, onClick = { expanded = false; onMore() })
            }
        }
    }
}

@Composable
private fun CollectionRow(name: String, subtitle: String, track: MusicTrack?, dark: Boolean, onClick: () -> Unit) {
    val panel = if (dark) InkSoft else PaperCard
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(panel).clickable(onClick = onClick).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumCover(track?.artworkUri, name, 52.dp, dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = muted, fontSize = 10.sp)
        }
        Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun MiniPlayer(
    title: String,
    artist: String,
    playing: Boolean,
    dark: Boolean,
    artwork: Uri?,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val panel = if (dark) Color(0xFF26354A) else Color(0xFFE9E0D2)
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp)).background(panel).clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumCover(artwork, title, 40.dp, dark)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, color = muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onPlayPause) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play pause", tint = Gold)
        }
        IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = fg) }
    }
}

@Composable
private fun FullPlayerScreen(
    title: String,
    artist: String,
    artwork: Uri?,
    playing: Boolean,
    position: Long,
    duration: Long,
    repeatMode: Int,
    shuffle: Boolean,
    persian: Boolean,
    dark: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onQueue: () -> Unit,
    onEqualizer: () -> Unit,
    onSleep: () -> Unit,
    onSpeed: () -> Unit,
    onLyrics: () -> Unit,
    persianLyricsAvailable: Boolean
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    var isSeeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(position, duration, isSeeking) {
        if (!isSeeking) {
            seekValue = if (duration > 0L) position.toFloat() / duration.toFloat() else 0f
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = fg) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("NOW PLAYING", "در حال پخش", persian), color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(tr("AMZ Music", "AMZ Music", persian), color = fg, fontSize = 12.sp)
            }
            IconButton(onClick = onQueue) { Icon(Icons.Filled.QueueMusic, contentDescription = "Queue", tint = fg) }
        }
        Spacer(Modifier.weight(1f))
        AlbumCover(artwork, title, 250.dp, dark)
        Spacer(Modifier.height(25.dp))
        Text(title, color = fg, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(artist, color = muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(20.dp))
        Slider(
            value = seekValue.coerceIn(0f, 1f),
            onValueChange = { seekValue = it; isSeeking = true },
            onValueChangeFinished = {
                if (duration > 0L) onSeek((seekValue * duration).toLong())
                isSeeking = false
            },
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = Gold,
                activeTrackColor = Gold,
                inactiveTrackColor = if (dark) Color(0xFF435166) else Color(0xFFD7CDBE)
            )
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position), color = muted, fontSize = 10.sp)
            Text(formatDuration(duration), color = muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(15.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onShuffle) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle", tint = if (shuffle) Gold else muted, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = fg, modifier = Modifier.size(34.dp))
            }
            androidx.compose.material3.FloatingActionButton(
                onClick = onPlayPause,
                containerColor = Gold,
                contentColor = Ink,
                shape = CircleShape,
                modifier = Modifier.size(68.dp)
            ) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play pause", modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = onNext, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = fg, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onRepeat) {
                Icon(
                    if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) Gold else muted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            PlayerTool(Icons.Filled.Tune, tr("Equalizer", "اکولایزر", persian), panel, fg, onEqualizer)
            PlayerTool(Icons.Filled.Timer, tr("Sleep", "تایمر", persian), panel, fg, onSleep)
            PlayerTool(Icons.Filled.Speed, "1×", panel, fg, onSpeed)
            PlayerTool(Icons.Filled.MusicNote, tr("Lyrics", "متن آهنگ", persian), panel, fg, onLyrics)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun PlayerTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, panel: Color, fg: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Box(Modifier.size(38.dp).background(panel, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = Gold)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = fg, fontSize = 9.sp)
    }
}

@Composable
private fun QueueScreen(
    controller: MediaController?,
    tracks: List<MusicTrack>,
    persian: Boolean,
    dark: Boolean,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    val queue = remember(controller?.mediaItemCount, controller?.currentMediaItemIndex, tracks) {
        (0 until (controller?.mediaItemCount ?: 0)).map { index ->
            val item = controller?.getMediaItemAt(index)
            val id = item?.mediaId?.toLongOrNull()
            val track = tracks.firstOrNull { it.id == id }
            QueueEntry(
                index = index,
                id = item?.mediaId ?: index.toString(),
                title = track?.title ?: item?.mediaMetadata?.title?.toString().orEmpty().ifBlank { "Unknown track" },
                artist = track?.artist ?: item?.mediaMetadata?.artist?.toString().orEmpty(),
                artwork = track?.artworkUri,
                isCurrent = index == controller?.currentMediaItemIndex
            )
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(tr("Playing queue", "صف پخش", persian), color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(tr("${queue.size} tracks", "${queue.size} آهنگ", persian), color = muted, fontSize = 11.sp)
                }
                TextButton(onClick = onClear) { Text(tr("Clear", "پاک کردن", persian), color = Color(0xFFE17C7C)) }
            }
        }
        items(queue, key = { "${it.id}_${it.index}" }) { entry ->
            Row(
                Modifier.fillMaxWidth().background(panel, RoundedCornerShape(13.dp)).padding(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumCover(entry.artwork, entry.title, 42.dp, dark)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).clickable { onSelect(entry.index) }) {
                    Text(entry.title, color = if (entry.isCurrent) Gold else fg, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.artist, color = muted, fontSize = 10.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { if (entry.index > 0) onMove(entry.index, entry.index - 1) },
                        enabled = entry.index > 0,
                        modifier = Modifier.size(30.dp)
                    ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", tint = muted, modifier = Modifier.size(18.dp)) }
                    IconButton(
                        onClick = { if (entry.index < queue.lastIndex) onMove(entry.index, entry.index + 1) },
                        enabled = entry.index < queue.lastIndex,
                        modifier = Modifier.size(30.dp)
                    ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", tint = muted, modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = { onRemove(entry.index) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private data class QueueEntry(
    val index: Int,
    val id: String,
    val title: String,
    val artist: String,
    val artwork: Uri?,
    val isCurrent: Boolean
)

@Composable
private fun PlaylistsScreen(
    playlists: List<UserPlaylist>,
    tracks: List<MusicTrack>,
    persian: Boolean,
    dark: Boolean,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Your playlists", "پلی‌لیست‌های تو", persian), color = fg, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text(tr("Made for every mood", "برای هر حال‌وهوا", persian), color = muted, fontSize = 11.sp)
                }
                Button(onClick = onCreate, colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Ink)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("New", "جدید", persian), color = Ink)
                }
            }
        }
        if (playlists.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = panel)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.PlaylistPlay, contentDescription = null, tint = Gold, modifier = Modifier.size(38.dp))
                        Text(tr("No playlists yet", "هنوز پلی‌لیستی نداری", persian), color = fg, fontWeight = FontWeight.Bold)
                        Text(tr("Create one and add your favorite tracks.", "یک پلی‌لیست بساز و آهنگ‌های دلخواهت را اضافه کن.", persian), color = muted, fontSize = 11.sp)
                    }
                }
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panel).clickable { onOpen(playlist.id) }.padding(13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(50.dp).background(Color(0xFF303A4A), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlaylistPlay, contentDescription = null, tint = Gold, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(tr("${playlist.trackIds.size} tracks", "${playlist.trackIds.size} آهنگ", persian), color = muted, fontSize = 10.sp)
                }
                IconButton(onClick = { onDelete(playlist.id) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = muted) }
            }
        }
    }
}

@Composable
private fun PlaylistDetailScreen(
    playlist: UserPlaylist?,
    tracks: List<MusicTrack>,
    favorites: Set<Long>,
    persian: Boolean,
    dark: Boolean,
    onBack: () -> Unit,
    onPlay: (List<MusicTrack>, Int) -> Unit,
    onRemove: (Long) -> Unit,
    onFavorite: (Long) -> Unit,
    onAdd: () -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(playlist?.name ?: tr("Playlist", "پلی‌لیست", persian), color = fg, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(tr("${tracks.size} tracks", "${tracks.size} آهنگ", persian), color = muted, fontSize = 11.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Button(onClick = { if (tracks.isNotEmpty()) onPlay(tracks, 0) }, enabled = tracks.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Ink)
                    Text(tr("Play all", "پخش همه", persian), color = Ink)
                }
                OutlinedButton(onClick = onAdd) { Text(tr("Add songs", "افزودن آهنگ", persian)) }
            }
        }
        items(tracks, key = { it.id }) { track ->
            TrackRow(track, track.id in favorites, persian, dark,
                onClick = { onPlay(tracks, tracks.indexOf(track)) },
                onFavorite = { onFavorite(track.id) },
                onMore = { onRemove(track.id) }
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    persian: Boolean,
    dark: Boolean,
    hasPermission: Boolean,
    onLanguage: (Boolean) -> Unit,
    onTheme: (Boolean) -> Unit,
    onPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onRescan: () -> Unit,
    onImport: () -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            Text(tr("Settings", "تنظیمات", persian), color = fg, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(tr("Make AMZ Music yours", "AMZ Music را مطابق سلیقه‌ات تنظیم کن", persian), color = muted, fontSize = 11.sp)
        }
        item {
            SettingsCard(panel, fg, muted, tr("Language", "زبان", persian), tr("Choose the app language", "زبان برنامه را انتخاب کن", persian)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterOption("English", !persian) { onLanguage(false) }
                    FilterOption("فارسی", persian) { onLanguage(true) }
                }
            }
        }
        item {
            SettingsCard(panel, fg, muted, tr("Appearance", "ظاهر", persian), tr("Classic light or dark interface", "رابط کلاسیک روشن یا تاریک", persian)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Dark theme", "پوسته تاریک", persian), color = fg, modifier = Modifier.weight(1f))
                    Switch(checked = dark, onCheckedChange = onTheme)
                }
            }
        }
        item {
            SettingsCard(panel, fg, muted, tr("Music library permission", "مجوز کتابخانه موسیقی", persian),
                if (hasPermission) tr("Granted. Your local audio library is available.", "دسترسی فعال است و کتابخانه موسیقی محلی در دسترس است.", persian)
                else tr("Grant access so AMZ Music can scan audio files.", "برای اسکن فایل‌های صوتی، دسترسی بده.", persian)
            ) {
                OutlinedButton(onClick = onPermission) { Text(tr(if (hasPermission) "Permission settings" else "Grant permission", if (hasPermission) "تنظیم مجوز" else "دادن مجوز", persian)) }
            }
        }
        item {
            SettingsCard(panel, fg, muted, tr("Library tools", "ابزارهای کتابخانه", persian), tr("Refresh the music index or open a single audio file.", "فهرست موسیقی را تازه‌سازی کن یا یک فایل صوتی را باز کن.", persian)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRescan) { Text(tr("Rescan", "اسکن دوباره", persian)) }
                    OutlinedButton(onClick = onImport) { Text(tr("Open file", "بازکردن فایل", persian)) }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AMZ Music", color = fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Version 1.0.0", color = muted, fontSize = 11.sp)
                    Text("Made by Amin", color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(tr("Offline music player for Android.", "موزیک‌پلیر آفلاین اندروید.", persian), color = muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    panel: Color,
    fg: Color,
    muted: Color,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = muted, fontSize = 11.sp)
            content()
        }
    }
}

@Composable
private fun FilterOption(label: String, selected: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (selected) Gold else InkSoft,
            contentColor = if (selected) Ink else TextLight
        )
    ) { Text(label) }
}

@Composable
private fun LyricsScreen(
    lines: List<LyricLine>,
    position: Long,
    title: String,
    persian: Boolean,
    dark: Boolean,
    onBack: () -> Unit,
    onImport: () -> Unit
) {
    val fg = if (dark) TextLight else TextDark
    val muted = if (dark) TextMuted else TextDarkMuted
    val panel = if (dark) InkSoft else PaperCard
    val activeIndex = lines.indexOfLast { it.timeMs <= position }.coerceAtLeast(0)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(tr("Lyrics", "متن آهنگ", persian), color = fg, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(title, color = muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onImport) { Icon(Icons.Filled.Add, contentDescription = "Import lyrics", tint = Gold) }
            }
        }
        if (lines.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = panel)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("No synced lyrics", "متن هماهنگ‌شده‌ای وجود ندارد", persian), color = fg, fontWeight = FontWeight.Bold)
                        Text(tr("Import an .LRC lyrics file for this song.", "برای این آهنگ یک فایل متن با فرمت LRC وارد کن.", persian), color = muted, fontSize = 11.sp)
                        OutlinedButton(onClick = onImport) { Text(tr("Import LRC", "وارد کردن LRC", persian)) }
                    }
                }
            }
        } else {
            items(lines.indices.toList()) { index ->
                Text(
                    lines[index].text,
                    color = if (index == activeIndex) Gold else muted,
                    fontSize = if (index == activeIndex) 19.sp else 15.sp,
                    fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (index == activeIndex) panel else Color.Transparent)
                        .padding(vertical = 10.dp, horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AlbumCover(uri: Uri?, title: String, size: androidx.compose.ui.unit.Dp, dark: Boolean) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Album art",
            modifier = Modifier.size(size).clip(RoundedCornerShape(13.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier.size(size).clip(RoundedCornerShape(13.dp))
                .background(if (dark) Color(0xFF303A4A) else Color(0xFFE6D8C2)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♪",
                color = if (dark) Gold else GoldDark,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatDuration(milliseconds: Long): String {
    if (milliseconds <= 0L) return "0:00"
    val seconds = milliseconds / 1000L
    val minutes = seconds / 60L
    val remaining = seconds % 60L
    val hours = minutes / 60L
    return if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60L, remaining)
    else String.format(Locale.US, "%d:%02d", minutes, remaining)
}
