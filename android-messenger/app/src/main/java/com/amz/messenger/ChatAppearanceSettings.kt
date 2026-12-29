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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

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

    MessengerFullScreenPage("تنظیمات ظاهر چت", onDismiss) {
        TelegramSettingsSection("رنگ اصلی")
        Text(
            "رنگ انتخابی در بخش‌های مختلف برنامه و حباب پیام‌ها استفاده می‌شود.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            itemsIndexed(MessengerChatStyleState.accentPalette) { index, color ->
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(color).clickable { accent = index },
                    contentAlignment = Alignment.Center
                ) {
                    if (accent == index) Icon(Icons.Filled.Check, null, tint = Color.White)
                }
            }
        }
        HorizontalDivider()
        TelegramSettingsSection("پس‌زمینه گفتگو")
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            itemsIndexed(MessengerChatStyleState.wallpaperPalette) { index, color ->
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(color).clickable { wallpaper = index },
                    contentAlignment = Alignment.Center
                ) {
                    if (wallpaper == index) {
                        Icon(Icons.Filled.Check, null, tint = if (index == 6) Color.Black else Color.White)
                    }
                }
            }
        }
        HorizontalDivider()
        TelegramSettingsSection("اندازه متن پیام")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("اندازه نوشته‌ها", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text("${fontSize.toInt()} sp", color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = fontSize,
            onValueChange = { fontSize = it },
            valueRange = 12f..22f,
            steps = 9,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        TelegramSettingsSection("پیش‌نمایش")
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            color = MessengerChatStyleState.wallpaperPalette[wallpaper],
            shape = MaterialTheme.shapes.large
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Surface(
                    modifier = Modifier.align(Alignment.End),
                    color = MessengerChatStyleState.accentPalette[accent],
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("سلام! این پیش‌نمایش پیام است.", modifier = Modifier.padding(9.dp), color = Color.White, fontSize = fontSize.sp)
                }
                Surface(
                    modifier = Modifier.align(Alignment.Start),
                    color = if (AMZThemeState.dark) Color(0xFF243444) else Color(0xFFE2E9EF),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("سلام، عالیه!", modifier = Modifier.padding(9.dp), color = if (wallpaper == 6) Color(0xFF14212B) else Color.White, fontSize = fontSize.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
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
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        ) { Text("ذخیره تغییرات") }
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text("انصراف")
        }
    }
}
