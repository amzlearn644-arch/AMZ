/*
 * Drawer interaction/layout adaptation based on Telegram Android
 * DrawerLayoutContainer.java (pinned upstream revision below).
 *
 * Upstream: Telegram-Android/TMessagesProj/src/main/java/org/telegram/ui/ActionBar/DrawerLayoutContainer.java
 * Revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Copyright Nikolai Kudashov, 2013-2018. GNU GPL v. 2 or later.
 *
 * Rozhinagram implementation: keeps Telegram's under-content drawer, edge
 * swipe, scrim, RTL-aware translation and close-on-scrim interaction while
 * using Compose and the app-owned DrawerState. It does not import Telegram
 * navigation, accounts, fragments, or network/controller classes.
 */
package com.amz.messenger.telegramport

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun TelegramDrawerLayout(
    drawerState: DrawerState,
    modifier: Modifier = Modifier,
    drawerWidthFraction: Float = 0.78f,
    drawerContent: @Composable (Modifier) -> Unit,
    content: @Composable () -> Unit
) {
    val direction = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    var dragProgress by remember { mutableFloatStateOf(-1f) }
    val targetProgress = if (drawerState.isOpen) 1f else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 230),
        label = "telegram-drawer"
    )
    val progress = if (dragProgress >= 0f) dragProgress else animatedProgress
    val sign = if (direction == LayoutDirection.Ltr) 1f else -1f

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val panelWidth = maxWidth * drawerWidthFraction.coerceIn(0.55f, 0.9f)
        val panelWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            panelWidth.toPx().coerceAtLeast(1f)
        }
        Box(Modifier.fillMaxSize()) {
            drawerContent(Modifier.width(panelWidth).align(Alignment.CenterStart))
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = sign * panelWidthPx * progress }
                    .pointerInput(drawerState, panelWidthPx, direction) {
                        var canDrag = false
                        detectHorizontalDragGestures(
                            onDragStart = { point ->
                                val edge = 28.dp.toPx()
                                canDrag = drawerState.isOpen ||
                                    if (direction == LayoutDirection.Ltr) point.x <= edge
                                    else point.x >= size.width - edge
                                if (canDrag) dragProgress = if (drawerState.isOpen) 1f else 0f
                            },
                            onHorizontalDrag = { change, amount ->
                                if (canDrag) {
                                    change.consume()
                                    dragProgress = (dragProgress + (amount * sign / panelWidthPx))
                                        .coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = {
                                if (canDrag) {
                                    val shouldOpen = dragProgress >= 0.42f
                                    dragProgress = -1f
                                    scope.launch {
                                        if (shouldOpen) drawerState.open() else drawerState.close()
                                    }
                                }
                                canDrag = false
                            },
                            onDragCancel = {
                                if (canDrag) {
                                    dragProgress = -1f
                                    scope.launch {
                                        if (drawerState.isOpen) drawerState.open() else drawerState.close()
                                    }
                                }
                                canDrag = false
                            }
                        )
                    }
            ) {
                content()
                if (progress > 0.001f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 0.32f * progress }
                            .background(Color.Black)
                            .clickable {
                                dragProgress = -1f
                                scope.launch { drawerState.close() }
                            }
                    )
                }
            }
        }
    }
}
