package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.amz.messenger.data.AuthRepository
import kotlinx.coroutines.launch

@Composable
fun MfaChallengeScreen(auth: AuthRepository, onVerified: () -> Unit, onSignOut: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("تأیید دومرحله‌ای", style = MaterialTheme.typography.headlineSmall)
            Text("کد برنامه احراز هویت را وارد کن.")
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("کد شش‌رقمی") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(enabled = code.length == 6 && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { auth.verifyMfaChallenge(code) }
                        .onSuccess { onVerified() }
                        .onFailure { error = it.message ?: "کد تأیید نامعتبر است." }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "در حال بررسی..." else "تأیید و ورود") }
            TextButton(onClick = onSignOut) { Text("خروج از حساب") }
        }
    }
}
