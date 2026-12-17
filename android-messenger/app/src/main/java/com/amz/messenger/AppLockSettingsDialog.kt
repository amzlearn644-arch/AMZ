package com.amz.messenger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun AppLockSettingsDialog(onDismiss: () -> Unit, onChanged: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
    MessengerFullScreenPage("قفل برنامه", onDismiss) {
        Text(if (enabled) "قفل برنامه فعال است. می‌توانی رمز را تغییر بدهی یا قفل را برداری." else "برای محافظت از پیام‌ها یک رمز ۶ تا ۱۲ رقمی انتخاب کن. در دستگاه‌های سازگار، اثر انگشت نیز برای بازکردن قفل در دسترس است.")
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(first, { first = it.filter(Char::isDigit).take(12) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("رمز جدید") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(second, { second = it.filter(Char::isDigit).take(12) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("تکرار رمز") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        Spacer(Modifier.height(18.dp))
        Button(enabled = first.length in 6..12 && first == second, modifier = Modifier.fillMaxWidth(), onClick = {
            runCatching { AppLockStore.setPin(context, first) }
                .onSuccess { enabled = true; first = ""; second = ""; onChanged(); onError("قفل برنامه فعال شد.") }
                .onFailure { onError(it.message ?: "فعال‌سازی قفل ناموفق بود.") }
        }) { Text(if (enabled) "تغییر رمز" else "فعال‌سازی") }
        if (enabled) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { AppLockStore.remove(context); enabled = false; onChanged(); onError("قفل برنامه غیرفعال شد.") }, modifier = Modifier.fillMaxWidth()) {
                Text("غیرفعال‌سازی قفل", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
