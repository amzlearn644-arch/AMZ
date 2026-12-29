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
    MessengerFullScreenPage("تنظیمات اعلان‌ها", onDismiss) {
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            TelegramSettingsSection("اعلان‌های گفتگو")
            TelegramSettingsSwitchCell(
                title = "پیام‌های خصوصی",
                subtitle = "اعلان پیام‌های گفتگوهای دونفره",
                checked = preferences.messagesEnabled,
                onCheckedChange = { preferences = preferences.copy(messagesEnabled = it) },
                icon = androidx.compose.material.icons.Icons.Filled.Person
            )
            TelegramSettingsSwitchCell(
                title = "گروه‌ها",
                subtitle = "اعلان پیام‌های گروهی",
                checked = preferences.groupsEnabled,
                onCheckedChange = { preferences = preferences.copy(groupsEnabled = it) },
                icon = androidx.compose.material.icons.Icons.Filled.Groups
            )
            TelegramSettingsSwitchCell(
                title = "کانال‌ها",
                subtitle = "اعلان پست‌های کانال‌ها",
                checked = preferences.channelsEnabled,
                onCheckedChange = { preferences = preferences.copy(channelsEnabled = it) },
                icon = androidx.compose.material.icons.Icons.Filled.Campaign
            )
            TelegramSettingsSection("استوری و پیش‌نمایش")
            TelegramSettingsSwitchCell(
                title = "استوری‌ها",
                subtitle = "اعلان استوری‌های جدید",
                checked = preferences.storiesEnabled,
                onCheckedChange = { preferences = preferences.copy(storiesEnabled = it) },
                icon = androidx.compose.material.icons.Icons.Filled.AutoAwesome
            )
            TelegramSettingsSwitchCell(
                title = "نمایش متن پیام در اعلان",
                subtitle = "در صورت خاموش‌بودن، محتوای پیام در اعلان پنهان می‌شود.",
                checked = preferences.previewEnabled,
                onCheckedChange = { preferences = preferences.copy(previewEnabled = it) },
                icon = androidx.compose.material.icons.Icons.Filled.Visibility,
                divider = false
            )
        }
        Spacer(Modifier.height(20.dp))
        Button(enabled = !loading && !saving, modifier = Modifier.fillMaxWidth(), onClick = {
            saving = true
            scope.launch {
                runCatching {
                    repository.saveNotificationPreferences(preferences)
                    context.getSharedPreferences("amz_notification_preferences", 0).edit()
                        .putBoolean("enabled", preferences.messagesEnabled || preferences.groupsEnabled || preferences.channelsEnabled || preferences.storiesEnabled)
                        .putBoolean("preview", preferences.previewEnabled).apply()
                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.onSuccess { onError("تنظیمات اعلان ذخیره شد."); onDismiss() }
                    .onFailure { onError(it.message ?: "ذخیره تنظیمات اعلان ناموفق بود.") }
                saving = false
            }
        }) { Text(if (saving) "در حال ذخیره..." else "ذخیره تنظیمات") }
    }
}

