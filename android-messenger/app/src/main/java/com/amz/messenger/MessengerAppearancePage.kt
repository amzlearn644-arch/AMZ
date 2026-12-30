/*
 * Rozhinagram appearance page adapted from Telegram Android ThemeActivity.java.
 *
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Adapted interaction patterns: theme choice, accent palette selection and
 * live preview. Telegram Theme/ThemeDescription/SharedPreferences internals
 * are intentionally not imported; state is owned by Rozhinagram.
 * GPL-2.0-or-later: retain upstream license and attribution.
 */
package com.amz.messenger

import com.amz.messenger.telegramport.TelegramAppearanceRules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MessengerAppearancePage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("amz_ui_preferences", android.content.Context.MODE_PRIVATE)
    }
    var dark by remember { mutableStateOf(AMZThemeState.dark) }
    var accentIndex by remember {
        mutableIntStateOf(
            TelegramAppearanceRules.normalizeAccentIndex(
                MessengerChatStyleState.accentIndex,
                MessengerChatStyleState.accentPalette.size
            )
        )
    }

    fun applyAppearance() {
        AMZThemeState.setDark(dark)
        MessengerChatStyleState.accentIndex = TelegramAppearanceRules.normalizeAccentIndex(
            accentIndex,
            MessengerChatStyleState.accentPalette.size
        )
        preferences.edit()
            .putBoolean("dark_theme", dark)
            .putInt("chat_accent_index", MessengerChatStyleState.accentIndex)
            .apply()
    }

    MessengerFullScreenPage("ظاهر برنامه", onDismiss) {
        TelegramSettingsSection("حالت نمایش")
        TelegramSettingsCell(
            title = "حالت تاریک",
            subtitle = if (dark) "پس‌زمینهٔ تیره برای محیط برنامه" else "پس‌زمینهٔ روشن برای محیط برنامه",
            icon = Icons.Filled.DarkMode,
            showChevron = false,
            trailingContent = {
                Switch(
                    checked = dark,
                    onCheckedChange = {
                        dark = it
                        applyAppearance()
                    }
                )
            }
        )
        TelegramSettingsCell(
            title = "حالت روشن",
            subtitle = "نمایش روشن برنامه",
            icon = Icons.Filled.LightMode,
            showChevron = false,
            trailingContent = {
                RadioButton(selected = !dark, onClick = {
                    dark = false
                    applyAppearance()
                })
            },
            divider = false
        )

        TelegramSettingsSection("رنگ اصلی برنامه")
        Text(
            "این رنگ در نوارها، دکمه‌ها، آیکون‌ها و بخش‌های مختلف برنامه استفاده می‌شود.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            itemsIndexed(MessengerChatStyleState.accentPalette) { index, color ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(color)
                            .clickable {
                                accentIndex = index
                                applyAppearance()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (accentIndex == index) {
                            Icon(Icons.Filled.Check, null, tint = Color.White)
                        }
                    }
                    if (accentIndex == index) {
                        Spacer(Modifier.height(4.dp))
                        Text("انتخاب‌شده", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        TelegramSettingsSection("پیش‌نمایش زنده")
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(MessengerChatStyleState.accentPalette[accentIndex]),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("R", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Rozhinagram", fontWeight = FontWeight.SemiBold)
                        Text("ظاهر گفتگو و منوها", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("آنلاین", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                }
                Surface(
                    modifier = Modifier.align(Alignment.End),
                    color = MessengerChatStyleState.accentPalette[accentIndex],
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("سلام! این یک پیش‌نمایش است.", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = Color.White, fontSize = 13.sp)
                }
                Surface(
                    modifier = Modifier.align(Alignment.Start),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("تغییرات بلافاصله اعمال می‌شوند.", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "انتخاب ظاهر به‌صورت محلی روی همین دستگاه ذخیره می‌شود و به تنظیمات حساب یا پیام‌های شما دست نمی‌زند.",
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text("انجام شد")
        }
    }
}
