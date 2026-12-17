package com.amz.messenger

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime
import com.amz.messenger.data.SupabaseProvider
import kotlinx.coroutines.delay

/**
 * Shows a short connection hint without leaving a permanent "connecting" label
 * when REST works but the optional Realtime websocket is unavailable.
 */
@Composable
fun rememberAmzConnectionStatus(): String {
    val context = LocalContext.current.applicationContext
    val connectivity = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    val realtimeStatus by SupabaseProvider.client.realtime.status.collectAsState()
    var networkValidated by remember(connectivity) {
        mutableStateOf(hasValidatedInternet(connectivity))
    }
    var connectedBefore by remember { mutableStateOf(false) }
    var visibleStatus by remember { mutableStateOf("در حال اتصال…") }

    DisposableEffect(connectivity) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                networkValidated = hasValidatedInternet(connectivity)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                networkValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onLost(network: Network) {
                networkValidated = hasValidatedInternet(connectivity)
            }
        }
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
        networkValidated = hasValidatedInternet(connectivity)
        onDispose {
            runCatching { connectivity.unregisterNetworkCallback(callback) }
        }
    }

    // The initial hint has a fixed deadline. Realtime status emissions must not
    // restart this timer and keep the label visible indefinitely.
    LaunchedEffect(networkValidated) {
        if (!networkValidated) {
            visibleStatus = "بدون اتصال"
        } else {
            visibleStatus = "در حال اتصال…"
            delay(5_000)
            if (networkValidated && realtimeStatus != Realtime.Status.CONNECTED) {
                visibleStatus = ""
            }
        }
    }

    LaunchedEffect(realtimeStatus, networkValidated) {
        when {
            !networkValidated -> visibleStatus = "بدون اتصال"
            realtimeStatus == Realtime.Status.CONNECTED -> {
                connectedBefore = true
                visibleStatus = ""
            }
            connectedBefore -> {
                visibleStatus = "در حال به‌روزرسانی…"
                delay(3_000)
                if (networkValidated && realtimeStatus != Realtime.Status.CONNECTED) {
                    visibleStatus = ""
                }
            }
        }
    }

    return visibleStatus
}

private fun hasValidatedInternet(connectivity: ConnectivityManager): Boolean {
    val network = connectivity.activeNetwork ?: return false
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
