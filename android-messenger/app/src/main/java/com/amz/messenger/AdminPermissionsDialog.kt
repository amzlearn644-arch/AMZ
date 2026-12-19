package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.MemberRow
import com.amz.messenger.data.Profile
import kotlinx.coroutines.launch

@Composable
fun AdminPermissionsDialog(
    conversationId: String,
    person: Profile,
    member: MemberRow,
    repository: ChatRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var manageMembers by remember { mutableStateOf(member.adminPermissions["manage_members"] == true) }
    var manageTopics by remember { mutableStateOf(member.adminPermissions["manage_topics"] == true) }
    var manageInvites by remember { mutableStateOf(member.adminPermissions["manage_invites"] == true) }
    var manageInfo by remember { mutableStateOf(member.adminPermissions["manage_info"] == true) }
    var manageMessages by remember { mutableStateOf(member.adminPermissions["manage_messages"] == true) }
    var deleteConversation by remember { mutableStateOf(member.adminPermissions["delete_conversation"] == true) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("دسترسی‌های مدیر: " + person.displayName) },
        text = {
            Column {
                PermissionSwitch("مدیریت اعضا", manageMembers) { manageMembers = it }
                PermissionSwitch("مدیریت موضوعات گروه", manageTopics) { manageTopics = it }
                PermissionSwitch("ساخت لینک دعوت", manageInvites) { manageInvites = it }
                PermissionSwitch("ویرایش اطلاعات و حالت آهسته", manageInfo) { manageInfo = it }
                PermissionSwitch("مدیریت پیام‌ها", manageMessages) { manageMessages = it }
                PermissionSwitch("حذف دائمی گروه یا کانال", deleteConversation) { deleteConversation = it }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        repository.setConversationAdminRole(conversationId, person.id, "admin", mapOf(
                            "manage_members" to manageMembers,
                            "manage_topics" to manageTopics,
                            "manage_invites" to manageInvites,
                            "manage_info" to manageInfo,
                            "manage_messages" to manageMessages,
                            "delete_conversation" to deleteConversation
                        ))
                    }.onSuccess { onSaved(); onDismiss(); onError("دسترسی‌های مدیر ذخیره شد.") }
                        .onFailure { onError(it.message ?: "ذخیره دسترسی‌ها ناموفق بود.") }
                    busy = false
                }
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

@Composable
private fun PermissionSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
