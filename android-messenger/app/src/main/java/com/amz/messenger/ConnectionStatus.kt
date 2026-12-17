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
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.amz.messenger.data.ChatRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shows the app name only while Android has validated internet and the
 * authenticated messaging backend responds. Realtime WebSocket state is not
 * exposed here; REST remains the source of truth for send/receipt availability.
 */
@Composable
fun rememberAmzConnectionStatus(repository: ChatRepository, userId: String?): String {
    val context = LocalContext.current.applicationContext
    val connectivity = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    var networkValidated by remember(connectivity) {
        mutableStateOf(hasValidatedInternet(connectivity))
    }
    var backendReady by remember(userId) { mutableStateOf(false) }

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

    LaunchedEffect(userId, networkValidated, repository) {
        backendReady = false
        while (isActive) {
            backendReady = if (networkValidated && !userId.isNullOrBlank()) {
                withTimeoutOrNull(5_000) {
                    runCatching {
                        repository.checkMessagingBackend(userId)
                        true
                    }.getOrDefault(false)
                } == true
            } else {
                false
            }
            delay(if (backendReady) 15_000 else 5_000)
        }
    }

    return if (networkValidated && backendReady) "Rozhinagram" else "Connecting…"
}

private fun hasValidatedInternet(connectivity: ConnectivityManager): Boolean {
    val network = connectivity.activeNetwork ?: return false
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
