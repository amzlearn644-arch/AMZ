/*
 * Native Telegram Android settings-cell integration for Rozhinagram.
 *
 * Upstream source used directly:
 *   TMessagesProj/src/main/java/org/telegram/ui/Cells/TextDetailSettingsCell.java
 * Pinned source revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
 *
 * The imported cell is hosted through AndroidView; Compose is retained only
 * as the app-level composition bridge. Clicks and switch state remain owned by
 * the Supabase-backed Rozhinagram settings screens.
 *
 * Telegram Android is GPL-2.0-or-later. Keep THIRD_PARTY_NOTICES.md and the
 * pinned source/license obligations when distributing derived binaries.
 */
package com.amz.messenger

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.toArgb
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.Cells.TextDetailSettingsCell

@Composable
fun TelegramSettingsSection(
    title: String,
    modifier: Modifier = Modifier
) {
    val currentTitle = rememberUpdatedState(title)
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val background = MaterialTheme.colorScheme.background.toArgb()
    AndroidView(
        modifier = modifier.fillMaxWidth().heightIn(min = 40.dp),
        factory = { context ->
            TextView(context).apply {
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(13), AndroidUtilities.dp(20), AndroidUtilities.dp(5))
                setTextColor(accent)
                setBackgroundColor(background)
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                accessibilityHeadingCompat(true)
            }
        },
        update = { view ->
            view.text = currentTitle.value
            view.setTextColor(accent)
            view.setBackgroundColor(background)
        }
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
    val latestTitle = rememberUpdatedState(title)
    val latestSubtitle = rememberUpdatedState(subtitle)
    val latestClick = rememberUpdatedState(onClick)
    val textColor = (if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface).toArgb()
    val background = MaterialTheme.colorScheme.surface.toArgb()
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()

    Row(
        modifier = modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { latestClick.value?.invoke() } else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        AndroidView(
            modifier = Modifier.weight(1f).height(65.dp),
            factory = { context ->
                TextDetailSettingsCell(context).apply {
                    setBackgroundColor(background)
                    isClickable = false
                    isFocusable = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            },
            update = { cell ->
                // The upstream class owns its 64dp measurement and inset divider.
                cell.setTextAndValue(latestTitle.value, latestSubtitle.value.orEmpty(), divider)
                cell.getTextView().setTextColor(textColor)
                cell.getValueTextView().setTextColor(secondary)
                cell.setBackgroundColor(background)
                cell.contentDescription = buildString {
                    append(latestTitle.value)
                    latestSubtitle.value?.takeIf { it.isNotBlank() }?.let { append(". "); append(it) }
                    value?.takeIf { it.isNotBlank() }?.let { append(". "); append(it) }
                }
            }
        )
        if (!value.isNullOrBlank()) {
            Text(
                value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
        if (trailingContent != null) {
            Row(content = trailingContent)
        } else if (showChevron) {
            Text(
                if (AMZLanguageState.isEnglish) "›" else "‹",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 24.sp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}

private class NativeSettingsSwitchRow(context: android.content.Context) : LinearLayout(context) {
    val titleView = TextView(context)
    val subtitleView = TextView(context)
    val switchView = Switch(context)
    var suppress = false
    var onChecked: ((Boolean) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(7), AndroidUtilities.dp(20), AndroidUtilities.dp(7))
        val labels = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleView.textSize = 15f
        subtitleView.textSize = 12f
        subtitleView.setTextColor(0xFF8B98A5.toInt())
        labels.addView(titleView)
        labels.addView(subtitleView)
        addView(labels)
        addView(switchView)
        switchView.setOnCheckedChangeListener { _, checked ->
            if (!suppress) onChecked?.invoke(checked)
        }
        setBackgroundColor(Color.TRANSPARENT)
    }

    fun update(checked: Boolean) {
        suppress = true
        switchView.isChecked = checked
        suppress = false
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
    val latestTitle = rememberUpdatedState(title)
    val latestSubtitle = rememberUpdatedState(subtitle)
    val latestChange = rememberUpdatedState(onCheckedChange)
    val latestEnabled = rememberUpdatedState(enabled)
    val latestChecked = rememberUpdatedState(checked)
    val background = MaterialTheme.colorScheme.surface.toArgb()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                }
            }
            AndroidView(
                modifier = Modifier.weight(1f).heightIn(min = if (subtitle == null) 54.dp else 66.dp),
                factory = { context ->
                    NativeSettingsSwitchRow(context).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            AndroidUtilities.dp(if (subtitle == null) 54 else 66)
                        )
                    }
                },
                update = { row ->
                    row.titleView.text = latestTitle.value
                    row.subtitleView.text = latestSubtitle.value.orEmpty()
                    row.subtitleView.visibility = if (latestSubtitle.value.isNullOrBlank()) View.GONE else View.VISIBLE
                    row.isEnabled = latestEnabled.value
                    row.switchView.isEnabled = latestEnabled.value
                    row.onChecked = { latestChange.value(it) }
                    row.update(latestChecked.value)
                    row.setBackgroundColor(background)
                    row.setOnClickListener {
                        if (latestEnabled.value) latestChange.value(!row.switchView.isChecked)
                    }
                }
            )
        }
        if (divider) HorizontalDivider(
            modifier = Modifier.padding(start = if (icon == null) 20.dp else 72.dp, end = 16.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = .22f),
            thickness = 0.6.dp
        )
    }
}

@Composable
fun TelegramSettingsInfo(
    text: String,
    modifier: Modifier = Modifier
) {
    val currentText = rememberUpdatedState(text)
    val foreground = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            TextView(context).apply {
                textSize = 12f
                setTextColor(foreground)
                setLineSpacing(AndroidUtilities.dp(3).toFloat(), 1f)
                setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(9), AndroidUtilities.dp(20), AndroidUtilities.dp(9))
            }
        },
        update = { view ->
            view.text = currentText.value
            view.setTextColor(foreground)
        }
    )
}

private fun View.accessibilityHeadingCompat(isHeading: Boolean) {
    if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = isHeading
}
