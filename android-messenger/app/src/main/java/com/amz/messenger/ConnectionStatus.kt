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
 * The visible state is based on the actual Supabase Realtime websocket state
 * plus Android's validated-network state. A reachable REST endpoint is not
 * treated as proof that the websocket is connected.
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

    LaunchedEffect(realtimeStatus, networkValidated) {
        when {
            !networkValidated -> visibleStatus = "بدون اتصال"
            realtimeStatus == Realtime.Status.CONNECTED -> {
                connectedBefore = true
                visibleStatus = ""
            }
            connectedBefore -> visibleStatus = "در حال به‌روزرسانی…"
            else -> {
                visibleStatus = "در حال اتصال…"
                // REST messaging can already work while the realtime socket is reconnecting.
                // Do not leave a permanent "connecting" label over a usable chat.
                delay(8_000)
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
