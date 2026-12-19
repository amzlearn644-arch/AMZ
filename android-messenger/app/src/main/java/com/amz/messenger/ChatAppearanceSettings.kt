package com.amz.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MessengerChatAppearanceDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("amz_ui_preferences", android.content.Context.MODE_PRIVATE)
    }
    var accent by remember { mutableIntStateOf(MessengerChatStyleState.accentIndex) }
    var wallpaper by remember { mutableIntStateOf(MessengerChatStyleState.wallpaperIndex) }
    var fontSize by remember { mutableFloatStateOf(MessengerChatStyleState.messageFontSize) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیمات ظاهر چت") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 510.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("رنگ اصلی برنامه و حباب پیام", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(MessengerChatStyleState.accentPalette) { index, color ->
                        Box(
                            Modifier.size(39.dp).clip(CircleShape).background(color)
                                .clickable { accent = index },
                            contentAlignment = Alignment.Center
                        ) {
                            if (accent == index) Icon(Icons.Filled.Check, null, tint = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                HorizontalDivider()
                Text("پس‌زمینه گفتگو", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(MessengerChatStyleState.wallpaperPalette) { index, color ->
                        Box(
                            Modifier.size(45.dp).clip(CircleShape).background(color)
                                .clickable { wallpaper = index },
                            contentAlignment = Alignment.Center
                        ) {
                            if (wallpaper == index) Icon(Icons.Filled.Check, null, tint = if (index == 6) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("اندازه متن پیام", modifier = Modifier.weight(1f), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text("${fontSize.toInt()} sp", color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 12f..22f,
                    steps = 9
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MessengerChatStyleState.wallpaperPalette[wallpaper],
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Surface(
                            modifier = Modifier.align(Alignment.End),
                            color = MessengerChatStyleState.accentPalette[accent],
                            shape = MaterialTheme.shapes.medium
                        ) { Text("سلام! این پیش‌نمایش پیام است.", modifier = Modifier.padding(9.dp), color = androidx.compose.ui.graphics.Color.White, fontSize = fontSize.sp) }
                        Surface(
                            modifier = Modifier.align(Alignment.Start),
                            color = if (AMZThemeState.dark) androidx.compose.ui.graphics.Color(0xFF243444) else androidx.compose.ui.graphics.Color(0xFFE2E9EF),
                            shape = MaterialTheme.shapes.medium
                        ) { Text("سلام، عالیه!", modifier = Modifier.padding(9.dp), color = if (wallpaper == 6) androidx.compose.ui.graphics.Color(0xFF14212B) else androidx.compose.ui.graphics.Color.White, fontSize = fontSize.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                MessengerChatStyleState.accentIndex = accent
                MessengerChatStyleState.wallpaperIndex = wallpaper
                MessengerChatStyleState.messageFontSize = fontSize
                preferences.edit()
                    .putInt("chat_accent_index", accent)
                    .putInt("chat_wallpaper_index", wallpaper)
                    .putFloat("chat_font_size", fontSize)
                    .apply()
                onSaved()
                onDismiss()
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
