package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.DeviceRegistration
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DeviceManagementDialog(repository: ChatRepository, currentDeviceId: String, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<DeviceRegistration>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    fun reload() {
        scope.launch {
            loading = true
            devices = runCatching { repository.getMyDevices() }
                .onFailure { onError(it.message ?: "دریافت دستگاه‌ها ناموفق بود.") }
                .getOrDefault(emptyList())
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("دستگاه‌های فعال") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("دستگاه‌های ثبت‌شده برای حساب تو. با لغو یک دستگاه، دسترسی برنامه در اجرای بعدی آن مسدود می‌شود.", fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                if (loading) CircularProgressIndicator()
                else if (devices.isEmpty()) Text("دستگاهی ثبت نشده است.")
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(devices, key = { it.id }) { device ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PhoneAndroid, null)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(device.deviceName, style = MaterialTheme.typography.titleSmall)
                                Text("آخرین فعالیت: " + runCatching {
                                    DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(device.lastActiveAt))
                                }.getOrDefault(device.lastActiveAt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (device.deviceId == currentDeviceId) "این دستگاه" else "نسخه " + (device.appVersion ?: "نامشخص"), fontSize = 10.sp)
                            }
                            if (device.deviceId != currentDeviceId) {
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { repository.revokeDevice(device.deviceId, currentDeviceId) }
                                            .onSuccess { if (it) { onError("دسترسی دستگاه لغو شد."); reload() } }
                                            .onFailure { onError(it.message ?: "لغو دستگاه ناموفق بود.") }
                                    }
                                }) { Text("لغو", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
        dismissButton = { TextButton(onClick = { reload() }) { Text("تازه‌سازی") } }
    )
}
