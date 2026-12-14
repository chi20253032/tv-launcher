package com.example.m3etvlauncher.ui.components

import android.app.ActivityOptions
import android.os.Bundle
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.delay

/**
 * App open / return motion.
 * Open: the real app window grows from the icon's own bounds (system scale-up), started at once.
 * Press: the icon dips with an expressive spring and an M3E shape (circle -> cookie) blooms behind it.
 * Return: on coming home the icons settle back with a spring, nearest the opened app first;
 * the app that was opened gives a small bounce.
 */
object LaunchAnim {
    /** Where each app's icon is on screen right now, in window pixels. */
    val bounds = HashMap<String, Rect>()
    /** The launcher's root view (the source for the window animation). */
    var root: View? = null
    /** The app opened last with the animation, and when (for tests). */
    @Volatile var lastPkg: String? = null
    @Volatile var lastOptions: Bundle? = null
    @Volatile var lastStartNanos: Long = 0L
    /** Bumped each time the launcher comes back after opening an app. */
    val returnTick = mutableIntStateOf(0)

    /** Window animation that grows the app from [pkg]'s icon; null when the icon's place is unknown. */
    fun options(pkg: String): Bundle? {
        val v = root ?: return null
        val r = bounds[pkg] ?: return null
        if (r.width <= 0f || r.height <= 0f) return null
        val o = ActivityOptions.makeScaleUpAnimation(v, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt())
        // Android 13+: the app's splash shows its icon, so the icon reads as turning into the app.
        if (android.os.Build.VERSION.SDK_INT >= 33) o.setSplashScreenStyle(android.window.SplashScreen.SPLASH_SCREEN_STYLE_ICON)
        return o.toBundle()
    }

    fun onLaunched(pkg: String, opts: Bundle?) { lastOptions = opts; lastStartNanos = System.nanoTime(); if (opts != null) lastPkg = pkg }
    /** The app the launcher just came back from (what the return motion centers on). */
    @Volatile var returnedPkg: String? = null

    /** Called when the launcher is shown again; only counts when an app was opened from it. */
    fun onReturn() { val l = lastPkg ?: return; returnedPkg = l; lastPkg = null; returnTick.intValue++ }
}

/** Remember where this app's icon is, so the app can grow out of it. */
fun Modifier.launchBounds(pkg: String): Modifier = onGloballyPositioned { LaunchAnim.bounds[pkg] = it.boundsInWindow() }

/**
 * Icon with the M3E press and return motion. [content] is the icon itself.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LaunchMotionIcon(pkg: String, interaction: MutableInteractionSource, size: Dp, enabled: Boolean, content: @Composable () -> Unit) {
    val pressed by interaction.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        // Fast in, springy out: the dip follows the finger, the release bounces.
        press.animateTo(if (pressed) 1f else 0f,
            if (pressed) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    val settle = remember { Animatable(1f) }
    val tick = LaunchAnim.returnTick.intValue
    LaunchedEffect(tick) {
        if (tick == 0 || !enabled) return@LaunchedEffect
        val opened = LaunchAnim.returnedPkg
        val me = LaunchAnim.bounds[pkg]; val from = opened?.let { LaunchAnim.bounds[it] }
        // Nearest to the opened app settles first; the opened one bounces a bit larger.
        val dist = if (me != null && from != null) (me.center - from.center).getDistance() else 0f
        settle.snapTo(if (pkg == opened) 0.7f else 0.9f)
        delay((dist / 8f).toLong().coerceAtMost(160))
        settle.animateTo(1f, spring(dampingRatio = if (pkg == opened) 0.4f else 0.6f, stiffness = Spring.StiffnessMediumLow))
    }
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    Box(contentAlignment = Alignment.Center) {
        if (enabled) Box(
            Modifier.size(size * 1.18f)
                .graphicsLayer { alpha = press.value.coerceIn(0f, 1f); scaleX = 0.7f + 0.3f * press.value; scaleY = scaleX; rotationZ = 30f * press.value }
                .clip(MorphShape(morph, press.value.coerceIn(0f, 1f)))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Box(Modifier.graphicsLayer {
            val s = (1f - 0.12f * press.value) * settle.value
            scaleX = s; scaleY = s
        }) { content() }
    }
}

/** TV cards: dip when the remote's OK is pressed (springy release), and settle back after returning from the app. */
@Composable
fun Modifier.pressAndReturn(pkg: String, source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(if (pressed) 1f else 0f,
            if (pressed) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    val settle = remember { Animatable(1f) }
    val tick = LaunchAnim.returnTick.intValue
    LaunchedEffect(tick) {
        if (tick == 0 || LaunchAnim.returnedPkg != pkg) return@LaunchedEffect
        settle.snapTo(0.85f)
        settle.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    return this.graphicsLayer { val s = (1f - 0.07f * press.value) * settle.value; scaleX = s; scaleY = s }
}
