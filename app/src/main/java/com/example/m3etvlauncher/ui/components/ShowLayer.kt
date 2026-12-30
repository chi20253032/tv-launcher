package com.example.m3etvlauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.core.remote.OnScreen
import com.example.m3etvlauncher.core.remote.Show
import kotlinx.coroutines.delay

/** Photos and videos a phone sent, over the launcher. Back closes them. */
@Composable
fun ShowLayer() {
    val slides by Show.slides.collectAsStateWithLifecycle(); val video by Show.video.collectAsStateWithLifecycle()
    if (slides.isEmpty() && video == null) return
    val focus = remember { FocusRequester() }
    BackHandler { Show.stop() }
    val v = video
    if (v != null) Video(v, focus) else {
        var i by remember(slides) { mutableIntStateOf(0) }
        LaunchedEffect(slides, i) { delay(6_000); i = (i + 1) % slides.size }
        Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).onPreviewKeyEvent { e ->
            val k = e.nativeKeyEvent; if (k.keyCode != 21 && k.keyCode != 22) false else { if (k.action == 0) i = (i + (if (k.keyCode == 22) 1 else slides.size - 1)) % slides.size; true }
        }.focusable().testTag("slides"), contentAlignment = Alignment.Center) {
            Crossfade(slides.getOrNull(i), animationSpec = tween(900), label = "slide") { f -> if (f != null) AsyncImage(f, com.example.m3etvlauncher.core.tr("スマホから届いた写真"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
    }
    LaunchedEffect(v, slides) { focus.requestWhenReady() }
}

@Composable
private fun Video(f: java.io.File, focus: FocusRequester) {
    val ctx = LocalContext.current; var failed by remember(f) { mutableStateOf(false) }; var ratio by remember(f) { mutableStateOf(0f) }
    val player = remember(f) { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(f))); prepare(); playWhenReady = true } }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { if (v.height > 0) ratio = v.width * v.pixelWidthHeightRatio / v.height }
            override fun onPlayerError(e: PlaybackException) { failed = true }
            override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) Show.stop() }
        }
        player.addListener(l); onDispose { player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent; val d = when (k.keyCode) { 21, 89 -> -10_000L; 22, 90 -> 10_000L; else -> 0L }
        when { d != 0L -> { if (k.action == 0) player.seekTo((player.currentPosition + d).coerceAtLeast(0)); true }
            k.keyCode in setOf(23, 66, 85, 126, 127) -> { if (k.action == 0 && k.repeatCount == 0) { if (player.isPlaying) player.pause() else player.play() }; true }
            else -> false }
    }.focusable().testTag("sent_video"), contentAlignment = Alignment.Center) {
        androidx.compose.ui.viewinterop.AndroidView({ android.view.SurfaceView(it).also(player::setVideoSurfaceView) }, if (ratio > 0f) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize())
        if (failed) Text("この動画はテレビで再生できない形式です", color = Color.White, style = MaterialTheme.typography.titleLarge)
    }
}

/** A message from the family, large enough to read from the sofa. */
@Composable
fun BigMessage(focusable: Boolean, modifier: Modifier = Modifier) {
    val m by OnScreen.big.collectAsStateWithLifecycle(); val n = m ?: return
    val c = MaterialTheme.colorScheme; val focus = remember { FocusRequester() }
    LaunchedEffect(n) { delay(60_000); OnScreen.big.compareAndSet(n, null) }
    if (focusable) BackHandler { OnScreen.big.value = null }
    Box(modifier.padding(40.dp), contentAlignment = Alignment.TopCenter) {
        Surface(shape = RoundedCornerShape(40.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer, shadowElevation = 12.dp, modifier = Modifier.widthIn(max = 760.dp).testTag("big_message")) {
            Column(Modifier.padding(horizontal = 40.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.Text(n.app, style = MaterialTheme.typography.titleMedium)
                androidx.compose.material3.Text(n.text, style = MaterialTheme.typography.displaySmall)
                if (focusable) Button(onClick = { OnScreen.big.value = null }, modifier = Modifier.focusRequester(focus)) { Text("わかった") }
            }
        }
    }
    if (focusable) LaunchedEffect(n) { focus.requestWhenReady() }
}
