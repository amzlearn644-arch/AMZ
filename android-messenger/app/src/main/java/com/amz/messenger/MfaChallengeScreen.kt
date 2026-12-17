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
import com.amz.messenger.data.MfaFactorOption
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MfaChallengeScreen(auth: AuthRepository, onVerified: () -> Unit, onSignOut: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var factors by remember { mutableStateOf<List<MfaFactorOption>>(emptyList()) }
    var selectedFactorId by remember { mutableStateOf<String?>(null) }
    var factorMenuExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(auth) {
        factors = runCatching { auth.getVerifiedMfaFactors() }.getOrDefault(emptyList())
        selectedFactorId = factors.firstOrNull()?.id
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("تأیید دومرحله‌ای", style = MaterialTheme.typography.headlineSmall)
            Text("کد برنامه احراز هویت را وارد کن.")
            Spacer(Modifier.height(16.dp))
            if (factors.size > 1) {
                ExposedDropdownMenuBox(
                    expanded = factorMenuExpanded,
                    onExpandedChange = { factorMenuExpanded = !factorMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = factors.firstOrNull { it.id == selectedFactorId }?.name ?: "عامل احراز هویت",
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        label = { Text("دستگاه احراز هویت") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = factorMenuExpanded) }
                    )
                    ExposedDropdownMenu(expanded = factorMenuExpanded, onDismissRequest = { factorMenuExpanded = false }) {
                        factors.forEach { factor ->
                            DropdownMenuItem(
                                text = { Text(factor.name) },
                                onClick = { selectedFactorId = factor.id; factorMenuExpanded = false }
                            )
                        }
                    }
                }
            }
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("کد شش‌رقمی") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(enabled = code.length == 6 && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { auth.verifyMfaChallenge(code, selectedFactorId) }
                        .onSuccess { onVerified() }
                        .onFailure { error = it.message ?: "کد تأیید نامعتبر است." }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "در حال بررسی..." else "تأیید و ورود") }
            TextButton(onClick = onSignOut) { Text("خروج از حساب") }
        }
    }
}
