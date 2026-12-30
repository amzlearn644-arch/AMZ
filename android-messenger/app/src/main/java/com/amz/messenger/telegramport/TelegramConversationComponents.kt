/*
 * Group/channel member-row presentation adapted from Telegram Android's
 * ChatUsersActivity and ManageChatUserCell at upstream revision
 * 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
 *
 * Only the presentation contract is adapted. Rozhinagram Profile/MemberRow
 * data and Supabase authorization callbacks remain authoritative.
 */
package com.amz.messenger.telegramport

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.messenger.MessengerAvatar
import com.amz.messenger.data.Profile

@Composable
fun TelegramConversationMemberRow(
    profile: Profile,
    roleLabel: String,
    isExistingContact: Boolean,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val canShowPhoto = profile.profilePhotoVisibility == "everyone" ||
        (profile.profilePhotoVisibility == "contacts" && isExistingContact)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MessengerAvatar(if (canShowPhoto) profile.avatarUrl else null, profile.displayName, 44)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                profile.displayName.ifBlank { profile.username },
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                roleLabel,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) trailingContent()
    }
}

@Composable
fun TelegramConversationRoleBadge(label: String, isOwner: Boolean = false) {
    Surface(
        color = if (isOwner) MaterialTheme.colorScheme.primary.copy(alpha = .14f)
        else MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = if (isOwner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
