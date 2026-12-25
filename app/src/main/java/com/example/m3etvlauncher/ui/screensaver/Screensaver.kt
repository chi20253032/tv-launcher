package com.example.m3etvlauncher.ui.screensaver

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

suspend fun loadScreensaverPhotos(ctx: Context, prefs: Prefs): List<Any> = withContext(Dispatchers.IO) {
    val local = if (!prefs.screensaverLocalPhotos) emptyList() else runCatching {
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID),
            null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { c ->
            buildList { while (c.moveToNext() && size < 200) add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))) }
        }.orEmpty()
    }.getOrDefault(emptyList())
    val all: List<Any> = local + prefs.screensaverUrls
    if (prefs.ssShuffle) all.shuffled() else all
}

/** Clock + photo slideshow, shared by the system screensaver (DreamService) and the in-app one. */
@Composable
fun ScreensaverContent() {
    val ctx = LocalContext.current
    val prefs by produceState(Prefs()) { value = App.instance.prefs.current() }
    val weather by App.instance.let { app -> produceState<com.example.m3etvlauncher.data.Weather?>(null, prefs.weatherLat) {
        if (prefs.ssWeather) value = runCatching { app.weather.current(prefs.weatherLat, prefs.weatherLon) }.getOrNull()
    } }
    val photos by produceState<List<Any>>(emptyList(), prefs) { value = loadScreensaverPhotos(ctx, prefs) }
    var index by remember { mutableIntStateOf(0) }
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    LaunchedEffect(photos, prefs.ssIntervalSec) {
        while (photos.isNotEmpty()) { delay(prefs.ssIntervalSec.coerceAtLeast(3) * 1000L); index = (index + 1) % photos.size }
    }
    // Burn-in protection: drift the clock a little every minute.
    val minute = (now.time / 60_000).toInt()
    val dx = if (prefs.ssShift) ((minute * 37) % 120 - 60).dp else 0.dp
    val dy = if (prefs.ssShift) ((minute * 53) % 60 - 30).dp else 0.dp
    val fade = if (prefs.calmMotion) 400 else 1500

    // Fades in gently instead of cutting in.
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, androidx.compose.animation.core.tween(if (prefs.calmMotion) 300 else 1200)) }
    Box(Modifier.fillMaxSize().background(Color.Black).graphicsLayer { alpha = enter.value }.testTag("screensaver")) {
        // No photos: a slowly changing backdrop generated from a cycle of colors.
        if (photos.isEmpty()) {
            val seeds = com.example.m3etvlauncher.ui.components.PRESET_COLORS.map { it.second }
            val colorIndex by produceState(0) { while (true) { delay(20_000); value = (value + 1) % seeds.size } }
            com.example.m3etvlauncher.ui.home.GeneratedBackdrop(null, com.example.m3etvlauncher.data.BackdropStyle.Mesh, motion = !prefs.calmMotion,
                surface = Color.Black, modifier = Modifier.fillMaxSize(), manual = seeds[colorIndex])
        }
        Crossfade(photos.getOrNull(index), animationSpec = tween(fade), label = "photo") { p ->
            if (p != null) AsyncImage(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (prefs.ssClock) Column(Modifier.align(Alignment.BottomStart).padding(64.dp).offset(dx, dy)) {
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), color = Color.White, fontSize = 96.sp,
                style = MaterialTheme.typography.displayLarge)
            val w = weather
            Text(
                SimpleDateFormat(com.example.m3etvlauncher.core.tr("M月d日 (E)"), com.example.m3etvlauncher.core.Lang.locale).format(now) + (if (w != null) "   ${w.emoji} ${w.tempC.toInt()}° ${com.example.m3etvlauncher.core.tr(prefs.weatherCity)}" else ""),
                color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.headlineSmall,
            )
        }
    }
}
