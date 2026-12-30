package com.amz.messenger

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var enabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
    var unlocked by remember { mutableStateOf(!enabled) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && AppLockStore.isEnabled(context)) {
                enabled = true
                unlocked = false
                pin = ""
            }
            if (event == Lifecycle.Event.ON_START && !AppLockStore.isEnabled(context)) {
                enabled = false
                unlocked = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!enabled || unlocked) {
        content()
    } else {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Fingerprint, null, modifier = Modifier.size(58.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("قفل Rozhinagram", style = MaterialTheme.typography.headlineSmall)
                Text("برای ورود رمز برنامه را وارد کن.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = pin, onValueChange = { pin = AppLockPinRules.normalizeDigits(it).take(12) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("رمز ۶ تا ۱۲ رقمی") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    if (AppLockStore.verifyPin(context, pin)) { unlocked = true; pin = ""; error = null }
                    else { pin = ""; error = "رمز اشتباه است." }
                }, modifier = Modifier.fillMaxWidth(), enabled = pin.length >= 6) { Text("بازکردن قفل") }
                val canBiometric = activity != null && BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
                if (canBiometric) {
                    TextButton(onClick = {
                        val prompt = BiometricPrompt(activity!!, ContextCompat.getMainExecutor(context),
                            object : BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                    unlocked = true
                                    error = null
                                }
                                override fun onAuthenticationError(code: Int, message: CharSequence) {
                                    error = message.toString()
                                }
                            })
                        val info = BiometricPrompt.PromptInfo.Builder()
                            .setTitle(localizeUiText("بازکردن قفل Rozhinagram"))
                            .setSubtitle("تأیید هویت با اثر انگشت یا چهره")
                            .setNegativeButtonText("استفاده از رمز")
                            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                            .build()
                        prompt.authenticate(info)
                    }) { Text("بازکردن با اثر انگشت") }
                }
            }
        }
    }
}
