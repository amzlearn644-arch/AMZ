package com.amz.messenger

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shows actual internet + Supabase reachability, not merely whether Wi-Fi is enabled.
 * AMZ is shown when either the Supabase REST endpoint or the realtime socket is healthy.
 */
@Composable
fun rememberAmzConnectionStatus(): String {
    val context = LocalContext.current.applicationContext
    val connectivity = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("در حال اتصال\u200E...") }
    val checking = remember { AtomicBoolean(false) }
    var hadWorkingBackend by remember { mutableStateOf(false) }
    var recoveringConnection by remember { mutableStateOf(false) }
    var backendReachable by remember { mutableStateOf(false) }
    val realtimeConnected = GlobalRealtimeStatus.connected

    fun hasValidatedInternet(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun checkBackend() {
        if (!hasValidatedInternet()) {
            status = "بدون اتصال"
            hadWorkingBackend = false
            recoveringConnection = true
            return
        }
        if (!checking.compareAndSet(false, true)) return
        if (!hadWorkingBackend && !realtimeConnected) {
            status = if (recoveringConnection) "در حال به‌روزرسانی\u200E..." else "در حال اتصال\u200E..."
        }
        scope.launch {
            val reachable = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = (URL("${BuildConfig.SUPABASE_URL}/auth/v1/health").openConnection() as HttpURLConnection)
                    try {
                        connection.requestMethod = "GET"
                        connection.connectTimeout = 4_000
                        connection.readTimeout = 4_000
                        connection.setRequestProperty("Accept", "application/json")
                        connection.connect()
                        connection.responseCode in 200..299
                    } finally {
                        connection.disconnect()
                    }
                }.getOrDefault(false)
            }
            backendReachable = reachable
            val socketConnectedNow = GlobalRealtimeStatus.connected
            if (reachable || socketConnectedNow) {
                status = "AMZ"
                hadWorkingBackend = true
                recoveringConnection = false
            } else {
                recoveringConnection = hadWorkingBackend || recoveringConnection
                status = if (recoveringConnection) "در حال به‌روزرسانی\u200E..." else "در حال اتصال\u200E..."
            }
            checking.set(false)
        }
    }

    DisposableEffect(connectivity) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch { checkBackend() }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scope.launch { checkBackend() }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    if (!hasValidatedInternet()) {
                        status = "بدون اتصال"
                        hadWorkingBackend = false
                        recoveringConnection = true
                    } else checkBackend()
                }
            }
        }
        runCatching {
            connectivity.registerDefaultNetworkCallback(callback)
        }
        checkBackend()
        onDispose {
            runCatching { connectivity.unregisterNetworkCallback(callback) }
        }
    }

    LaunchedEffect(backendReachable, realtimeConnected) {
        status = when {
            !hasValidatedInternet() -> "بدون اتصال"
            backendReachable || realtimeConnected -> "AMZ"
            recoveringConnection -> "در حال به‌روزرسانی\u200E..."
            else -> "در حال اتصال\u200E..."
        }
    }

    LaunchedEffect(connectivity) {
        while (isActive) {
            delay(15_000)
            checkBackend()
        }
    }

    return status
}
