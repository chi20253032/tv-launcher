package com.example.m3etvlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Spring-driven focus progress using the theme's expressive spatial spec (0..1). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun animateFocus(focused: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (LocalCalmMotion.current) androidx.compose.animation.core.tween(90) else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "focus",
    )

/** Eco mode "calmer animations" (set from Prefs.calmMotion at the root). */
val LocalCalmMotion = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Focus lift. The shadow follows [shape]; without it graphicsLayer draws a rectangular shadow,
 * which showed up as a square frame around round buttons and rounded cards.
 */
fun Modifier.focusScale(progress: Float, max: Float = 1.1f, shape: androidx.compose.ui.graphics.Shape) = graphicsLayer {
    val s = 1f + (max - 1f) * progress
    scaleX = s; scaleY = s
    this.shape = shape
    clip = false
    shadowElevation = 24f * progress
}

/**
 * Requests focus once the target is laid out. A request made in the first composition can run
 * before lazy lists have placed any children and then silently fails; retry over a few frames.
 */
suspend fun androidx.compose.ui.focus.FocusRequester.requestWhenReady(attempts: Int = 30) {
    repeat(attempts) {
        androidx.compose.runtime.withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return
        kotlinx.coroutines.delay(50)
    }
}
