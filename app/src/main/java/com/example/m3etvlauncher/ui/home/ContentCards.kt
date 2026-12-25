package com.example.m3etvlauncher.ui.home

import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.ui.components.animateFocus
import com.example.m3etvlauncher.ui.components.focusScale
import kotlinx.coroutines.delay

/** Generic media card (16:9 or 2:3) with optional muted video preview after focus dwell. */
@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaCard(
    title: String,
    image: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    previewVideo: String? = null,
    width: Dp = 280.dp,
    height: Dp = 158.dp,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (focused) onFocused() }
    LaunchedEffect(focused, previewVideo) {
        playing = false
        if (focused && previewVideo != null) { delay(1500); playing = true }
    }
    val shape = RoundedCornerShape((24 - 10 * p).dp)
    Column(Modifier.width(width)) {
        Box(
            modifier
                .size(width, height)
                .focusScale(p, 1.1f, shape)
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border((4 * p).dp, colors.primary.copy(alpha = p), shape)
                .clickable(interactionSource = source, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) AsyncImage(image, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(12.dp))
            if (playing && previewVideo != null) VideoPreview(previewVideo)
        }
        Text(
            title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = lerp(colors.onSurfaceVariant, colors.onSurface, p), modifier = Modifier.padding(top = 10.dp),
        )
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
        }
    }
}

@AndroidOptIn(UnstableApi::class)
@Composable
private fun VideoPreview(url: String) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url)); volume = 0.3f; repeatMode = ExoPlayer.REPEAT_MODE_ONE
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                this.player = player
                isFocusable = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}
