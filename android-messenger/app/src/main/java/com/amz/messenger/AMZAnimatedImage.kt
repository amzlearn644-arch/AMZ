package com.amz.messenger

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.diskCacheKey
import coil3.request.memoryCacheKey

@Composable
fun AMZAnimatedImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    onLoading: () -> Unit = {},
    onSuccess: () -> Unit = {},
    onError: () -> Unit = {}
) {
    val context = LocalContext.current
    val request = remember(model, context) {
        val raw = model as? String
        val parsed = raw?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val stableKey = when {
            raw == null -> null
            parsed?.host?.endsWith("supabase.co") == true -> parsed.path?.takeIf(String::isNotBlank) ?: raw
            else -> raw
        }
        ImageRequest.Builder(context)
            .data(model)
            .crossfade(180)
            .apply {
                if (stableKey != null) {
                    memoryCacheKey(stableKey)
                    diskCacheKey(stableKey)
                }
            }
            .build()
    }

    // The application singleton shares memory and persistent disk caches across every screen.
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        onLoading = { onLoading() },
        onSuccess = { onSuccess() },
        onError = { onError() }
    )
}
