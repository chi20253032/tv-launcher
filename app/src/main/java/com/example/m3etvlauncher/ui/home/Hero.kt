package com.example.m3etvlauncher.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** What the panel above the rows is about. [image]: a URL or an [ImageBitmap]. */
data class Hero(val title: String, val text: String, val image: Any?, val meta: String = "", val icon: ImageBitmap? = null)

/** The focused programme or app in large type. Its height never changes, so the rows below stay put. */
@Composable
fun HeroPanel(hero: Hero?) {
    Box(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 56.dp).testTag("hero")) {
        AnimatedContent(hero, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, contentKey = { it?.title }, label = "hero") { h ->
            if (h == null) Box(Modifier.fillMaxSize())
            else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                h.icon?.let { Image(it, null, Modifier.size(72.dp)) }
                Column(Modifier.widthIn(max = 560.dp)) {
                    Text(h.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (h.meta.isNotBlank()) Text(h.meta, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (h.text.isNotBlank()) Text(h.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The picture behind the panel, fading out toward the text and the rows. */
@Composable
fun HeroImage(image: Any?, modifier: Modifier) {
    // Only once the focus rests: running along a row must not load every picture.
    var shown by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(image) { delay(350); shown = image }
    Crossfade(shown, modifier.fillMaxWidth(0.55f).height(280.dp)
        .graphicsLayer { alpha = 0.7f; compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black)), blendMode = BlendMode.DstIn)
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
        }, tween(400), label = "heroImage") { i ->
        when (i) {
            is ImageBitmap -> Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            null -> Box(Modifier.fillMaxSize())
            else -> AsyncImage(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

internal fun suggestedTitle(hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) = when (hour) {
    in 5..10 -> "朝によく使うアプリ"
    in 11..16 -> "昼によく使うアプリ"
    in 17..22 -> "夜によく使うアプリ"
    else -> "深夜によく使うアプリ"
}
