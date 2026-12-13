package com.example.m3etvlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * App open animation (M3E): the tapped icon's shape grows into the screen with an expressive spring.
 * It morphs from a 9-sided cookie to a square while turning a little, filled with the app's color;
 * the icon grows and fades in the middle. The app opens part way through and appears over it.
 */
object LaunchAnim {
    data class Launch(val pkg: String, val from: Rect, val icon: ImageBitmap, val color: Color, val id: Long = System.nanoTime())
    /** Where each app's icon is on screen right now, in window pixels. */
    val bounds = HashMap<String, Rect>()
    val current = MutableStateFlow<Launch?>(null)
    /** Id of the last launch the overlay actually drew (for tests). */
    @Volatile var drawnId: Long = 0L
    /** How long after the tap the app is started (the shape is mostly grown by then). */
    const val START_APP_MS = 240L
}

/** Remember where this app's icon is, so the open animation starts from it. */
fun Modifier.launchBounds(pkg: String): Modifier = onGloballyPositioned { LaunchAnim.bounds[pkg] = it.boundsInWindow() }
@Suppress("FunctionName") fun Modifier_launchBounds(pkg: String): Modifier = Modifier.launchBounds(pkg)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LaunchOverlay() {
    val l by LaunchAnim.current.collectAsState()
    val launch = l ?: return
    androidx.compose.runtime.SideEffect { LaunchAnim.drawnId = launch.id }
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, RoundedPolygon.rectangle(rounding = androidx.graphics.shapes.CornerRounding(0.06f)).normalized()) }
    val grow = remember(launch.id) { Animatable(0f) }
    val iconFade = remember(launch.id) { Animatable(1f) }
    LaunchedEffect(launch.id) {
        // Expressive spatial spring: fast, with a small overshoot that settles.
        launch { grow.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) }
        kotlinx.coroutines.delay(140)
        iconFade.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
    }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("launch_overlay")) {
        val d = LocalDensity.current
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val p = grow.value
        // The cookie becomes a clean rectangle by the time it is about half grown, so the edge never looks stretched.
        val shapeP = (p * 2.2f).coerceIn(0f, 1f)
        // The shape stays square-ish while it grows, so the morph reads; then it fills the screen.
        val side0 = maxOf(launch.from.width, launch.from.height)
        val left = lerp(launch.from.center.x - side0 / 2, 0f, p)
        val top = lerp(launch.from.center.y - side0 / 2, 0f, p)
        val w = lerp(side0, W, p).coerceAtLeast(1f); val h = lerp(side0, H, p).coerceAtLeast(1f)
        Box(
            Modifier.offset { IntOffset(left.toInt(), top.toInt()) }
                .size(with(d) { w.toDp() }, with(d) { h.toDp() })
                .graphicsLayer { rotationZ = lerp(-24f, 0f, shapeP); alpha = (p * 4f).coerceAtMost(1f) }
                .clip(MorphShape(morph, shapeP))
                .background(launch.color),
            contentAlignment = Alignment.Center,
        ) {
            val iconSide = with(d) { (side0 * lerp(1f, 1.6f, p)).toDp() }
            Image(launch.icon, null, Modifier.size(iconSide).graphicsLayer { alpha = iconFade.value; rotationZ = lerp(24f, 0f, shapeP) })
        }
    }
}
