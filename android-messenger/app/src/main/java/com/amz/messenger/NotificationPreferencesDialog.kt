package com.amz.messenger

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.NotificationPreferences
import kotlinx.coroutines.launch

@Composable
fun NotificationPreferencesDialog(userId: String, repository: ChatRepository, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preferences by remember(userId) { mutableStateOf(NotificationPreferences(userId)) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) onError("برای نمایش اعلان‌ها، مجوز اعلان را از تنظیمات اندروید فعال کن.")
    }
    LaunchedEffect(userId) {
        preferences = runCatching { repository.getNotificationPreferences(userId) }.getOrDefault(NotificationPreferences(userId))
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیمات اعلان‌ها") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator()
                else {
                    PreferenceSwitch("پیام‌های خصوصی", preferences.messagesEnabled) { preferences = preferences.copy(messagesEnabled = it) }
                    PreferenceSwitch("گروه‌ها", preferences.groupsEnabled) { preferences = preferences.copy(groupsEnabled = it) }
                    PreferenceSwitch("کانال‌ها", preferences.channelsEnabled) { preferences = preferences.copy(channelsEnabled = it) }
                    PreferenceSwitch("استوری‌ها", preferences.storiesEnabled) { preferences = preferences.copy(storiesEnabled = it) }
                    PreferenceSwitch("نمایش متن پیام در اعلان", preferences.previewEnabled) { preferences = preferences.copy(previewEnabled = it) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !loading && !saving, onClick = {
                saving = true
                scope.launch {
                    runCatching {
                        repository.saveNotificationPreferences(preferences)
                        context.getSharedPreferences("amz_notification_preferences", 0).edit()
                            .putBoolean("enabled", preferences.messagesEnabled || preferences.groupsEnabled || preferences.channelsEnabled || preferences.storiesEnabled)
                            .putBoolean("messages", preferences.messagesEnabled)
                            .putBoolean("groups", preferences.groupsEnabled)
                            .putBoolean("channels", preferences.channelsEnabled)
                            .putBoolean("stories", preferences.storiesEnabled)
                            .putBoolean("preview", preferences.previewEnabled).apply()
                        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.onSuccess { onError("تنظیمات اعلان ذخیره شد."); onDismiss() }
                        .onFailure { onError(it.message ?: "ذخیره تنظیمات اعلان ناموفق بود.") }
                    saving = false
                }
            }) { Text(if (saving) "در حال ذخیره..." else "ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
