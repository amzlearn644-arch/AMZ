package com.amz.messenger

import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
internal fun FirstRunPermissionsScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    var notificationGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var contactsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var batteryExemptionGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.M || powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }
    val batterySettingsLauncher = rememberLauncherForActivityResult(StartActivityForResult()) {
        batteryExemptionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationGranted = it }
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { contactsGranted = it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 18.dp)
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = "آماده‌سازی روزهیناگرام",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "برای اینکه پیام‌ها و قابلیت‌ها درست کار کنند، دسترسی‌ها را بررسی می‌کنیم.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        PermissionRow(
            icon = { Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary) },
            title = "اعلان پیام‌ها",
            description = "برای دریافت اعلان پیام‌های جدید، حتی وقتی برنامه باز نیست.",
            granted = notificationGranted,
            actionLabel = if (notificationGranted) "فعال است" else "فعال‌سازی",
            onAction = {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    notificationGranted = true
                }
            }
        )

        Spacer(Modifier.height(12.dp))
        PermissionRow(
            icon = { Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary) },
            title = "فعالیت در پس‌زمینه",
            description = "برای کاهش احتمال تأخیر اعلان‌ها؛ اختیاری است و ممکن است مصرف باتری را کمی افزایش دهد.",
            granted = batteryExemptionGranted,
            actionLabel = if (batteryExemptionGranted) "مجاز است" else "تنظیم محدودیت باتری",
            onAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !batteryExemptionGranted) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { batterySettingsLauncher.launch(intent) }
                }
            },
            optional = true
        )

        Spacer(Modifier.height(12.dp))
        PermissionRow(
            icon = { Icon(Icons.Filled.Contacts, null, tint = MaterialTheme.colorScheme.primary) },
            title = "مخاطبین",
            description = "برای پیدا کردن دوستانی که از روزهیناگرام استفاده می‌کنند؛ اختیاری است.",
            granted = contactsGranted,
            actionLabel = if (contactsGranted) "فعال است" else "اجازه دسترسی",
            onAction = {
                contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            },
            optional = true
        )

        Spacer(Modifier.height(12.dp))
        InfoPermissionRow(
            icon = { Icon(Icons.Filled.PhotoCamera, null, tint = MaterialTheme.colorScheme.primary) },
            title = "دوربین",
            description = "فقط هنگام عکس گرفتن یا تماس تصویری درخواست می‌شود."
        )
        Spacer(Modifier.height(12.dp))
        InfoPermissionRow(
            icon = { Icon(Icons.Filled.Mic, null, tint = MaterialTheme.colorScheme.primary) },
            title = "میکروفون",
            description = "فقط هنگام ضبط پیام صوتی یا تماس صوتی درخواست می‌شود."
        )

        Spacer(Modifier.height(22.dp))
        Text(
            text = "عکس‌ها و ویدیوها با انتخاب‌گر امن خود اندروید انتخاب می‌شوند؛ بنابراین نیازی به دسترسی کامل حافظه نیست.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) {
            Text("ادامه به برنامه")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "می‌توانی دسترسی‌های اختیاری را بعداً هم فعال کنی.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text("Created by Amin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PermissionRow(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    optional: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                icon()
                Text(title, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                if (granted) Icon(Icons.Filled.CheckCircle, contentDescription = "فعال", tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onAction, enabled = !granted, modifier = Modifier.fillMaxWidth()) {
                Text(if (granted) "✓ $actionLabel" else actionLabel)
            }
            if (optional) {
                Text("اختیاری", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun InfoPermissionRow(
    icon: @Composable () -> Unit,
    title: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            icon()
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("هنگام نیاز", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
