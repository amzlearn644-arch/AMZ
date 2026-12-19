package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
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
    var status by remember { mutableStateOf<String?>(null) }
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
    MessengerFullScreenPage("دستگاه‌های فعال", onDismiss) {
        Text("دستگاه‌های ثبت‌شده برای حساب تو. پس از لغو دسترسی، دستگاه دیگر حداکثر تا ۴۵ ثانیه یا در بررسی بعدی اتصال، از حساب خارج می‌شود.", fontSize = 12.sp)
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp) }
        Spacer(Modifier.height(10.dp))
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (devices.isEmpty()) {
            Text("دستگاهی ثبت نشده است.", modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            // The parent page already scrolls; keep one scroll container instead of
            // nesting a LazyColumn inside its verticalScroll.
            Column(Modifier.fillMaxWidth()) {
                devices.forEach { device ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(device.deviceName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "آخرین فعالیت: " + runCatching {
                                        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(device.lastActiveAt))
                                    }.getOrDefault(device.lastActiveAt),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (device.deviceId == currentDeviceId) "این دستگاه" else "نسخه " + (device.appVersion ?: "نامشخص"),
                                    fontSize = 10.sp,
                                    color = if (device.deviceId == currentDeviceId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (device.deviceId != currentDeviceId) {
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { repository.revokeDevice(device.deviceId, currentDeviceId) }
                                            .onSuccess {
                                                if (it) {
                                                    status = "دسترسی دستگاه لغو شد."
                                                    reload()
                                                } else onError("دستگاه پیدا نشد یا قبلاً لغو شده است.")
                                            }
                                            .onFailure { onError(it.message ?: "لغو دستگاه ناموفق بود.") }
                                    }
                                }) { Text("لغو", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { reload() }, modifier = Modifier.fillMaxWidth()) { Text("تازه‌سازی فهرست") }
    }
}
