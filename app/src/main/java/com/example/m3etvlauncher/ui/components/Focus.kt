package com.example.m3etvlauncher.ui.components

import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.composed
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
fun Modifier.focusScale(progress: Float, max: Float = 1.1f, shape: androidx.compose.ui.graphics.Shape,
                        glow: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) = graphicsLayer {
    val s = 1f + (max - 1f) * progress
    scaleX = s; scaleY = s
    this.shape = shape
    clip = false
    shadowElevation = (if (glow.isSpecified) 40f else 24f) * progress
    // Colored glow (Android 9+): the shadow takes the app/theme color instead of black.
    if (glow.isSpecified) { ambientShadowColor = glow; spotShadowColor = glow }
}

/** A soft light sweep across a focused card (M3 Expressive "sheen"). */
fun Modifier.focusSheen(progress: Float, phase: Float) = drawWithContent {
    drawContent()
    if (progress > 0.01f) {
        val x = size.width * (phase * 2f - 0.5f)
        drawRect(androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.22f * progress), androidx.compose.ui.graphics.Color.Transparent),
            start = androidx.compose.ui.geometry.Offset(x - size.width * 0.3f, 0f), end = androidx.compose.ui.geometry.Offset(x + size.width * 0.3f, size.height)))
    }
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


/** Whether the OK/center key is physically held right now (tracked by MainActivity). */
object HeldKeys {
    @Volatile var centerHeld = false
    fun isCenter(code: Int) = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER ||
        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || code == android.view.KeyEvent.KEYCODE_BUTTON_A
}

/**
 * For dialogs opened by a long press: ignore the OK key until it has been released once,
 * so letting go of the long press does not click the first button (e.g. "開く").
 */
fun androidx.compose.ui.Modifier.swallowHeldCenter(): androidx.compose.ui.Modifier = composed {
    val armed = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(!HeldKeys.centerHeld) }
    androidx.compose.ui.Modifier.onPreviewKeyEvent { e ->
        if (armed.value || !HeldKeys.isCenter(e.nativeKeyEvent.keyCode)) return@onPreviewKeyEvent false
        // The held key's UP goes to the window that got its DOWN, not this one: a fresh DOWN (repeat 0) is a new press.
        val n = e.nativeKeyEvent
        if (n.action == android.view.KeyEvent.ACTION_DOWN && n.repeatCount == 0) { armed.value = true; HeldKeys.centerHeld = false; return@onPreviewKeyEvent false }
        if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) { armed.value = true; HeldKeys.centerHeld = false }
        true
    }
}
