package com.amz.messenger

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime
import com.amz.messenger.data.SupabaseProvider

/**
 * Reports the real Android network state and Supabase Realtime WebSocket state.
 *
 * No timer is used to hide a failed connection: CONNECTED is shown only when
 * Supabase reports an established WebSocket; CONNECTING only while it is
 * actually connecting. A disconnected socket is not misreported as online.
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

    DisposableEffect(connectivity) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                networkValidated = hasValidatedInternet(connectivity)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                networkValidated =
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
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

    return when {
        !networkValidated -> "بدون اتصال"
        realtimeStatus == Realtime.Status.CONNECTING -> "در حال اتصال…"
        realtimeStatus == Realtime.Status.CONNECTED -> "متصل"
        else -> "اتصال Realtime برقرار نیست"
    }
}

private fun hasValidatedInternet(connectivity: ConnectivityManager): Boolean {
    val network = connectivity.activeNetwork ?: return false
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
