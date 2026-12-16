package com.amz.messenger

import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.amz.messenger.data.SupabaseProvider
import io.github.jan.supabase.auth.mfa.FactorType
import io.github.jan.supabase.auth.mfa.mfa
import io.github.jan.supabase.gotrue.gotrue
import kotlinx.coroutines.launch

@Composable
fun MfaSettingsDialog(onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var factorId by remember { mutableStateOf("") }
    var qrSvg by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { enabled = runCatching { SupabaseProvider.client.gotrue.mfa.isMfaEnabled }.getOrDefault(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تأیید دومرحله‌ای") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("با برنامه‌هایی مانند Google Authenticator یا Aegis یک کد یک‌بارمصرف بساز. بازیابی حساب بدون دسترسی به عامل پشتیبان ممکن نیست؛ یک عامل پشتیبان امن ثبت کن.")
                if (qrSvg.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                        factory = { context -> WebView(context).apply { settings.javaScriptEnabled = false; loadDataWithBaseURL(null, qrSvg, "image/svg+xml", "UTF-8", null) } },
                        update = { it.loadDataWithBaseURL(null, qrSvg, "image/svg+xml", "UTF-8", null) }
                    )
                    OutlinedTextField(code, { code = it.filter(Char::isDigit).take(8) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("کد ۶ رقمی برنامه") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                if (enabled) Text("تأیید دومرحله‌ای فعال است.", color = MaterialTheme.colorScheme.primary)
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            if (qrSvg.isBlank() && !enabled) {
                TextButton(enabled = !loading, onClick = {
                    loading = true
                    scope.launch {
                        runCatching {
                            val response = SupabaseProvider.client.gotrue.mfa.enroll(factorType = FactorType.TOTP)
                            val (id, _, qr) = response.data
                            factorId = id
                            qrSvg = qr
                        }.onFailure { error = it.message ?: "شروع ثبت‌نام دومرحله‌ای ناموفق بود." }
                        loading = false
                    }
                }) { Text(if (loading) "در حال آماده‌سازی..." else "فعال‌سازی دومرحله‌ای") }
            } else if (qrSvg.isNotBlank()) {
                TextButton(enabled = code.length == 6 && !loading, onClick = {
                    loading = true
                    scope.launch {
                        runCatching {
                            val challenge = SupabaseProvider.client.gotrue.mfa.createChallenge(factorId = factorId)
                            SupabaseProvider.client.gotrue.mfa.verifyChallenge(factorId = factorId, challengeId = challenge.id, code = code)
                            enabled = true
                            qrSvg = ""
                            code = ""
                        }.onFailure { error = it.message ?: "تأیید کد ناموفق بود." }
                        loading = false
                    }
                }) { Text("تأیید و فعال‌سازی") }
            } else {
                TextButton(onClick = onDismiss) { Text("تمام") }
            }
        },
        dismissButton = {
            Row {
                if (enabled) TextButton(onClick = {
                    loading = true
                    scope.launch {
                        runCatching {
                            val factors = SupabaseProvider.client.gotrue.mfa.retrieveFactorsForCurrentUser()
                            factors.forEach { SupabaseProvider.client.gotrue.mfa.unenroll(factorId = it.id) }
                        }.onSuccess { enabled = false; onError("تأیید دومرحله‌ای غیرفعال شد.") }
                            .onFailure { error = it.message ?: "غیرفعال‌سازی ناموفق بود." }
                        loading = false
                    }
                }) { Text("غیرفعال‌سازی", color = MaterialTheme.colorScheme.error) }
                if (qrSvg.isNotBlank()) TextButton(onClick = {
                    scope.launch {
                        runCatching { SupabaseProvider.client.gotrue.mfa.unenroll(factorId = factorId) }
                        qrSvg = ""; factorId = ""; code = ""
                    }
                }) { Text("لغو ثبت‌نام") }
                TextButton(onClick = onDismiss) { Text("بستن") }
            }
        }
    )
}
