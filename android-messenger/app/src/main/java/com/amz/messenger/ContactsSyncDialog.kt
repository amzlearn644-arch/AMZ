package com.amz.messenger

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.Profile
import kotlinx.coroutines.launch

@Composable
fun ContactsSyncDialog(repository: ChatRepository, onDismiss: () -> Unit, onError: (String) -> Unit, onOpenChat: (Profile) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var matches by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var hasSynced by remember { mutableStateOf(false) }
    fun sync() {
        scope.launch {
            loading = true
            runCatching { repository.syncPhoneContacts(context) }
                .onSuccess { matches = it; hasSynced = true; onError("همگام‌سازی انجام شد؛ " + it.size + " مخاطب در Rozhinagram پیدا شد.") }
                .onFailure { onError(it.message ?: "همگام‌سازی مخاطبین ناموفق بود.") }
            loading = false
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) sync() else onError("برای همگام‌سازی، مجوز مخاطبین لازم است.")
    }
    MessengerFullScreenPage("همگام‌سازی مخاطبین", onDismiss) {
        Text("با اجازهٔ تو، شماره‌های دفترچه تلفن برای پیدا کردن حساب‌هایی که شمارهٔ تأییدشده دارند به سرور ارسال می‌شوند. شماره‌ها در فهرست مخاطبین ذخیره نمی‌شوند؛ فقط حساب‌های منطبق برگردانده می‌شوند.")
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        else if (hasSynced && matches.isEmpty()) Text("هیچ مخاطب دارای شمارهٔ تأییدشده‌ای پیدا نشد.")
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(matches, key = { it.id }) { person ->
                Row(Modifier.fillMaxWidth().clickable { onOpenChat(person) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MessengerAvatar(person.avatarUrl, person.displayName, 42)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(person.displayName)
                        Text("@" + person.username, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = "بازکردن گفتگو", tint = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(enabled = !loading, modifier = Modifier.fillMaxWidth(), onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) sync()
            else permission.launch(Manifest.permission.READ_CONTACTS)
        }) { Text(if (loading) "در حال بررسی..." else "شروع همگام‌سازی") }
    }
}
