package com.amz.messenger

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.amz.messenger.data.AuthRepository
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.Profile
import me.pushy.sdk.Pushy
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

object AMZThemeState {
    var dark = true
    var setDark: (Boolean) -> Unit = {}
}

object AMZAppState {
    @Volatile var activityVisible: Boolean = false
    @Volatile var activeConversationId: String? = null
}

class MainActivity : ComponentActivity() {
    private val pendingNotificationRoute = mutableStateOf<Pair<String, String?>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateNotificationRoute(intent)
        runCatching { Pushy.listen(this) }
            .onFailure { Log.e("Pushy", "Failed to restart background listener", it) }
        setContent {
            AMZMessengerTheme {
                val route = pendingNotificationRoute.value
                MessengerRoot(
                    notificationConversationId = route?.first,
                    notificationMessageId = route?.second
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AMZAppState.activityVisible = true
    }

    override fun onStop() {
        AMZAppState.activityVisible = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateNotificationRoute(intent)
    }

    private fun updateNotificationRoute(intent: Intent?) {
        val conversationId = intent?.getStringExtra("conversation_id")?.takeIf { it.isNotBlank() }
            ?: return
        val messageId = intent.getStringExtra("message_id")?.takeIf { it.isNotBlank() }
        pendingNotificationRoute.value = conversationId to messageId
    }
}

@Composable
private fun AMZMessengerTheme(content: @Composable () -> Unit) {
    var dark by rememberSaveable { mutableStateOf(true) }
    AMZThemeState.dark = dark
    AMZThemeState.setDark = { dark = it }
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFF6ABBEF),
        secondary = Color(0xFF4CAF83),
        background = Color(0xFF0E1621),
        surface = Color(0xFF17212B),
        surfaceVariant = Color(0xFF202B36),
        onBackground = Color(0xFFE7EEF5),
        onSurface = Color(0xFFE7EEF5),
        onSurfaceVariant = Color(0xFFB2C0CD),
        outline = Color(0xFF334352)
    ) else lightColorScheme(
        primary = Color(0xFF248AC4),
        secondary = Color(0xFF279A73),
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
private fun MessengerRoot(notificationConversationId: String? = null, notificationMessageId: String? = null) {
    val auth = remember { AuthRepository() }
    val appContext = LocalContext.current.applicationContext
    val repository = remember(appContext) { ChatRepository(appContext) }
    val scope = rememberCoroutineScope()
    var userId by remember { mutableStateOf(auth.currentUserId()) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? Activity

    var showNotificationPermissionPage by rememberSaveable { mutableStateOf(false) }

    suspend fun registerPushDevice() {
        val currentActivity = activity ?: return
        val accessToken = auth.accessToken() ?: return
        runCatching {
            PushyDeviceRegistration.register(currentActivity, accessToken)
        }.onFailure {
            Log.e("Pushy", "Device registration failed", it)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showNotificationPermissionPage = false
            scope.launch { registerPushDevice() }
        }
        // Keep the in-app explanation visible after a denial so the user can
        // open Android settings instead of silently losing notifications.
    }

    LaunchedEffect(userId) {
        if (userId != null) {
            val currentActivity = activity ?: return@LaunchedEffect
            if (
                Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    currentActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // This runs for every authenticated session, whether it began
                // with registration, a fresh login, or a restored session.
                showNotificationPermissionPage = true
            } else {
                showNotificationPermissionPage = false
                registerPushDevice()
            }
        } else {
            showNotificationPermissionPage = false
        }
    }

    LaunchedEffect(userId) {
        val currentUserId = userId
        if (currentUserId != null) {
            runCatching { profile = repository.getProfile(currentUserId) }
                .onFailure { error = it.message ?: "دریافت حساب ناموفق بود." }
        } else profile = null
    }

    LaunchedEffect(userId, lifecycleOwner) {
        val currentUserId = userId ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                runCatching { repository.updateLastSeen(currentUserId) }
                delay(45_000)
            }
        }
    }

    if (userId == null) {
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
    } else {
        MessengerHome(
            userId = userId!!,
            profile = profile,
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
            onThemeToggle = { AMZThemeState.setDark(!AMZThemeState.dark) },
            notificationConversationId = notificationConversationId,
            notificationMessageId = notificationMessageId
        )
    }

    if (showNotificationPermissionPage && userId != null && Build.VERSION.SDK_INT >= 33) {
        AlertDialog(
            onDismissRequest = { showNotificationPermissionPage = false },
            title = { Text("فعال‌کردن اعلان‌های روژیناگرام") },
            text = {
                Text("برای دریافت پیام‌های جدید حتی وقتی برنامه بسته است، اجازهٔ ارسال اعلان‌ها را فعال کن.")
            },
            confirmButton = {
                TextButton(onClick = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("اجازه می‌دهم") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showNotificationPermissionPage = false
                        val settingsIntent = Intent(
                            android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                        ).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        appContext.startActivity(settingsIntent)
                    }) { Text("تنظیمات اعلان‌ها") }
                    TextButton(onClick = { showNotificationPermissionPage = false }) { Text("بعداً") }
                }
            }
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
                Text("A", color = Color.White, fontWeight = FontWeight.Black, fontSize = 46.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text("AMZ Messenger", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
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
