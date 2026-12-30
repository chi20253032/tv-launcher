package com.example.m3etvlauncher.ui.components

import android.media.AudioManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.core.Actions
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Lang
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.SmartHome
import com.example.m3etvlauncher.core.Usage
import com.example.m3etvlauncher.core.remote.Pointer
import com.example.m3etvlauncher.core.tr
import com.example.m3etvlauncher.data.PanelItem
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.service.NotificationService
import com.example.m3etvlauncher.service.SleepTimerReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

/** The panel over whatever is playing. It lives in a window of the overlay service, so there is no activity behind it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SidePanelContent(onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val c = MaterialTheme.colorScheme
    val prefs by produceState<Prefs?>(null) { App.instance.prefs.prefs.collect { value = it } }
    val p = prefs ?: return
    val first = remember { FocusRequester() }
    var said by remember { mutableStateOf<String?>(null) }
    val list = (p.panelItems + PanelItem.entries.filter { it !in p.panelItems }).filter { it !in p.panelHidden && !(p.profile.kids && it in setOf(PanelItem.Notifications, PanelItem.Smart)) }
    Surface(Modifier.fillMaxSize().padding(16.dp).testTag("side_panel"), shape = RoundedCornerShape(32.dp), color = c.surfaceContainerLow, contentColor = c.onSurface) {
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item { FilledTonalButton(onClick = onClose, modifier = Modifier.focusRequester(first)) { Text("閉じる") } }
            said?.let { s -> item { Text(s, color = c.tertiary, style = MaterialTheme.typography.bodyMedium) } }
            list.forEach { k -> when (k) {
                PanelItem.Clock -> item(key = k.name) {
                    val now by produceState(Date()) { while (true) { value = Date(); delay(1_000) } }
                    Column { androidx.compose.material3.Text(SimpleDateFormat("H:mm", Lang.locale).format(now), style = MaterialTheme.typography.displayMediumEmphasized, color = c.primary)
                        androidx.compose.material3.Text(SimpleDateFormat(tr("M月d日 (E)"), Lang.locale).format(now), color = c.onSurfaceVariant) }
                }
                PanelItem.NowPlaying -> item(key = k.name) {
                    val t by NowPlaying.track.collectAsStateWithLifecycle()
                    t?.let { NowPlayingCard(it, Modifier.fillMaxWidth()) { cmd -> NowPlaying.send(cmd) } }
                }
                PanelItem.Volume -> item(key = k.name) { PanelVolume() }
                PanelItem.Sleep -> item(key = k.name) {
                    val ends by SleepTimerReceiver.endsAt.collectAsStateWithLifecycle()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (ends > System.currentTimeMillis()) "スリープタイマー: ${SimpleDateFormat("H:mm", Lang.locale).format(Date(ends))} に消えます" else "スリープタイマー", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf(0, 15, 30, 60, 90)) { m ->
                            FilledTonalButton(onClick = { SleepTimerReceiver.set(ctx, m) }) { Text(if (m == 0) "なし" else "$m 分") } } }
                    }
                }
                PanelItem.Apps -> item(key = k.name) {
                    val apps by produceState<List<Triple<String, String, ImageBitmap?>>>(emptyList()) { value = withContext(Dispatchers.IO) {
                        val pm = ctx.packageManager; val used = Usage.todayMinutes(ctx)
                        val mine = p.profile.favorites + used.entries.sortedByDescending { it.value }.map { it.key }
                        mine.distinct().filter { it != ctx.packageName && it !in p.profile.hidden && (!p.profile.kids || it in p.profile.allowed) && App.instance.apps.launchIntent(it) != null }.take(10).mapNotNull { pkg -> runCatching {
                            val i = pm.getApplicationInfo(pkg, 0); Triple(pkg, pm.getApplicationLabel(i).toString(), pm.getApplicationIcon(i).toBitmap(96, 96).asImageBitmap()) }.getOrNull() }
                    } }
                    if (apps.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("アプリの切り替え", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(apps, key = { it.first }) { (pkg, label, icon) ->
                            Column(Modifier.focusRing(RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).clickable { scope.launch { said = Actions.app(ctx, p, pkg); if (said == null) onClose() } }.padding(8.dp).size(72.dp, 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (icon != null) Image(icon, null, Modifier.size(52.dp))
                                androidx.compose.material3.Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } } }
                    }
                }
                PanelItem.Smart -> if (p.smartPinned.isNotEmpty()) item(key = k.name) {
                    LaunchedEffect(Unit) { SmartHome.refresh(ctx)?.let { said = it } }
                    val all by SmartHome.entities.collectAsStateWithLifecycle()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("スマートホーム", style = MaterialTheme.typography.titleSmall)
                        p.smartPinned.forEach { id -> val e = all.firstOrNull { it.id == id }
                            SettingRow(e?.name ?: id, e?.let { if (it.oneShot) "押すと実行" else if (it.on) "オン" else "オフ" } ?: "確認中…", trailing = null) { scope.launch { said = SmartHome.toggle(ctx, id) } } }
                    }
                }
                PanelItem.Notifications -> item(key = k.name) {
                    val n by NotificationService.items.collectAsStateWithLifecycle()
                    if (n.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("通知", style = MaterialTheme.typography.titleSmall)
                        n.take(6).forEach { x -> SettingRow(x.title.ifBlank { x.packageName }, x.text.take(120), trailing = null) { if (x.clearable) NotificationService.dismiss(x.key) } }
                    }
                }
            } }
        }
    }
    LaunchedEffect(Unit) { first.requestWhenReady() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PanelVolume() {
    val ctx = LocalContext.current; val am = remember { ctx.getSystemService(AudioManager::class.java) }; val s = AudioManager.STREAM_MUSIC
    var v by remember { mutableIntStateOf(am.getStreamVolume(s)) }
    val max = am.getStreamMaxVolume(s).coerceAtLeast(1)
    val shown by animateFloatAsState(v.toFloat() / max, label = "volume")
    fun step(d: Int) { am.adjustStreamVolume(s, d, 0); v = am.getStreamVolume(s) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("音量 $v", style = MaterialTheme.typography.titleSmall)
        LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { step(AudioManager.ADJUST_LOWER) }) { Text("下げる") }
            FilledTonalButton(onClick = { step(AudioManager.ADJUST_RAISE) }) { Text("上げる") }
            FilledTonalButton(onClick = { step(AudioManager.ADJUST_TOGGLE_MUTE) }) { Text("ミュート") }
        }
    }
}

/** Where a phone is pointing. */
@Composable
fun PointerDot() {
    val spot by Pointer.spot.collectAsStateWithLifecycle()
    val s = spot ?: return
    val r by animateFloatAsState(if (s.press) 0.7f else 1f, label = "press"); val c = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize().testTag("pointer")) {
        val o = Offset(s.x, s.y); val d = 14.dp.toPx() * r
        drawCircle(Color.Black.copy(alpha = 0.35f), d + 5.dp.toPx(), o); drawCircle(c, d, o); drawCircle(Color.White, d, o, style = Stroke(3.dp.toPx()))
    }
}
