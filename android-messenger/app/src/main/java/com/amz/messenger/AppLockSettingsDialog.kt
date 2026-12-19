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
fun AppLockSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var oldPin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var inlineSuccess by remember { mutableStateOf<String?>(null) }
    val invalidLength = first.isNotEmpty() && first.length !in 6..12
    val validNewPin = first.length in 6..12 && first == second

    MessengerFullScreenPage("قفل برنامه", onDismiss) {
        Text(
            localizeUiText(
                if (enabled)
                    "قفل برنامه فعال است. برای تغییر یا لغو آن ابتدا رمز فعلی را وارد کن."
                else
                    "پس از نصب، قفل برنامه خاموش است. برای فعال‌سازی، یک رمز ۶ تا ۱۲ رقمی انتخاب کن."
            )
        )
        Spacer(Modifier.height(14.dp))

        if (enabled) {
            OutlinedTextField(
                value = oldPin,
                onValueChange = { oldPin = AppLockStore.normalizeDigits(it).filter(Char::isDigit).take(16); inlineError = null; inlineSuccess = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(localizeUiText("رمز فعلی")) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = inlineError != null
            )
            Spacer(Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = first,
            onValueChange = { first = AppLockStore.normalizeDigits(it).filter(Char::isDigit).take(16); inlineError = null; inlineSuccess = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(localizeUiText(if (enabled) "رمز جدید" else "رمز جدید")) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = invalidLength
        )
        if (invalidLength) {
            Text(
                localizeUiText("رمز باید حداقل ۶ و حداکثر ۱۲ رقم باشد."),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = second,
            onValueChange = { second = AppLockStore.normalizeDigits(it).filter(Char::isDigit).take(16); inlineError = null; inlineSuccess = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(localizeUiText("تکرار رمز")) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = second.isNotEmpty() && first != second
        )
        if (inlineError != null) {
            Spacer(Modifier.height(7.dp))
            Text(inlineError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (inlineSuccess != null) {
            Spacer(Modifier.height(7.dp))
            Text(inlineSuccess.orEmpty(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(18.dp))

        Button(
            enabled = validNewPin && (!enabled || oldPin.length in 6..12),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (enabled && !AppLockStore.verifyPin(context, oldPin)) {
                    inlineError = localizeUiText("رمز فعلی اشتباه است.")
                    oldPin = ""
                    return@Button
                }
                runCatching { AppLockStore.setPin(context, first) }
                    .onSuccess {
                        enabled = true
                        oldPin = ""
                        first = ""
                        second = ""
                        inlineError = null
                        inlineSuccess = localizeUiText("رمز قفل برنامه با موفقیت ذخیره شد.")
                    }
                    .onFailure { inlineError = it.message ?: localizeUiText("ذخیره رمز ناموفق بود.") }
            }
        ) { Text(localizeUiText(if (enabled) "تغییر رمز" else "فعال‌سازی قفل")) }

        if (enabled) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = oldPin.length in 6..12,
                onClick = {
                    if (!AppLockStore.verifyPin(context, oldPin)) {
                        inlineError = localizeUiText("رمز فعلی اشتباه است.")
                        oldPin = ""
                    } else {
                        runCatching { AppLockStore.remove(context) }
                            .onSuccess {
                                enabled = false
                                oldPin = ""
                                first = ""
                                second = ""
                                inlineError = null
                                inlineSuccess = localizeUiText("قفل برنامه غیرفعال شد.")
                            }
                            .onFailure {
                                inlineError = it.message ?: localizeUiText("غیرفعال‌کردن قفل ناموفق بود.")
                                inlineSuccess = null
                            }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(localizeUiText("غیرفعال‌سازی قفل"), color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            localizeUiText("برای تغییر رمز یا غیرفعال‌کردن قفل، واردکردن رمز فعلی الزامی است."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
