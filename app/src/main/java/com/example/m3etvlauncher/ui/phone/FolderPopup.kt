package com.example.m3etvlauncher.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.AppFolder
import com.example.m3etvlauncher.ui.components.MorphShape
import kotlinx.coroutines.launch

/**
 * A phone folder opens in place: a card grows out of the folder icon with an expressive spring,
 * morphing from the cookie shape to a rounded card; closing shrinks it back into the icon.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolderPopup(vm: LauncherViewModel, folder: AppFolder, apps: List<AppEntry>, from: Rect?, onClosed: () -> Unit) {
    val p = remember(folder.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val spatial = com.example.m3etvlauncher.ui.components.Motion.spatial<Float>()
    LaunchedEffect(folder.id) { p.animateTo(1f, spatial) }
    fun close(then: () -> Unit = {}) = scope.launch { p.animateTo(0f, com.example.m3etvlauncher.ui.components.Motion.fastSpatial()); onClosed(); then() }
    BackHandler { close() }
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, RoundedPolygon.rectangle(rounding = CornerRounding(0.12f)).normalized()) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("folder_popup")) {
        val d = LocalDensity.current
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val cols = 4
        val rows = ((apps.size + cols - 1) / cols).coerceIn(1, 4)
        val cardW = with(d) { minOf(maxWidth * 0.88f, 380.dp).toPx() }
        val cardH = with(d) { (72.dp + 100.dp * rows).toPx() }
        val f = from ?: Rect(W / 2 - 60, H / 2 - 60, W / 2 + 60, H / 2 + 60)
        val v = p.value
        val cx = lerp(f.center.x, W / 2, v); val cy = lerp(f.center.y, H / 2, v)
        val w = lerp(f.width, cardW, v).coerceAtLeast(1f); val h = lerp(f.height, cardH, v).coerceAtLeast(1f)
        // Scrim; tap outside to close.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * v.coerceIn(0f, 1f)))
            .clickable(remember { MutableInteractionSource() }, null) { close() })
        Box(
            Modifier.offset { IntOffset((cx - w / 2).toInt(), (cy - h / 2).toInt()) }
                .size(with(d) { w.toDp() }, with(d) { h.toDp() })
                .graphicsLayer { rotationZ = lerp(-18f, 0f, v.coerceIn(0f, 1f)) }
                .clip(MorphShape(morph, (v * 1.6f).coerceIn(0f, 1f)))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(remember { MutableInteractionSource() }, null) { },
        ) {
            Column(Modifier.fillMaxSize().padding(12.dp).graphicsLayer { alpha = ((v - 0.45f) / 0.4f).coerceIn(0f, 1f) }) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(folder.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { close { vm.go(Route.Folder(folder.id)) } }) { Text("編集") }
                }
                apps.take(cols * 4).chunked(cols).forEachIndexed { r, line ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        line.forEachIndexed { c, a ->
                            // Icons pop in one after another with a small spring.
                            val k = ((v - 0.5f - 0.04f * (r * cols + c)) / 0.35f).coerceIn(0f, 1f)
                            Box(Modifier.graphicsLayer { scaleX = 0.6f + 0.4f * k; scaleY = scaleX; alpha = k }) {
                                PhoneAppIcon(a, { close(); vm.launch(a.packageName) }, { }, showLabel = true)
                            }
                        }
                        repeat(cols - line.size) { Box(Modifier.size(76.dp)) }
                    }
                }
            }
        }
    }
}
