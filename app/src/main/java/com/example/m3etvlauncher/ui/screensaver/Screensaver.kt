package com.example.m3etvlauncher.ui.screensaver

import androidx.compose.material3.toShape
import androidx.compose.foundation.layout.size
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
    // Around this day in earlier years, when asked for; they go first and stay in order.
    val memories: List<Any> = if (!prefs.ssMemories || !prefs.screensaverLocalPhotos) emptyList() else runCatching {
        val cols = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN)
        ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols, "${MediaStore.Images.Media.DATE_TAKEN} > 0", null, "${MediaStore.Images.Media.DATE_TAKEN} DESC")?.use { c ->
            buildList { while (c.moveToNext() && size < 60) if (isMemory(c.getLong(1), System.currentTimeMillis())) add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))) }
        }.orEmpty()
    }.getOrDefault(emptyList())
    val all: List<Any> = (local + prefs.screensaverUrls) - memories.toSet()
    memories + if (prefs.ssShuffle) all.shuffled() else all
}

/** Taken within three days of today's date in an earlier year. */
internal fun isMemory(taken: Long, now: Long): Boolean {
    val t = java.util.Calendar.getInstance().apply { timeInMillis = taken }; val n = java.util.Calendar.getInstance().apply { timeInMillis = now }
    if (t.get(java.util.Calendar.YEAR) >= n.get(java.util.Calendar.YEAR)) return false
    val d = kotlin.math.abs(t.get(java.util.Calendar.DAY_OF_YEAR) - n.get(java.util.Calendar.DAY_OF_YEAR))
    return minOf(d, 365 - d) <= 3
}

/** The clock in the chosen design. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SaverClock(style: com.example.m3etvlauncher.data.ClockStyle, now: Date) {
    val c = java.util.Calendar.getInstance().apply { time = now }; val hh = c.get(java.util.Calendar.HOUR_OF_DAY); val mm = c.get(java.util.Calendar.MINUTE)
    when (style) {
        com.example.m3etvlauncher.data.ClockStyle.Digital -> Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), color = Color.White, fontSize = 96.sp, style = MaterialTheme.typography.displayLarge)
        com.example.m3etvlauncher.data.ClockStyle.Big -> Text("%02d\n%02d".format(hh, mm), color = Color.White.copy(alpha = 0.92f), fontSize = 170.sp, lineHeight = 160.sp, style = MaterialTheme.typography.displayLargeEmphasized)
        com.example.m3etvlauncher.data.ClockStyle.Analog -> androidx.compose.foundation.Canvas(Modifier.size(240.dp)) {
            val r = size.minDimension / 2
            repeat(12) { i -> val a = Math.toRadians(i * 30.0); val o = androidx.compose.ui.geometry.Offset(center.x + (r * 0.92f * kotlin.math.sin(a)).toFloat(), center.y - (r * 0.92f * kotlin.math.cos(a)).toFloat()); drawCircle(Color.White, if (i % 3 == 0) 6.dp.toPx() else 3.dp.toPx(), o, alpha = 0.85f) }
            fun hand(turn: Float, len: Float, w: Float, col: Color) { val a = turn * 2 * Math.PI; drawLine(col, center, androidx.compose.ui.geometry.Offset(center.x + (r * len * kotlin.math.sin(a)).toFloat(), center.y - (r * len * kotlin.math.cos(a)).toFloat()), w, androidx.compose.ui.graphics.StrokeCap.Round) }
            hand((hh % 12 + mm / 60f) / 12f, 0.5f, 12.dp.toPx(), Color.White); hand(mm / 60f, 0.78f, 8.dp.toPx(), Color.White.copy(alpha = 0.85f)); hand(c.get(java.util.Calendar.SECOND) / 60f, 0.82f, 2.dp.toPx(), Color(0xFFFFB4AB))
        }
        com.example.m3etvlauncher.data.ClockStyle.Bubbles -> androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((-14).dp)) {
            val m = androidx.compose.material3.MaterialShapes.Companion
            listOf("%02d".format(hh) to Triple(m.Cookie9Sided, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer), "%02d".format(mm) to Triple(m.Clover4Leaf, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)).forEach { (t, x) ->
                Box(Modifier.size(150.dp).background(x.second.copy(alpha = 0.92f), x.first.toShape()), contentAlignment = Alignment.Center) { Text(t, color = x.third, fontSize = 64.sp, style = MaterialTheme.typography.displayMediumEmphasized) } }
        }
    }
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
            SaverClock(prefs.ssClockStyle, now)
            val w = weather
            Text(
                SimpleDateFormat(com.example.m3etvlauncher.core.tr("M月d日 (E)"), com.example.m3etvlauncher.core.Lang.locale).format(now) + (if (w != null) "   ${w.emoji} ${w.tempC.toInt()}° ${com.example.m3etvlauncher.core.tr(prefs.weatherCity)}" else ""),
                color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.headlineSmall,
            )
        }
    }
}
