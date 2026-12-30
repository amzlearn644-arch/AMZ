package com.amz.messenger

import android.os.Bundle
import me.pushy.sdk.Pushy
import android.util.Log
import android.os.Build
import android.graphics.Color as SystemBarColor
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.setContent
import com.amz.messenger.telegramport.TelegramRootContainer
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.data.AuthRepository
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.Profile
import com.amz.messenger.data.ChatPresence
import com.amz.messenger.data.SupabaseProvider
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeJoinsAs
import io.github.jan.supabase.realtime.decodeLeavesAs
import io.github.jan.supabase.realtime.track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

private fun readCachedProfile(context: android.content.Context, userId: String): Profile? =
    runCatching {
        val raw = context.getSharedPreferences("rozhinagram_offline_profile", android.content.Context.MODE_PRIVATE)
            .getString(userId, null) ?: return null
        Json { ignoreUnknownKeys = true }.decodeFromString<Profile>(raw)
    }.getOrNull()

private fun writeCachedProfile(context: android.content.Context, profile: Profile) {
    runCatching {
        val raw = Json { encodeDefaults = true }.encodeToString(profile)
        context.getSharedPreferences("rozhinagram_offline_profile", android.content.Context.MODE_PRIVATE)
            .edit().putString(profile.id, raw).apply()
    }.onFailure { Log.w("Rozhinagram-Offline", "Could not cache the signed-in profile", it) }
}

object GlobalRealtimeStatus {
    var connected by mutableStateOf(false)
}

object AMZThemeState {
    var dark = true
    var setDark: (Boolean) -> Unit = {}
}

object AMZLanguageState {
    var language by mutableStateOf("fa")
    var setLanguage: (String) -> Unit = {}
    val isEnglish: Boolean get() = language == "en"
}

object MessengerChatStyleState {
    var accentIndex by mutableIntStateOf(0)
    var wallpaperIndex by mutableIntStateOf(0)
    var messageFontSize by mutableFloatStateOf(14f)
    val accentPalette = listOf(
        Color(0xFF2B5278), Color(0xFF229ED9), Color(0xFF16A085),
        Color(0xFF8E63CE), Color(0xFFE05C91), Color(0xFFE28B36), Color(0xFF4D83C5)
    )
    val wallpaperPalette = listOf(
        Color(0xFF0E1621), Color(0xFF17212B), Color(0xFF142A3A),
        Color(0xFF102B2A), Color(0xFF241D32), Color(0xFF31232A), Color(0xFFF0F3F6)
    )
    fun accentColor(): Color = accentPalette[accentIndex.coerceIn(0, accentPalette.lastIndex)]
    fun wallpaperColor(): Color = wallpaperPalette[wallpaperIndex.coerceIn(0, wallpaperPalette.lastIndex)]
}

class MainActivity : FragmentActivity() {
    override fun onStart() {
        super.onStart()
        getSharedPreferences("rozhinagram_notification_runtime", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("app_in_foreground", true).apply()
    }

    override fun onStop() {
        getSharedPreferences("rozhinagram_notification_runtime", MODE_PRIVATE)
            .edit().putBoolean("app_in_foreground", false).apply()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Re-establish Pushy's socket listener after a user force-stops and relaunches the app.
        runCatching { Pushy.listen(this) }
            .onFailure { Log.e("Rozhinagram-Push", "Could not restart Pushy listener", it) }

        // Keep both system bars visually integrated with the Telegram-like dark surface.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = SystemBarColor.rgb(14, 22, 33)
        window.navigationBarColor = SystemBarColor.rgb(14, 22, 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val composeHost = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { AMZMessengerTheme { AppLockGate { MessengerRoot() } } }
        }
        setContentView(
            TelegramRootContainer(this).apply {
                addView(
                    composeHost,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        )
    }
}

@Composable
private fun AMZMessengerTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("amz_ui_preferences", android.content.Context.MODE_PRIVATE)
    }
    var dark by remember(preferences) {
        mutableStateOf(preferences.getBoolean("dark_theme", true))
    }
    var language by remember(preferences) {
        mutableStateOf(preferences.getString("app_language", "fa") ?: "fa")
    }
    LaunchedEffect(preferences) {
        MessengerChatStyleState.accentIndex = preferences.getInt("chat_accent_index", 0).coerceIn(0, MessengerChatStyleState.accentPalette.lastIndex)
        MessengerChatStyleState.wallpaperIndex = preferences.getInt("chat_wallpaper_index", 0).coerceIn(0, MessengerChatStyleState.wallpaperPalette.lastIndex)
        MessengerChatStyleState.messageFontSize = preferences.getFloat("chat_font_size", 14f).coerceIn(12f, 22f)
    }
    val accentIndex = MessengerChatStyleState.accentIndex
    val wallpaperIndex = MessengerChatStyleState.wallpaperIndex
    val messageFontSize = MessengerChatStyleState.messageFontSize
    SideEffect {
        preferences.edit()
            .putBoolean("dark_theme", dark)
            .putString("app_language", language)
            .putInt("chat_accent_index", accentIndex)
            .putInt("chat_wallpaper_index", wallpaperIndex)
            .putFloat("chat_font_size", messageFontSize)
            .apply()
    }
    AMZLanguageState.language = language
    AMZLanguageState.setLanguage = { language = if (it == "en") "en" else "fa" }
    AMZThemeState.dark = dark
    AMZThemeState.setDark = { dark = it }

    // Follow the selected app theme instead of leaving system bars permanently dark.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? FragmentActivity)?.window ?: return@SideEffect
        val barColor = if (dark) {
            SystemBarColor.rgb(14, 22, 33)
        } else {
            SystemBarColor.rgb(242, 245, 248)
        }
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val colors = if (dark) darkColorScheme(
        primary = MessengerChatStyleState.accentColor(),
        secondary = MessengerChatStyleState.accentColor().copy(alpha = .80f),
        tertiary = MessengerChatStyleState.accentColor(),
        background = Color(0xFF0E1621),
        surface = Color(0xFF17212B),
        surfaceVariant = Color(0xFF1D2A38),
        onBackground = Color(0xFFE7EEF5),
        onSurface = Color(0xFFE7EEF5),
        onSurfaceVariant = Color(0xFFB2C0CD),
        outline = Color(0xFF334352)
    ) else lightColorScheme(
        primary = MessengerChatStyleState.accentColor(),
        secondary = MessengerChatStyleState.accentColor().copy(alpha = .80f),
        tertiary = MessengerChatStyleState.accentColor(),
        background = Color(0xFFF2F5F8),
        surface = Color.White,
        surfaceVariant = Color(0xFFE6EDF3),
        onBackground = Color(0xFF14212B),
        onSurface = Color(0xFF14212B),
        onSurfaceVariant = Color(0xFF5D6A75),
        outline = Color(0xFFD4DDE5)
    )
    // Language changes must not silently flip the entire app's layout direction.
    // Keep the device/current layout direction stable; individual text fields can
    // still set an explicit direction where mixed-language input requires it.
    MaterialTheme(colorScheme = colors) { content() }
}

@Composable
private fun MessengerRoot() {
    val auth = remember { AuthRepository() }
    val repository = remember { ChatRepository() }
    val scope = rememberCoroutineScope()
    var userId by remember { mutableStateOf<String?>(null) }
    val connectionStatus = rememberAmzConnectionStatus(repository, userId)
    var sessionReady by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileReady by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = androidx.compose.ui.platform.LocalContext.current as? FragmentActivity
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val onboardingPreferences = remember(appContext) {
        appContext.getSharedPreferences("rozhinagram_onboarding", android.content.Context.MODE_PRIVATE)
    }
    var permissionsSetupPending by remember { mutableStateOf(false) }
    LaunchedEffect(userId, profileReady, profile?.phoneNumber) {
        permissionsSetupPending = userId != null &&
            profileReady &&
            !profile?.phoneNumber.isNullOrBlank() &&
            onboardingPreferences.getString("pending_permissions_user", null) == userId
    }

    // Wait for Supabase Auth to finish loading the saved session from device storage.
    // This prevents the login screen from flashing on every cold app launch.
    LaunchedEffect(auth) {
        runCatching { auth.awaitSessionInitialization() }
        userId = auth.currentUserId()
        sessionReady = true
    }

    LaunchedEffect(userId) {
        val currentUserId = userId
        profileReady = false
        if (currentUserId != null) {
            // Restore the last authorized profile immediately so a previously
            // authenticated user can enter the app and see encrypted local data offline.
            val cachedProfile = readCachedProfile(appContext, currentUserId)
            if (cachedProfile != null) {
                profile = cachedProfile
                profileReady = true
            }

            val allowed = PushRegistration.registerCurrentDevice(appContext)
            if (!allowed) {
                auth.signOut(appContext)
                userId = null
                profile = null
                profileReady = false
                error = "دسترسی این دستگاه توسط حساب لغو شده است."
            } else {
                runCatching {
                    val freshProfile = repository.getProfile(currentUserId)
                    profile = freshProfile
                    writeCachedProfile(appContext, freshProfile)
                    profileReady = true
                    runCatching { repository.cleanupExpiredMedia() }
                }.onFailure {
                    if (!profileReady) error = safeUiError(it.message, "دریافت اطلاعات حساب انجام نشد.")
                    else Log.w("Rozhinagram-Offline", "Using the previously cached profile while offline", it)
                }
            }
        } else {
            profile = null
            profileReady = false
        }
    }

    // Pushy registration is intentionally independent from the Android 13+
    // notification permission result: Pushy.register(Activity) owns that prompt.
    // Re-register on each authenticated cold start so stale/missing server tokens
    // are repaired automatically without waiting for an FCM-style token callback.
    LaunchedEffect(userId, profileReady, activity) {
        if (userId != null && profileReady && activity != null) {
            val accessToken = auth.accessToken()
            if (!accessToken.isNullOrBlank()) {
                runCatching {
                    PushyDeviceRegistration.register(activity, accessToken)
                }.onFailure {
                    Log.e("Rozhinagram-Push", "Pushy device registration failed; it will retry on next app launch", it)
                }
            } else {
                Log.w("Rozhinagram-Push", "Pushy registration skipped because the authenticated session has no access token")
            }
        }
    }

    LaunchedEffect(userId, lifecycleOwner, profile?.lastSeenVisibility, profile?.displayName) {
        val currentUserId = userId ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val deviceId = UUID.randomUUID().toString()
            val mayShareGlobally = profile?.lastSeenVisibility == "everyone"
            val presence = ChatPresence(
                userId = currentUserId,
                displayName = profile?.displayName ?: "کاربر",
                typing = false,
                deviceId = deviceId
            )
            val channel = SupabaseProvider.client.channel("amz:presence:global") {
                isPrivate = true
            }
            val presenceToken = auth.accessToken()
            if (presenceToken.isNullOrBlank()) {
                Log.w("AMZ-Realtime", "Global presence subscription has no access token")
            } else {
                channel.updateAuth(presenceToken)
            }
            val presenceEvents = channel.presenceChangeFlow()
            val presenceJob = launch(start = CoroutineStart.UNDISPATCHED) {
                presenceEvents.collect { action ->
                    val joins = runCatching { action.decodeJoinsAs<ChatPresence>() }.getOrDefault(emptyList())
                    val leaves = runCatching { action.decodeLeavesAs<ChatPresence>() }.getOrDefault(emptyList())
                    GlobalPresenceStore.applyChange(joins, leaves)
                }
            }
            var presenceSubscribed = false
            try {
                val globalSubscribe = withTimeoutOrNull(5_000) {
                    runCatching { channel.subscribe(blockUntilSubscribed = true) }
                }
                presenceSubscribed = globalSubscribe?.isSuccess == true
                GlobalRealtimeStatus.connected = presenceSubscribed
                if (!presenceSubscribed) {
                    Log.w("AMZ-Realtime", "Global realtime did not connect in time; presence tracking is disabled and REST fallback remains active")
                }
                if (presenceSubscribed && mayShareGlobally) {
                    try {
                        channel.track(presence)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (trackError: Exception) {
                        Log.w("AMZ-Realtime", "Global presence track skipped safely", trackError)
                    }
                }
                while (isActive) {
                    val deviceAllowed = runCatching {
                        repository.isCurrentDeviceAllowed(PushRegistration.currentDeviceId(appContext))
                    }.getOrDefault(true)
                    if (!deviceAllowed) {
                        runCatching { auth.signOut(appContext) }
                        userId = null
                        break
                    }
                    runCatching { repository.updateLastSeen(currentUserId) }
                    delay(45_000)
                }
            } finally {
                GlobalRealtimeStatus.connected = false
                GlobalPresenceStore.removeDevice(deviceId)
                presenceJob.cancel()
                withContext(NonCancellable) {
                    if (presenceSubscribed && mayShareGlobally) {
                        withTimeoutOrNull(1_200) { runCatching { channel.untrack() } }
                    }
                    withTimeoutOrNull(1_500) { runCatching { channel.unsubscribe() } }
                }
                GlobalPresenceStore.clear()
            }
        }
    }

    if (!sessionReady) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    } else if (userId == null) {
        LoginScreen(
            busy = busy,
            error = error,
            onClear = { error = null },
            onLogin = { username, password ->
                busy = true
                scope.launch {
                    runCatching { auth.signIn(username, password) }
                        .onSuccess { userId = auth.currentUserId(); error = null }
                        .onFailure { error = safeUiError(it.message, "ورود انجام نشد. لطفاً دوباره تلاش کنید.") }
                    busy = false
                }
            },
            onRegister = { username, display, phoneNumber, password ->
                busy = true
                scope.launch {
                    runCatching { auth.register(username, display, phoneNumber, password) }
                        .onSuccess {
                            userId = auth.currentUserId()
                            userId?.let { onboardingPreferences.edit().putString("pending_permissions_user", it).apply() }
                            error = null
                        }
                        .onFailure { error = safeUiError(it.message, "ثبت‌نام انجام نشد. لطفاً دوباره تلاش کنید.") }
                    busy = false
                }
            }
        )
    } else if (!profileReady) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    } else if (profile?.phoneNumber.isNullOrBlank()) {
        PhoneNumberSetupScreen(
            busy = busy,
            error = error,
            onSubmit = { phoneNumber ->
                busy = true
                scope.launch {
                    runCatching {
                        auth.setPhoneNumber(phoneNumber)
                        repository.getProfile(userId!!)
                    }.onSuccess { profile = it; error = null }
                        .onFailure { error = safeUiError(it.message, "ثبت شماره تلفن ناموفق بود.") }
                    busy = false
                }
            },
            onSignOut = {
                scope.launch {
                    runCatching { auth.signOut(appContext) }
                    userId = null
                }
            }
        )
    } else if (permissionsSetupPending) {
        FirstRunPermissionsScreen(
            onFinish = {
                onboardingPreferences.edit().remove("pending_permissions_user").apply()
                permissionsSetupPending = false
            }
        )
    } else {
        MessengerHome(
            userId = userId!!,
            profile = profile,
            connectionStatus = connectionStatus,
            repository = repository,
            auth = auth,
            initialError = error,
            onError = { error = safeUiError(it) },
            onClearError = { error = null },
            onProfileChanged = { profile = it },
            onSignOut = {
                scope.launch {
                    runCatching { auth.signOut(appContext) }
                    userId = null
                }
            },
            onThemeToggle = { AMZThemeState.setDark(!AMZThemeState.dark) }
        )
    }
}

@Composable
private fun LoginScreen(
    busy: Boolean,
    error: String?,
    onClear: () -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String) -> Unit
) {
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var register by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var showRecoveryInfo by rememberSaveable { mutableStateOf(false) }
    var usernameAvailability by remember { mutableStateOf<Boolean?>(null) }
    var checkingUsername by remember { mutableStateOf(false) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    LaunchedEffect(username, register) {
        usernameAvailability = null
        if (!register || username.length < 3 || !username.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) return@LaunchedEffect
        delay(400)
        checkingUsername = true
        runCatching { AuthRepository().checkUsernameAvailability(username) }
            .onSuccess { usernameAvailability = it }
        checkingUsername = false
    }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.clickable { AMZLanguageState.setLanguage(if (AMZLanguageState.isEnglish) "fa" else "en") },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        AnimatedContent(targetState = AMZLanguageState.language, label = "login-language-toggle") { languageCode ->
                            Text(if (languageCode == "en") "English" else "فارسی", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    modifier = Modifier.clickable { AMZThemeState.setDark(!AMZThemeState.dark) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedContent(targetState = AMZThemeState.dark, label = "login-theme-toggle") { darkMode ->
                            Icon(if (darkMode) Icons.Filled.DarkMode else Icons.Filled.LightMode, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        AnimatedContent(targetState = AMZThemeState.dark, label = "login-theme-label") { darkMode ->
                            Text(if (AMZLanguageState.isEnglish) { if (darkMode) "Dark" else "Light" } else { if (darkMode) "تاریک" else "روشن" }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.size(76.dp).background(
                    Brush.linearGradient(listOf(Color(0xFF75C9F5), Color(0xFF247CB5))),
                    RoundedCornerShape(23.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "Rozhinagram",
                    modifier = Modifier.size(54.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("Rozhinagram", color = MaterialTheme.colorScheme.onBackground, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text("پیام‌رسان شخصی، سریع و ساده", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Spacer(Modifier.height(13.dp))

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 14.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    AnimatedContent(targetState = register, label = "login-register-title") { isRegister ->
                        Text(
                            if (isRegister) "ساخت حساب" else "ورود به حساب",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = username,
                        onValueChange = { value ->
                            username = if (register) value.filter { it.isLetterOrDigit() || it == '_' }.take(24)
                            else value.filter { it.isDigit() || it.isLetterOrDigit() || it == '_' }.take(24)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (register) "نام کاربری" else "شماره تلفن (حساب قدیمی: نام کاربری)") },
                        leadingIcon = { Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        colors = loginColors(),
                        isError = register && username.isNotEmpty() && (username.length < 3 || usernameAvailability == false),
                        supportingText = {
                            if (register && username.length in 1..2) Text("نام کاربری باید حداقل ۳ حرف داشته باشد.")
                            else if (register && username.length >= 3) Text(when {
                                !username.matches(Regex("^[a-zA-Z0-9_]{3,24}$")) -> "فقط حروف انگلیسی، عدد و _ مجاز است."
                                checkingUsername -> "در حال بررسی نام کاربری…"
                                usernameAvailability == true -> "این نام کاربری آزاد است."
                                usernameAvailability == false -> "این نام کاربری قبلاً انتخاب شده است."
                                else -> "بررسی نام کاربری…"
                            })
                        }
                    )
                    AnimatedVisibility(
                        visible = register,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it.filter(Char::isDigit).take(11) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("شماره تلفن الزامی") },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            colors = loginColors()
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("نام نمایشی") },
                            leadingIcon = { Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            colors = loginColors()
                        )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("رمز عبور") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = localizeUiText(if (passwordVisible) "پنهان‌کردن رمز" else "نمایش رمز")
                                , tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = loginColors()
                    )
                    if (!error.isNullOrBlank()) {
                        Spacer(Modifier.height(9.dp))
                        Text(
                            safeUiError(error, "عملیات انجام نشد. دوباره تلاش کنید."),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (register) onRegister(username, displayName, phoneNumber, password)
                            else onLogin(username, password)
                        },
                        enabled = !busy && username.isNotBlank() && password.isNotBlank() &&
                            (!register || (usernameAvailability == true && displayName.isNotBlank() && phoneNumber.matches(Regex("^09[0-9]{9}$")))),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = .46f),
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = .94f)
                        )
                    ) {
                        Text(if (busy) "در حال انجام..." else if (register) "ثبت‌نام" else "ورود")
                    }
                    if (!register) {
                        TextButton(
                            onClick = { showRecoveryInfo = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("رمز را فراموش کرده‌اید؟", color = Color(0xFF86B8E5), fontSize = 13.sp)
                        }
                    }
                    TextButton(
                        onClick = { showRecoveryInfo = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("نمی‌توانید ثبت‌نام یا وارد شوید؟", color = Color(0xFF86B8E5), fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = {
                            register = !register
                            passwordVisible = false
                            usernameAvailability = null
                            onClear()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (register) "حساب دارید؟ ورود" else "حساب ندارید؟ ثبت‌نام",
                            color = Color(0xFF78B3E8),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Created by Amin", color = Color(0xFF8299AB), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }

    if (showRecoveryInfo) {
        AlertDialog(
            onDismissRequest = { showRecoveryInfo = false },
            title = { Text("بازیابی رمز عبور") },
            text = {
                Column {
                    Text("برای بازیابی رمز عبور یا رفع مشکل ثبت‌نام و ورود، در تلگرام به این حساب پیام بده:")
                    Spacer(Modifier.height(8.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            "@Ammmin_33",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString("@Ammmin_33"))
                            }
                        )
                    }
                    TextButton(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString("@Ammmin_33"))
                    }) { Text("کپی شناسه پشتیبانی") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecoveryInfo = false }) { Text("متوجه شدم") }
            }
        )
    }
}

@Composable
private fun loginColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary
)

/**
 * Never forwards raw technical exceptions, endpoint URLs or HTTP/auth headers to UI.
 * Persian application messages are preserved; technical failures are logged in
 * redacted form and replaced by a short actionable message.
 */
fun safeUiError(raw: String?, fallback: String = "عملیات انجام نشد. لطفاً دوباره تلاش کنید."): String {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) return fallback

    val containsPersian = value.any { it in '\u0600'..'\u06FF' }
    val technical = Regex(
        "(?i)(https?://|wss?://|bearer\\s|authorization|apikey|api[-_ ]?key|cookie|headers?|exception|stacktrace|io\\.ktor|postgrest|supabase|postgres|pgrst|websocket|\\bhttp\\s*\\d{3}\\b)"
    ).containsMatchIn(value)

    if (!containsPersian || technical || value.length > 140 || value.contains('\n')) {
        val redacted = value
            .replace(
                Regex("(?i)(authorization|apikey|api[-_ ]?key|cookie)[:=][^ ,;]+"),
                "<sensitive-header-redacted>"
            )
            .replace(Regex("(?i)https?://[^ ]+|wss?://[^ ]+"), "<url>")
            .take(500)
        Log.w("AMZ-Error", "Operation failed. Details: $redacted")
        return fallback
    }
    return value
}
 

@Composable
private fun PhoneNumberSetupScreen(
    busy: Boolean,
    error: String?,
    onSubmit: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var phone by rememberSaveable { mutableStateOf("") }
    val valid = phone.matches(Regex("^09[0-9]{9}$"))
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Phone, null, modifier = Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("ثبت شماره تلفن", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "برای ادامهٔ استفاده از Rozhinagram باید شمارهٔ ۱۱ رقمی همراه با 09 ثبت کنی. این شماره برای ورود و همگام‌سازی مخاطبین استفاده می‌شود.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.filter(Char::isDigit).take(11) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("09xxxxxxxxx") },
            leadingIcon = { Icon(Icons.Filled.Phone, null, tint = MaterialTheme.colorScheme.primary) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            isError = phone.isNotEmpty() && !valid
        )
        if (phone.isNotEmpty() && !valid) {
            Text("شماره باید دقیقاً ۱۱ رقم و با 09 شروع شود.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onSubmit(phone) }, enabled = valid && !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "در حال ثبت..." else "ثبت و ادامه")
        }
        TextButton(onClick = onSignOut) { Text("خروج از حساب") }
        Spacer(Modifier.height(20.dp))
        Text("Created by Amin", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}
