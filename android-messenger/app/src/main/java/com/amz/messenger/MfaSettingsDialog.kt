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
import com.amz.messenger.data.AuthRepository
import com.amz.messenger.data.MfaFactorOption
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.mfa.FactorType
import kotlinx.coroutines.launch

@Composable
fun MfaSettingsDialog(onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var factorId by remember { mutableStateOf("") }
    var qrSvg by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(false) }
    var factors by remember { mutableStateOf<List<MfaFactorOption>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refreshFactors() {
        factors = runCatching { AuthRepository().getVerifiedMfaFactors() }.getOrDefault(emptyList())
        enabled = factors.isNotEmpty()
    }

    suspend fun beginEnrollment(backup: Boolean) {
        val response = SupabaseProvider.client.auth.mfa.enroll(
            factorType = FactorType.TOTP,
            friendlyName = if (backup) "AMZ Backup Authenticator" else "AMZ Authenticator"
        )
        factorId = response.id
        qrSvg = response.data.qrCode
    }

    LaunchedEffect(Unit) { refreshFactors() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تأیید دومرحله‌ای") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("یک برنامه احراز هویت ثبت کن. برای پشتیبان، می‌توانی یک برنامه یا دستگاه دوم را هم ثبت کنی؛ هر عامل مستقل، کد یک‌بارمصرف خودش را دارد.")
                if (qrSvg.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                        factory = { context -> WebView(context).apply { settings.javaScriptEnabled = false; loadDataWithBaseURL(null, qrSvg, "image/svg+xml", "UTF-8", null) } },
                        update = { it.loadDataWithBaseURL(null, qrSvg, "image/svg+xml", "UTF-8", null) }
                    )
                    OutlinedTextField(code, { code = it.filter(Char::isDigit).take(8) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("کد ۶ رقمی برنامه") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                if (enabled) {
                    Text("تأیید دومرحله‌ای فعال است؛ ${factors.size} عامل تأییدشده ثبت شده.", color = MaterialTheme.colorScheme.primary)
                    factors.forEach { factor ->
                        Text("• ${factor.name}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (factors.size == 1) Text("پیشنهاد: یک عامل دوم روی دستگاه یا برنامهٔ جدا ثبت کن.", style = MaterialTheme.typography.bodySmall)
                }
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            if (qrSvg.isBlank() && (!enabled || factors.size < 2)) {
                TextButton(enabled = !loading, onClick = {
                    loading = true
                    scope.launch {
                        runCatching { beginEnrollment(backup = enabled) }
                            .onFailure { error = it.message ?: "شروع ثبت‌نام دومرحله‌ای ناموفق بود." }
                        loading = false
                    }
                }) {
                    Text(if (loading) "در حال آماده‌سازی..." else if (enabled) "افزودن عامل پشتیبان" else "فعال‌سازی دومرحله‌ای")
                }
            } else if (qrSvg.isNotBlank()) {
                TextButton(enabled = code.length == 6 && !loading, onClick = {
                    loading = true
                    scope.launch {
                        runCatching {
                            val challenge = SupabaseProvider.client.auth.mfa.createChallenge(factorId = factorId)
                            SupabaseProvider.client.auth.mfa.verifyChallenge(factorId = factorId, challengeId = challenge.id, code = code)
                            qrSvg = ""
                            factorId = ""
                            code = ""
                            refreshFactors()
                        }.onFailure { error = it.message ?: "تأیید کد ناموفق بود." }
                        loading = false
                    }
                }) { Text("تأیید و ثبت عامل") }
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
                            AuthRepository().disableMfaFactors()
                        }.onSuccess { enabled = false; onError("تأیید دومرحله‌ای غیرفعال شد.") }
                            .onFailure { error = it.message ?: "غیرفعال‌سازی ناموفق بود." }
                        loading = false
                    }
                }) { Text("غیرفعال‌سازی", color = MaterialTheme.colorScheme.error) }
                if (qrSvg.isNotBlank()) TextButton(onClick = {
                    scope.launch {
                        runCatching { SupabaseProvider.client.auth.mfa.unenroll(factorId = factorId) }
                        qrSvg = ""; factorId = ""; code = ""
                    }
                }) { Text("لغو ثبت‌نام") }
                TextButton(onClick = onDismiss) { Text("بستن") }
            }
        }
    )
}
