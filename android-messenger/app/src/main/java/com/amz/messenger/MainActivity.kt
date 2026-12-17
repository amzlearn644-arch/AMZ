package com.amz.messenger

import android.os.Bundle
import android.os.Build
import android.graphics.Color as SystemBarColor
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.data.AuthRepository
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.Profile
import com.amz.messenger.data.ChatPresence
import com.amz.messenger.data.SupabaseProvider
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeJoinsAs
import io.github.jan.supabase.realtime.decodeLeavesAs
import io.github.jan.supabase.realtime.track
import kotlinx.coroutines.CoroutineStart
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

object GlobalRealtimeStatus {
    var connected by mutableStateOf(false)
}

object AMZThemeState {
    var dark = true
    var setDark: (Boolean) -> Unit = {}
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        setContent { AMZMessengerTheme { AppLockGate { MessengerRoot() } } }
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
    SideEffect {
        preferences.edit().putBoolean("dark_theme", dark).apply()
    }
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
        primary = Color(0xFF5288C1),
        secondary = Color(0xFF2B5278),
        tertiary = Color(0xFF5288C1),
        background = Color(0xFF0E1621),
        surface = Color(0xFF17212B),
        surfaceVariant = Color(0xFF1D2A38),
        onBackground = Color(0xFFE7EEF5),
        onSurface = Color(0xFFE7EEF5),
        onSurfaceVariant = Color(0xFFB2C0CD),
        outline = Color(0xFF334352)
    ) else lightColorScheme(
        primary = Color(0xFF2B5278),
        secondary = Color(0xFF5288C1),
        tertiary = Color(0xFF2B5278),
        background = Color(0xFFF2F5F8),
        surface = Color.White,
        surfaceVariant = Color(0xFFE6EDF3),
        onBackground = Color(0xFF14212B),
        onSurface = Color(0xFF14212B),
        onSurfaceVariant = Color(0xFF5D6A75),
        outline = Color(0xFFD4DDE5)
    )
    MaterialTheme(colorScheme = colors) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
        ) { content() }
    }
}

@Composable
private fun MessengerRoot() {
    val auth = remember { AuthRepository() }
    val repository = remember { ChatRepository() }
    val connectionStatus = rememberAmzConnectionStatus()
    val scope = rememberCoroutineScope()
    var userId by remember { mutableStateOf<String?>(null) }
    var sessionReady by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var mfaRequired by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext

    // Wait for Supabase Auth to finish loading the saved session from device storage.
    // This prevents the login screen from flashing on every cold app launch.
    LaunchedEffect(auth) {
        runCatching { auth.awaitSessionInitialization() }
        userId = auth.currentUserId()
        sessionReady = true
    }

    LaunchedEffect(userId) {
        val currentUserId = userId
        if (currentUserId != null) {
            PushRegistration.initialize(appContext)
            val allowed = PushRegistration.registerCurrentDevice(appContext)
            if (!allowed) {
                auth.signOut()
                userId = null
                error = "دسترسی این دستگاه توسط حساب لغو شده است."
            } else {
                runCatching {
                    profile = repository.getProfile(currentUserId)
                    runCatching { repository.cleanupExpiredMedia() }
                    mfaRequired = auth.requiresMfaChallenge()
                }.onFailure { error = it.message ?: "دریافت حساب ناموفق بود." }
            }
        } else profile = null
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
            auth.accessToken()?.let { channel.updateAuth(it) }
            val presenceEvents = channel.presenceChangeFlow()
            val presenceJob = launch(start = CoroutineStart.UNDISPATCHED) {
                presenceEvents.collect { action ->
                    val joins = runCatching { action.decodeJoinsAs<ChatPresence>() }.getOrDefault(emptyList())
                    val leaves = runCatching { action.decodeLeavesAs<ChatPresence>() }.getOrDefault(emptyList())
                    GlobalPresenceStore.applyChange(joins, leaves)
                }
            }
            try {
                channel.subscribe(blockUntilSubscribed = true)
                GlobalRealtimeStatus.connected = true
                if (mayShareGlobally) channel.track(presence)
                while (isActive) {
                    val deviceAllowed = runCatching {
                        repository.isCurrentDeviceAllowed(PushRegistration.currentDeviceId(appContext))
                    }.getOrDefault(true)
                    if (!deviceAllowed) {
                        runCatching { auth.signOut() }
                        userId = null
                        break
                    }
                    runCatching { repository.updateLastSeen(currentUserId) }
                    delay(45_000)
                }
            } finally {
                GlobalRealtimeStatus.connected = false
                if (mayShareGlobally) runCatching { channel.untrack() }
                GlobalPresenceStore.removeDevice(deviceId)
                presenceJob.cancel()
                channel.unsubscribe()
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
                        .onFailure { error = it.message ?: "ورود ناموفق بود." }
                    busy = false
                }
            },
            onRegister = { username, display, password ->
                busy = true
                scope.launch {
                    runCatching { auth.register(username, display, password) }
                        .onSuccess { userId = auth.currentUserId(); error = null }
                        .onFailure { error = it.message ?: "ثبت‌نام ناموفق بود." }
                    busy = false
                }
            }
        )
    } else if (mfaRequired) {
        MfaChallengeScreen(
            auth = auth,
            onVerified = { mfaRequired = false },
            onSignOut = { scope.launch { runCatching { auth.signOut() }; userId = null; mfaRequired = false } },
            onError = { error = it }
        )
    } else {
        MessengerHome(
            userId = userId!!,
            profile = profile,
            connectionStatus = connectionStatus,
            repository = repository,
            auth = auth,
            initialError = error,
            onError = { error = it },
            onClearError = { error = null },
            onProfileChanged = { profile = it },
            onSignOut = {
                scope.launch {
                    runCatching { auth.signOut() }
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
    onRegister: (String, String, String) -> Unit
) {
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var register by rememberSaveable { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF0E1621), Color(0xFF18364A), Color(0xFF0E1621)))
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.fillMaxWidth().padding(25.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(82.dp).background(
                    Brush.linearGradient(listOf(Color(0xFF75C9F5), Color(0xFF247CB5))),
                    RoundedCornerShape(26.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Image(painter = painterResource(R.drawable.ic_launcher_foreground), contentDescription = "AMZ", modifier = Modifier.size(58.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("AMZ", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("پیام‌رسان شخصی، سریع و ساده", color = Color(0xFFABC0D1), fontSize = 13.sp)
            Spacer(Modifier.height(26.dp))
            Surface(color = Color(0xFF172531), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(19.dp)) {
                    Text(if (register) "ساخت حساب" else "ورود به حساب", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(13.dp))
                    OutlinedTextField(
                        username, { username = it.trim() }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("نام کاربری") }, colors = loginColors()
                    )
                    if (register) {
                        Spacer(Modifier.height(9.dp))
                        OutlinedTextField(
                            displayName, { displayName = it }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true, label = { Text("نام نمایشی") }, colors = loginColors()
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    OutlinedTextField(
                        password, { password = it }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("رمز عبور") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = loginColors()
                    )
                    if (!error.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Color(0xFFFF9999), fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(15.dp))
                    Button(
                        onClick = {
                            if (register) onRegister(username, displayName, password)
                            else onLogin(username, password)
                        },
                        enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(49.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (busy) "در حال انجام..." else if (register) "ثبت‌نام" else "ورود") }
                    TextButton(onClick = { register = !register; onClear() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (register) "حساب داری؟ وارد شو" else "حساب نداری؟ ثبت‌نام کن")
                    }
                }
            }
        }
    }
}

@Composable
private fun loginColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = Color(0xFF6ABBEF),
    unfocusedLabelColor = Color(0xFF9BB0C0),
    focusedBorderColor = Color(0xFF6ABBEF),
    unfocusedBorderColor = Color(0xFF465968),
    cursorColor = Color(0xFF6ABBEF)
)
