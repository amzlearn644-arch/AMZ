/*
 * Rozhinagram Compose adaptation of Telegram Android settings cells.
 *
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Source components inspected:
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/TextSettingsCell.java
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/TextCheckCell.java
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/TextDetailSettingsCell.java
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/HeaderCell.java
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/ShadowSectionCell.java
 *
 * These are clean Compose adaptations of the upstream row sizing, typography,
 * section spacing, divider insets, RTL-aware start/end layout and switch rows.
 * Telegram's Android View/Theme/RecyclerListView runtime is deliberately not
 * imported; all actions remain connected to Rozhinagram's existing callbacks,
 * Supabase repository and local preferences.
 *
 * The upstream project is licensed under GNU GPL v2 or later. Preserve this
 * notice, the upstream LICENSE and corresponding source-code obligations.
 */
package com.amz.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TelegramSettingsSection(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 5.dp),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun TelegramSettingsCell(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    showChevron: Boolean = onClick != null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    divider: Boolean = true
) {
    val titleColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (subtitle == null) 50.dp else 62.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    title,
                    color = titleColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!value.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    value,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingContent != null) {
                Spacer(Modifier.width(8.dp))
                trailingContent()
            } else if (showChevron) {
                Spacer(Modifier.width(5.dp))
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .7f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (icon == null) 16.dp else 63.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = .22f),
                thickness = 0.6.dp
            )
        }
    }
}

@Composable
fun TelegramSettingsSwitchCell(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    divider: Boolean = true
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (subtitle == null) 54.dp else 66.dp)
                .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(13.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = amzSwitchColors()
            )
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (icon == null) 16.dp else 63.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = .22f),
                thickness = 0.6.dp
            )
        }
    }
}

@Composable
fun TelegramSettingsInfo(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 17.sp
    )
}
