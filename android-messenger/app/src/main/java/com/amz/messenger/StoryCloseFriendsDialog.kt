package com.amz.messenger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.ChatRepository
import com.amz.messenger.data.Profile
import kotlinx.coroutines.launch

@Composable
fun StoryCloseFriendsDialog(userId: String, repository: ChatRepository, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(userId) {
        friends = runCatching { repository.getStoryCloseFriends(userId) }.getOrDefault(emptyList())
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("دوستان نزدیک استوری") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(query, {
                    query = it
                    scope.launch { results = runCatching { repository.searchUsers(it) }.getOrDefault(emptyList()) }
                }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("جستجوی نام کاربری") })
                if (loading) CircularProgressIndicator()
                else {
                    Text("فهرست دوستان نزدیک", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(Modifier.heightIn(max = 150.dp)) {
                        items(friends, key = { it.id }) { person ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                MessengerAvatar(person.avatarUrl, person.displayName, 32)
                                Spacer(Modifier.width(8.dp))
                                androidx.compose.material3.Text(person.displayName, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { repository.removeStoryCloseFriend(userId, person.id) }
                                            .onSuccess { friends = friends.filterNot { it.id == person.id } }
                                            .onFailure { onError(it.message ?: "حذف دوست ناموفق بود.") }
                                    }
                                }) { Text("حذف") }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("افزودن", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(Modifier.heightIn(max = 150.dp)) {
                        items(results.filterNot { p -> friends.any { it.id == p.id } }, key = { it.id }) { person ->
                            Row(Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    runCatching { repository.addStoryCloseFriend(userId, person.id) }
                                        .onSuccess { friends = friends + person; query = ""; results = emptyList() }
                                        .onFailure { onError(it.message ?: "افزودن دوست ناموفق بود.") }
                                }
                            }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MessengerAvatar(person.avatarUrl, person.displayName, 32)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    androidx.compose.material3.Text(person.displayName)
                                    androidx.compose.material3.Text("@" + person.username, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } }
    )
}
