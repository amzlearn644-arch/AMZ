package com.amz.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amz.admin.data.AdminApi
import com.amz.admin.data.AdminUser
import com.amz.admin.data.Auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); Auth.initialize(applicationContext); setContent { AdminApp() } }
}

private val navy = Color(0xFF0D1722)
private val panel = Color(0xFF172635)
private val blue = Color(0xFF53B7EF)

@Composable
private fun AdminApp() {
    val scope = rememberCoroutineScope()
    var logged by remember { mutableStateOf(Auth.currentUserId() != null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AdminUser?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(primary = blue, background = navy, surface = panel)) {
        Surface(Modifier.fillMaxSize(), color = navy) {
            if (!logged) {
                LoginPanel(busy, error, onLogin = { id, pass ->
                    busy = true; error = ""
                    scope.launch { runCatching { Auth.signIn(id, pass) }.onSuccess { logged = true }.onFailure { error = it.message ?: "ورود ناموفق بود" }; busy = false }
                })
            } else {
                LaunchedEffect(logged) {
                    busy = true
                    runCatching { AdminApi.listUsers() }.onSuccess { users = it; error = "" }.onFailure { error = it.message ?: "دریافت حساب‌ها ناموفق بود" }
                    busy = false
                }
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(navy, Color(0xFF10283A)))).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("AMZ Admin", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("مدیریت حساب‌های Rozhinagram", color = Color(0xFF9FB5C6), fontSize = 13.sp)
                        }
                        IconButton(onClick = { scope.launch { busy = true; runCatching { AdminApi.listUsers() }.onSuccess { users = it }.onFailure { error = it.message ?: "خطا" }; busy = false } }) { Icon(Icons.Default.Refresh, null, tint = blue) }
                        IconButton(onClick = { scope.launch { Auth.signOut(); logged = false; users = emptyList() } }) { Icon(Icons.Default.Logout, null, tint = Color.LightGray) }
                    }
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("جست‌وجو با شماره، نام یا نام کاربری") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(15.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("حساب‌ها", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("${users.size} حساب", color = blue)
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(color = Color(0xFF3B252B), shape = RoundedCornerShape(12.dp)) { Text(error, Modifier.padding(12.dp), color = Color(0xFFFFB4AB)) }
                    }
                    Spacer(Modifier.height(10.dp))
                    val filtered = users.filter { listOf(it.phone, it.displayName, it.username).any { value -> value.contains(search, true) } }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.id }) { user ->
                            Surface(color = panel, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth().clickable { selected = user }) {
                                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(user.displayName.ifBlank { "بدون اسم مستعار" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text("@${user.username.ifBlank { "بدون نام کاربری" }}", color = blue, fontSize = 13.sp)
                                        Text(user.phone.ifBlank { "شماره ثبت نشده" }, color = Color(0xFFB4C3CF), fontSize = 13.sp)
                                    }
                                    IconButton(onClick = { selected = user }) { Icon(Icons.Default.Delete, "حذف حساب", tint = Color(0xFFFF8585)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    selected?.let { user ->
        var confirm by remember(user.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(if (confirm) "حذف دائمی حساب؟" else "جزئیات حساب") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("نام مستعار: ${user.displayName}")
                Text("نام کاربری: @${user.username}")
                Text("شماره: ${user.phone}")
                if (confirm) Text("این عملیات قابل بازگشت نیست و حساب از سرور حذف خواهد شد.", color = Color(0xFFFF8A80))
            } },
            confirmButton = {
                if (!confirm) TextButton(onClick = { confirm = true }) { Text("حذف حساب", color = Color(0xFFFF7777)) }
                else TextButton(onClick = {
                    scope.launch {
                        busy = true
                        runCatching { AdminApi.deleteUser(user.id) }
                            .onSuccess { users = users.filterNot { it.id == user.id }; selected = null; error = "" }
                            .onFailure { error = it.message ?: "حذف حساب ناموفق بود" }
                        busy = false
                    }
                }) { Text("بله، حذف کن", color = Color(0xFFFF7777)) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("انصراف") } },
            containerColor = panel
        )
    }
}

@Composable
private fun LoginPanel(busy: Boolean, error: String, onLogin: (String, String) -> Unit) {
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(25.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(color = Color(0xFF1976B9), shape = RoundedCornerShape(24.dp)) { Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) { Text("A", fontSize = 43.sp, color = Color.White, fontWeight = FontWeight.Black) } }
        Spacer(Modifier.height(18.dp))
        Text("AMZ Admin", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("ورود مدیر Rozhinagram", color = Color(0xFF9FB5C6))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(identifier, { identifier = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("شماره تلفن یا نام کاربری") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("رمز عبور") }, visualTransformation = PasswordVisualTransformation())
        if (error.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(error, color = Color(0xFFFF9999)) }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onLogin(identifier, password) }, enabled = !busy && identifier.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) { Text(if (busy) "در حال ورود..." else "ورود امن") }
        Spacer(Modifier.height(12.dp))
        Text("دسترسی فهرست حساب‌ها فقط برای مدیر تأییدشده فعال است.", color = Color(0xFF829AAA), fontSize = 11.sp)
    }
}
