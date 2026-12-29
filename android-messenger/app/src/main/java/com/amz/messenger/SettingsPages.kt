package com.amz.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.amz.messenger.data.AmzResumableUploadCache
import com.amz.messenger.data.EncryptedConversationCache
import com.amz.messenger.data.EncryptedMessageCache
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessengerFullScreenPage(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.ArrowBack, "بازگشت", tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                Column(
                    Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun MessengerDataStoragePage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messageCache = remember(context) { EncryptedMessageCache(context) }
    val conversationCache = remember(context) { EncryptedConversationCache(context) }
    val uploadCache = remember(context) { AmzResumableUploadCache(context) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var refreshing by remember { mutableStateOf(true) }
    var clearing by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }
    var clearError by remember { mutableStateOf(false) }

    fun calculateCacheSize(): Long {
        val cacheDirectories = listOfNotNull(
            context.cacheDir,
            context.externalCacheDir,
            File(context.filesDir, "rozhinagram_media_cache")
        )
        val cacheFiles = cacheDirectories.sumOf { root ->
            if (root.exists()) root.walkTopDown().filter(File::isFile).sumOf(File::length) else 0L
        }
        // SharedPreferences-backed encrypted offline snapshots and upload resume
        // records are cache too; include their XML files in the displayed size.
        val preferenceNames = listOf(
            "amz_encrypted_message_cache",
            "rozhinagram_encrypted_conversation_cache",
            "amz_resumable_upload_cache"
        )
        val preferenceBytes = preferenceNames.sumOf { name ->
            File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")
                .takeIf(File::isFile)?.length() ?: 0L
        }
        return cacheFiles + preferenceBytes
    }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { calculateCacheSize() }
        refreshing = false
    }

    MessengerFullScreenPage("داده و حافظه", onDismiss) {
        Text("حافظهٔ موقت برنامه", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            if (refreshing || clearing) "در حال محاسبه..." else formatRozhinaBytes(cacheBytes),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "با پاک‌کردن کش، فایل‌های موقت، پیام‌ها و گفتگوهای ذخیره‌شده برای مشاهدهٔ آفلاین و اطلاعات ادامهٔ آپلود حذف می‌شوند. پیام‌های اصلی روی سرور، حساب کاربری و تنظیمات برنامه حذف نمی‌شوند.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                if (clearing) return@Button
                clearing = true
                cleared = false
                clearError = false
                scope.launch {
                    val success = withContext(Dispatchers.IO) {
                        runCatching {
                            context.cacheDir.listFiles()?.forEach { check(it.deleteRecursively()) }
                            context.externalCacheDir?.listFiles()?.forEach { check(it.deleteRecursively()) }
                            val mediaCache = File(context.filesDir, "rozhinagram_media_cache")
                            mediaCache.listFiles()?.forEach { check(it.deleteRecursively()) }
                            check(messageCache.clearAll())
                            check(conversationCache.clearAll())
                            uploadCache.clear()
                        }.isSuccess
                    }
                    cacheBytes = withContext(Dispatchers.IO) { calculateCacheSize() }
                    cleared = success && cacheBytes == 0L
                    clearError = !cleared
                    clearing = false
                }
            },
            enabled = !refreshing && !clearing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (clearing) "در حال پاک‌کردن..." else "پاک‌کردن حافظهٔ موقت")
        }
        if (cleared) {
            Spacer(Modifier.height(8.dp))
            Text("کش برنامه با موفقیت پاک شد.", color = MaterialTheme.colorScheme.primary)
        }
        if (clearError) {
            Spacer(Modifier.height(8.dp))
            Text(
                "پاک‌کردن کامل کش انجام نشد؛ دوباره تلاش کنید.",
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "پس از اتصال به اینترنت، گفتگوها و پیام‌های قبلی دوباره از سرور دریافت می‌شوند.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

@Composable
fun MessengerAboutPage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val installedAt = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(info.firstInstallTime))
        }.getOrDefault("نامشخص")
    }
    MessengerFullScreenPage("درباره Rozhinagram", onDismiss) {
        Text("Rozhinagram", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Text("ساخته‌شده توسط Amin", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        val rows = listOf(
            "نسخهٔ برنامه" to BuildConfig.VERSION_NAME,
            "زمان ساخت این نسخه" to BuildConfig.BUILD_DATE,
            "سازگاری اندروید" to "Android 8.0 (API 26) و بالاتر",
            "نسخهٔ هدف اندروید" to "Android 16 (API 36)",
            "تاریخ نصب روی این دستگاه" to installedAt
        )
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, fontWeight = FontWeight.Medium)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
        }
        Spacer(Modifier.height(12.dp))
        Text("Created by Amin", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
fun MessengerLanguagePage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("amz_ui_preferences", android.content.Context.MODE_PRIVATE)
    }
    var selected by remember {
        mutableStateOf(prefs.getString("app_language", "fa") ?: "fa")
    }
    MessengerFullScreenPage("زبان برنامه", onDismiss) {
        listOf("fa" to "فارسی", "en" to "English").forEach { (code, label) ->
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                    .clickable {
                        selected = code
                        AMZLanguageState.setLanguage(code)
                        prefs.edit().putString("app_language", code).apply()
                    }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                if (selected == code) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(
            if (selected == "en") "The app language is saved and applied immediately."
            else "زبان برنامه ذخیره می‌شود و تغییرات بلافاصله اعمال می‌شوند.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

private fun formatRozhinaBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
