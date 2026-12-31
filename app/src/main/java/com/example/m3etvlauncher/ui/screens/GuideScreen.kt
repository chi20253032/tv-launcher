package com.example.m3etvlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Reminder
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.Guide
import com.example.m3etvlauncher.data.GuideChannel
import com.example.m3etvlauncher.data.GuideProgram
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.requestWhenReady
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val HOURS = 6
private const val HALF = 30 * 60_000L

private var toldAppsOnly = false

@Composable
fun GuideScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var check by remember { mutableStateOf(false) }
    val from = remember { System.currentTimeMillis().let { it - it % HALF } }
    val to = from + HOURS * 3_600_000L
    val channels by produceState<List<GuideChannel>?>(null) { value = runCatching { Guide.load(from, to) }.getOrDefault(emptyList()) }
    GuideGrid(channels, from, to, ui.prefs.reminders, onBack = { vm.back() },
        onWatch = { vm.go(Route.LiveTv(it.inputId, false, it.id)) },
        onRemind = { ch, p ->
            val r = Reminder(ch.id, ch.name, p.title, p.start)
            vm.updatePrefs { pr -> pr.copy(reminders = if (r in pr.reminders) pr.reminders - r else pr.reminders + r) }
        }, onCheck = { check = true })
    // Only apps' channels: say why at once instead of showing a guide that looks broken. Once is enough.
    androidx.compose.runtime.LaunchedEffect(channels) { if (!toldAppsOnly && channels?.isNotEmpty() == true && channels.orEmpty().none { it.onAir }) { toldAppsOnly = true; check = true } }
    if (check) com.example.m3etvlauncher.ui.settings.GuideDiagnosis(vm) { check = false }
}

/** Channels down, time across. Every row shares one horizontal position, so the times stay lined up. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GuideGrid(channels: List<GuideChannel>?, from: Long, to: Long, reminders: List<Reminder>, onBack: () -> Unit, onWatch: (GuideChannel) -> Unit, onRemind: (GuideChannel, GuideProgram) -> Unit, onCheck: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val narrow = LocalConfiguration.current.screenWidthDp < 720
    val nameW = if (narrow) 92.dp else 168.dp
    val perMin = if (narrow) 3.dp else 5.dp
    val clock = remember { SimpleDateFormat("H:mm", Locale.getDefault()) }
    val scroll = rememberScrollState()
    val first = remember { FocusRequester() }
    var chosen by remember { mutableStateOf<Pair<GuideChannel, GuideProgram>?>(null) }
    val now by produceState(System.currentTimeMillis()) { while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() } }
    fun w(a: Long, b: Long) = perMin * ((b - a) / 60_000f)
    Surface(color = c.surfaceContainerLowest, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(horizontal = if (narrow) 12.dp else 48.dp, vertical = if (narrow) 8.dp else 27.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledTonalIconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る") }
                Text("番組表", style = MaterialTheme.typography.headlineMedium)
                Text(clock.format(Date(now)), style = MaterialTheme.typography.titleLarge, color = c.primary)
                if (channels != null && channels.none { it.programs.isNotEmpty() }) androidx.compose.material3.FilledTonalButton(onClick = onCheck, modifier = Modifier.testTag("guide_check")) { Text("なぜ空？") }
            }
            when {
                channels == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
                channels.isEmpty() -> Text("番組情報が見つかりません。チューナーのあるテレビか、番組情報を出しているアプリが必要です（権限: ランチャー設定 → 権限をまとめて付与）",
                    Modifier.padding(24.dp).testTag("guide_empty"), color = c.onSurfaceVariant)
                else -> {
                    Row(Modifier.padding(top = 12.dp, bottom = 6.dp)) {
                        Spacer(Modifier.width(nameW))
                        Row(Modifier.horizontalScroll(scroll, enabled = false)) {
                            generateSequence(from) { it + HALF }.takeWhile { it < to }.forEach { t -> Text(clock.format(Date(t)), Modifier.width(w(t, t + HALF)), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant) }
                        }
                    }
                    LazyColumn(Modifier.testTag("guide"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(channels, key = { it.id }) { ch ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.width(nameW).padding(end = 8.dp)) {
                                    if (ch.number.isNotBlank()) Text(ch.number, style = MaterialTheme.typography.labelMedium, color = c.primary)
                                    Text(ch.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Row(Modifier.horizontalScroll(scroll)) {
                                    var asked = false
                                    Guide.cells(ch.programs, from, to).forEach { (p, a, b) ->
                                        // A channel without programmes can still be watched.
                                        if (p == null && ch.programs.isEmpty()) { val lead = ch === channels.first() && !asked; asked = true
                                            Cell(GuideProgram("番組情報なし（押すと見る）", "", a, b), false, false, clock, Modifier.width(w(a, b)).then(if (lead) Modifier.focusRequester(first) else Modifier)) { onWatch(ch) } }
                                        else if (p == null) Spacer(Modifier.width(w(a, b)).height(68.dp))
                                        else {
                                            val lead = ch === channels.first() && !asked; asked = true
                                            Cell(p, now in p.start until p.end, reminders.any { it.channelId == ch.id && it.start == p.start }, clock,
                                                Modifier.width(w(a, b)).then(if (lead) Modifier.focusRequester(first) else Modifier)) { chosen = ch to p }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    LaunchedEffect(Unit) { first.requestWhenReady() }
                }
            }
        }
    }
    chosen?.let { (ch, p) ->
        val set = reminders.any { it.channelId == ch.id && it.start == p.start }
        val future = p.start > now
        M3EDialog(onDismissRequest = { chosen = null }, title = { Text(p.title.ifBlank { "番組名なし" }) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${ch.name}  ${clock.format(Date(p.start))} - ${clock.format(Date(p.end))}", color = c.primary)
                if (p.text.isNotBlank()) androidx.compose.material3.Text(p.text, maxLines = 8, overflow = TextOverflow.Ellipsis)
            } },
            confirmButton = { TextButton(onClick = { chosen = null; onWatch(ch) }) { Text("このチャンネルを見る") } },
            dismissButton = { if (future) TextButton(onClick = { chosen = null; onRemind(ch, p) }) { Text(if (set) "お知らせをやめる" else "始まる前に知らせる") } else TextButton(onClick = { chosen = null }) { Text("閉じる") } })
    }
}

@Composable
private fun Cell(p: GuideProgram, on: Boolean, reminded: Boolean, clock: SimpleDateFormat, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(if (focused) 10.dp else 16.dp)
    Column(modifier.height(68.dp).padding(end = 4.dp).clip(shape).background(when { focused -> c.primaryContainer; on -> c.secondaryContainer; else -> c.surfaceContainer })
        .border(if (focused) 3.dp else 0.dp, if (focused) c.primary else androidx.compose.ui.graphics.Color.Transparent, shape)
        .clickable(source, null, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp)) {
        val fg = if (focused) c.onPrimaryContainer else if (on) c.onSecondaryContainer else c.onSurface
        Text(p.title.ifBlank { "番組名なし" }, color = fg, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (reminded) Icon(Icons.Rounded.Notifications, "お知らせあり", Modifier.size(16.dp), tint = fg)
            Text(clock.format(Date(p.start)), color = fg.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
