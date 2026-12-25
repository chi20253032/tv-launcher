package com.example.m3etvlauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.core.remote.OnScreen
import kotlinx.coroutines.delay

/** A message in the corner that leaves by itself. */
@Composable
fun NoteBubble(modifier: Modifier = Modifier) {
    val note by OnScreen.note.collectAsStateWithLifecycle()
    // Keeps the text while sliding out.
    var last by remember { mutableStateOf(note) }
    LaunchedEffect(note) { val n = note ?: return@LaunchedEffect; last = n; delay(7_000); OnScreen.note.compareAndSet(n, null) }
    AnimatedVisibility(note != null, modifier, enter = fadeIn() + slideInHorizontally { it }, exit = fadeOut() + slideOutHorizontally { it }) {
        val n = last ?: return@AnimatedVisibility
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 6.dp,
            modifier = Modifier.padding(24.dp).widthIn(max = 380.dp).testTag("note")) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(n.app, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                if (n.title.isNotBlank()) androidx.compose.material3.Text(n.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (n.text.isNotBlank()) androidx.compose.material3.Text(n.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A picture sent from a phone, over everything; back or OK closes it. */
@Composable
fun SentPicture() {
    val p by OnScreen.picture.collectAsStateWithLifecycle()
    val b = p ?: return
    val focus = remember { FocusRequester() }
    fun close() { OnScreen.picture.value = null }
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).clickable(onClickLabel = com.example.m3etvlauncher.core.tr("閉じる")) { close() }.focusable().testTag("sent_picture"), contentAlignment = Alignment.Center) {
        Image(b.asImageBitmap(), com.example.m3etvlauncher.core.tr("スマホから届いた写真"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
}
