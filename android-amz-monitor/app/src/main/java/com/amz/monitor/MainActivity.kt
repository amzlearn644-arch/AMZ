package com.amz.monitor

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF0B1220)
private val Panel = Color(0xFF131F32)
private val PanelSoft = Color(0xFF18263B)
private val Blue = Color(0xFF5E9BFF)
private val Mint = Color(0xFF35C7A0)
private val Muted = Color(0xFF9AAAC0)
private val White = Color(0xFFF3F6FC)
private val Amber = Color(0xFFFFC46B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AMZMonitorApp() }
    }
}

@Composable
private fun AMZMonitorApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repository = remember { UsageRepository(context.applicationContext) }
    var snapshot by remember { mutableStateOf(MonitorSnapshot()) }
    var selectedTab by rememberSaveable { mutableStateOf("Overview") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
        isRefreshing = true
        snapshot = withContext(Dispatchers.IO) { repository.loadSnapshot() }
        isRefreshing = false
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(12_000L)
            refreshKey++
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            secondary = Mint,
            background = Bg,
            surface = Panel,
            onPrimary = Color.White,
            onBackground = White,
            onSurface = White
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
            Column(modifier = Modifier.fillMaxSize()) {
                Header(
                    isRefreshing = isRefreshing,
                    onRefresh = { refreshKey++ },
                    onSettings = { selectedTab = "Settings" }
                )
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        "Apps" -> AppsScreen(snapshot)
                        "Settings" -> SettingsScreen(
                            snapshot = snapshot,
                            onGrantAccess = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                }
                            },
                            onRefresh = { refreshKey++ }
                        )
                        else -> OverviewScreen(
                            snapshot = snapshot,
                            onOpenApps = { selectedTab = "Apps" },
                            onGrantAccess = {
                                selectedTab = "Settings"
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                }
                            }
                        )
                    }
                }
                NavigationBar(containerColor = Color(0xFF0E1929), contentColor = Muted) {
                    val items = listOf(
                        Triple("Overview", Icons.Filled.Dashboard, "Overview"),
                        Triple("Apps", Icons.Filled.Apps, "Apps"),
                        Triple("Settings", Icons.Filled.Settings, "Settings")
                    )
                    items.forEach { item ->
                        NavigationBarItem(
                            selected = selectedTab == item.first,
                            onClick = { selectedTab = item.first },
                            icon = { androidx.compose.material3.Icon(item.second, contentDescription = item.third) },
                            label = { Text(item.third, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(isRefreshing: Boolean, onRefresh: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(PanelSoft, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("A", color = Blue, fontWeight = FontWeight.Black, fontSize = 24.sp)
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("AMZ MONITOR", color = White, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.2.sp)
            Text("Network & system activity", color = Muted, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onRefresh, contentPadding = PaddingValues(9.dp), enabled = !isRefreshing) {
            androidx.compose.material3.Icon(Icons.Filled.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(7.dp))
        OutlinedButton(onClick = onSettings, contentPadding = PaddingValues(9.dp)) {
            androidx.compose.material3.Icon(Icons.Filled.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun OverviewScreen(
    snapshot: MonitorSnapshot,
    onOpenApps: () -> Unit,
    onGrantAccess: () -> Unit
) {
    val today = LocalDate.now()
    val dateText = today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } +
        ", " + today.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + today.dayOfMonth
    val nextMidnight = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val remaining = ((nextMidnight - System.currentTimeMillis()).coerceAtLeast(0L) / 60_000L)
    val remainingText = "${remaining / 60}h ${remaining % 60}m"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Network overview", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = White)
                Text(dateText, fontSize = 12.sp, color = Muted)
            }
        }
        if (!snapshot.hasUsageAccess) {
            item { AccessCard(onGrantAccess = onGrantAccess) }
        } else if (snapshot.errorMessage != null) {
            item { NoticeCard(snapshot.errorMessage) }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("TOTAL DATA TODAY", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.background(Color(0xFF203B5F), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text("DAILY", color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(formatBytes(snapshot.totalBytes), color = White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("Usage counter resets at midnight • $remainingText remaining", color = Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DataBreakdown(Modifier.weight(1f), "Wi-Fi", formatBytes(snapshot.wifiBytes), Icons.Filled.Wifi, Blue)
                            DataBreakdown(Modifier.weight(1f), "Mobile", formatBytes(snapshot.mobileBytes), Icons.Filled.SignalCellularAlt, Mint)
                        }
                    }
                }
            }
            item {
                Text("DEVICE STATUS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        title = "CPU",
                        value = snapshot.cpuPercent?.let { "${it.toInt()}%" } ?: "N/A",
                        subtitle = if (snapshot.cpuPercent == null) "Not exposed" else "Device load",
                        icon = Icons.Filled.Speed,
                        accent = Amber
                    )
                    val ramPercent = if (snapshot.ramTotalBytes > 0) {
                        (snapshot.ramUsedBytes * 100 / snapshot.ramTotalBytes).toInt()
                    } else null
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        title = "RAM",
                        value = ramPercent?.let { "$it%" } ?: "N/A",
                        subtitle = if (ramPercent == null) "Not available" else "${formatBytes(snapshot.ramUsedBytes)} used",
                        icon = Icons.Filled.Storage,
                        accent = Mint
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("LIVE DEVICE NETWORK", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LiveRate(Modifier.weight(1f), "Download", formatRate(snapshot.downloadBytesPerSecond), Blue)
                            LiveRate(Modifier.weight(1f), "Upload", formatRate(snapshot.uploadBytesPerSecond), Mint)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Whole-device speed. Android does not expose second-by-second per-app rates through its standard API.", color = Muted, fontSize = 10.sp)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Top apps today", color = White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Sorted by total data used", color = Muted, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onOpenApps, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)) {
                        Text("View all", fontSize = 11.sp)
                    }
                }
            }
            items(snapshot.apps.take(5), key = { it.uid }) { app -> CompactAppRow(app) }
            if (snapshot.apps.isEmpty()) item { EmptyCard("No app traffic has been reported for today yet.") }
        }
        item {
            Text("Last updated: ${formatTime(snapshot.updatedAtMillis)}", color = Muted, fontSize = 10.sp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AccessCard(onGrantAccess: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            androidx.compose.material3.Icon(Icons.Filled.Info, contentDescription = null, tint = Blue, modifier = Modifier.size(30.dp))
            Text("Enable Usage Access", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Android requires your permission before AMZ Monitor can read per-app network usage. Open Usage Access settings, select AMZ Monitor, and allow access.",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp
            )
            Button(onClick = onGrantAccess, colors = ButtonDefaults.buttonColors(containerColor = Blue), modifier = Modifier.fillMaxWidth()) {
                Text("Open Usage Access settings", color = Color.White)
            }
        }
    }
}

@Composable
private fun AppsScreen(snapshot: MonitorSnapshot) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    val filtered = remember(snapshot.apps, search, filter) {
        snapshot.apps.filter { app ->
            val matchesSearch = app.label.contains(search, true) || app.packageName.contains(search, true)
            val matchesFilter = when (filter) {
                "User" -> !app.isSystem
                "System" -> app.isSystem
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("App usage", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Per-app data totals for today", color = Muted, fontSize = 12.sp)
            }
        }
        if (!snapshot.hasUsageAccess) {
            item { NoticeCard("Enable Usage Access from Settings to load app-by-app data totals.") }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = White, fontSize = 13.sp),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (search.isEmpty()) Text("Search apps or package names", color = Muted, fontSize = 13.sp)
                            inner()
                        }
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "User", "System").forEach { option ->
                        val selected = filter == option
                        Button(
                            onClick = { filter = option },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) Blue else PanelSoft,
                                contentColor = if (selected) Color.White else Muted
                            ),
                            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 7.dp)
                        ) { Text(option, fontSize = 11.sp) }
                    }
                }
            }
            item {
                Text("APP  •  DOWNLOAD / UPLOAD  •  TOTAL", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
            items(filtered, key = { it.uid }) { app -> AppUsageRow(app) }
            if (filtered.isEmpty()) item { EmptyCard("No matching applications found.") }
        }
    }
}

@Composable
private fun SettingsScreen(snapshot: MonitorSnapshot, onGrantAccess: () -> Unit, onRefresh: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item {
            Column {
                Text("Settings", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Permissions, refresh and app information", color = Muted, fontSize = 12.sp)
            }
        }
        item {
            SettingsCard(
                title = "Usage Access",
                description = if (snapshot.hasUsageAccess) {
                    "Allowed. AMZ Monitor can read Android's per-app network usage summaries."
                } else {
                    "Required to read daily network usage for installed apps."
                },
                action = if (snapshot.hasUsageAccess) "Open settings" else "Grant access",
                onClick = onGrantAccess
            )
        }
        item {
            SettingsCard(
                title = "Daily reset",
                description = "The daily counter follows your phone's local calendar day and starts a new total at midnight. Local snapshots are retained for up to 30 days.",
                action = "Refresh now",
                onClick = onRefresh
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Android system limits", color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Standard Android apps cannot read another app's live CPU or RAM usage. Android also provides no public API for per-app GPU load. Network usage is reported in system time buckets, so per-app totals can update with a delay rather than second by second.",
                        color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                    )
                    Text(
                        "AMZ Monitor shows device-wide CPU, RAM and network speed where the device exposes them. Unsupported values are shown as N/A instead of invented numbers.",
                        color = White, fontSize = 12.sp, lineHeight = 18.sp
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("AMZ Monitor", color = White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Version 1.0.0", color = Muted, fontSize = 11.sp)
                    Text("Made by Amin", color = Blue, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text("Network and device activity monitor for Android.", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun DataBreakdown(
    modifier: Modifier,
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Column(modifier.background(PanelSoft, RoundedCornerShape(13.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(7.dp))
        Text(value, color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier,
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color
) {
    Card(modifier = modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(value, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LiveRate(modifier: Modifier, label: String, value: String, tint: Color) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(tint, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Muted, fontSize = 10.sp)
            Text(value, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CompactAppRow(app: AppTraffic) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppGlyph(app.label)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("↓ ${formatBytes(app.rxBytes)}    ↑ ${formatBytes(app.txBytes)}", color = Muted, fontSize = 10.sp)
        }
        Text(formatBytes(app.totalBytes), color = Blue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun AppUsageRow(app: AppTraffic) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppGlyph(app.label)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.packageName, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Text("↓ ${formatBytes(app.rxBytes)}   ↑ ${formatBytes(app.txBytes)}", color = Muted, fontSize = 10.sp)
            Text("CPU —   RAM —   GPU —", color = Color(0xFF7F8DA2), fontSize = 9.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatBytes(app.totalBytes), color = Blue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(if (app.isSystem) "SYSTEM" else "APP", color = Muted, fontSize = 8.sp, letterSpacing = 0.5.sp)
        }
    }
}

@Composable
private fun AppGlyph(label: String) {
    val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier.size(38.dp).background(PanelSoft, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, color = Blue, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NoticeCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF33291E))
    ) {
        Text(message, color = Color(0xFFFFD69B), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(15.dp))
    }
}

@Composable
private fun EmptyCard(message: String) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Text(message, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun SettingsCard(title: String, description: String, action: String, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(description, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                Text(action, fontSize = 11.sp)
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return String.format(Locale.US, if (index == 0) "%.0f %s" else "%.1f %s", value, units[index])
}

private fun formatRate(bytesPerSecond: Long): String = "${formatBytes(bytesPerSecond)}/s"

private fun formatTime(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}
