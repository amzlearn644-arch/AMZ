package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun RozhinagramAboutPage(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") }
                    Text("درباره Rozhinagram", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Forum, null, tint = Color(0xFF5288C1), modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Rozhinagram", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("ساخته‌شده توسط Amin", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                    listOf(
                        "نسخه برنامه" to "0.7.0",
                        "تاریخ ساخت این نسخه" to "۱۷ دسامبر ۲۰۲۶",
                        "حداقل نسخه اندروید" to "Android 8.0 (API 26)",
                        "نسخه هدف" to "Android 16 (API 36)",
                        "فناوری" to "Kotlin · Jetpack Compose · Supabase"
                    ).forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, fontWeight = FontWeight.Medium)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                    }
                }
            }
        }
    }
}

@Composable
fun RozhinagramStoragePage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var clearing by remember { mutableStateOf(false) }
    fun refreshSize() {
        cacheBytes = runCatching {
            fun sizeOf(file: java.io.File?): Long =
                if (file == null || !file.exists()) 0L
                else if (file.isFile) file.length()
                else file.listFiles()?.sumOf { sizeOf(it) } ?: 0L
            sizeOf(context.cacheDir) + sizeOf(context.externalCacheDir)
        }.getOrDefault(0L)
    }
    LaunchedEffect(Unit) { refreshSize() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") }
                    Text("داده و حافظه", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("حافظه موقت برنامه", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(android.text.format.Formatter.formatShortFileSize(context, cacheBytes), fontSize = 26.sp, color = Color(0xFF5288C1))
                    Text("پاک‌کردن کش، حساب کاربری یا پیام‌های ذخیره‌شده را حذف نمی‌کند؛ ممکن است تصاویر برای نمایش دوباره دانلود شوند.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            clearing = true
                            runCatching { context.cacheDir.deleteRecursively(); context.externalCacheDir?.deleteRecursively() }
                            refreshSize()
                            clearing = false
                        },
                        enabled = !clearing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5288C1))
                    ) {
                        if (clearing) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("پاک‌کردن حافظه موقت", color = Color.White)
                    }
                }
            }
        }
    }
}
