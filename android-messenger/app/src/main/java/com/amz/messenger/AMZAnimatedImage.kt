package com.amz.messenger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage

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
    val loader = remember(context) { (context.applicationContext as AMZApplication).imageLoader }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        imageLoader = loader,
        contentScale = contentScale,
        onLoading = { onLoading() },
        onSuccess = { onSuccess() },
        onError = { onError() }
    )
}
