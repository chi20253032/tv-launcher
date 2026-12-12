package com.example.m3etvlauncher.service

import android.content.ContentUris
import android.provider.MediaStore
import android.service.dreams.DreamService
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Our own screensaver: big clock + photo slideshow (local photos and/or URLs). */
class LauncherDream : DreamService() {
    private val owners = ComposeOwners()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        owners.create(); owners.resume()
        val cv = ComposeView(this)
        owners.attach(cv)
        window.decorView.let(owners::attach)
        cv.setContent { LauncherTheme(ThemeSeed.Dynamic) { DreamContent() } }
        setContentView(cv)
    }

    override fun onDetachedFromWindow() {
        owners.destroy()
        super.onDetachedFromWindow()
    }

    private suspend fun loadPhotos(): List<Any> = withContext(Dispatchers.IO) {
        val prefs = App.instance.prefs.current()
        val local = if (!prefs.screensaverLocalPhotos) emptyList() else runCatching {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID),
                null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                buildList { while (c.moveToNext() && size < 200) add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))) }
            }.orEmpty()
        }.getOrDefault(emptyList())
        (local + prefs.screensaverUrls).shuffled()
    }

    @androidx.compose.runtime.Composable
    private fun DreamContent() {
        val photos by produceState<List<Any>>(emptyList()) { value = loadPhotos() }
        var index by remember { mutableIntStateOf(0) }
        val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
        LaunchedEffect(photos) { while (photos.isNotEmpty()) { delay(10_000); index = (index + 1) % photos.size } }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Crossfade(photos.getOrNull(index), animationSpec = tween(1500), label = "photo") { p ->
                if (p != null) AsyncImage(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(64.dp)) {
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), color = Color.White, fontSize = 96.sp,
                    style = MaterialTheme.typography.displayLarge)
                Text(SimpleDateFormat("M月d日 (E)", Locale.JAPAN).format(now), color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}
