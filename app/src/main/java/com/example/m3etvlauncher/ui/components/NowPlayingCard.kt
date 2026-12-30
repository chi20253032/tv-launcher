package com.example.m3etvlauncher.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.core.NowPlaying
import kotlinx.coroutines.delay

/** What is playing, with its picture and buttons. The same card on the TV home, the phone home and the phone remote. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NowPlayingCard(t: NowPlaying.Track, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null, onFocused: () -> Unit = {}, onCommand: (NowPlaying.Command) -> Unit) {
    val c = MaterialTheme.colorScheme
    val calm = LocalCalmMotion.current
    val progress by produceState(0f, t) {
        while (true) {
            value = if (t.duration > 0) t.positionNow().toFloat() / t.duration else 0f
            if (!t.playing) break
            delay(1_000)
        }
    }
    Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, contentColor = c.onSurface, modifier = modifier.testTag("now_playing").onFocusEnter(onFocused)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Art(t.art, Modifier.then(if (onOpen != null) Modifier.focusRing(RoundedCornerShape(20.dp)).clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = com.example.m3etvlauncher.core.tr("開く"), onClick = onOpen) else Modifier))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.artist.isNotBlank()) androidx.compose.material3.Text(t.artist, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.duration > 0) LinearWavyProgressIndicator(progress = { progress }, amplitude = { if (t.playing && !calm) 1f else 0f }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (t.canPrev) Btn(Icons.Rounded.SkipPrevious, "前へ") { onCommand(NowPlaying.Command.Previous) }
                    if (t.canSeek) Btn(Icons.Rounded.Replay10, "10 秒戻す") { onCommand(NowPlaying.Command.Back10) }
                    FilledIconButton(onClick = { onCommand(NowPlaying.Command.PlayPause) }, modifier = Modifier.focusRing().size(44.dp).testTag("play_pause")) {
                        Icon(if (t.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (t.playing) "一時停止" else "再生")
                    }
                    if (t.canSeek) Btn(Icons.Rounded.Forward10, "10 秒進める") { onCommand(NowPlaying.Command.Forward10) }
                    if (t.canNext) Btn(Icons.Rounded.SkipNext, "次へ") { onCommand(NowPlaying.Command.Next) }
                }
            }
        }
    }
}

@Composable
private fun Art(art: Bitmap?, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Box(modifier.size(96.dp).clip(RoundedCornerShape(18.dp)).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
        val img = remember(art) { runCatching { art?.asImageBitmap() }.getOrNull() }
        if (img != null) Image(img, null, Modifier.size(96.dp), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.MusicNote, null, Modifier.size(40.dp), tint = c.onSecondaryContainer)
    }
}

@Composable
private fun Btn(icon: ImageVector, label: String, onClick: () -> Unit) = FilledTonalIconButton(onClick = onClick, modifier = Modifier.focusRing().size(40.dp)) { Icon(icon, label) }

private fun Modifier.onFocusEnter(f: () -> Unit) = onFocusChanged { if (it.hasFocus) f() }

/** Seen from across the room: a ring and a little growth on the button the remote is on. */
internal fun Modifier.focusRing(shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.CircleShape): Modifier = composed {
    var on by remember { mutableStateOf(false) }
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1.12f else 1f, label = "ring")
    onFocusChanged { on = it.isFocused || it.hasFocus }.graphicsLayer { scaleX = k; scaleY = k }
        .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent, shape)
}
