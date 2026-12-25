package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.ThemeShare
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteClient
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.RemoteServer
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.service.RemoteService
import com.example.m3etvlauncher.shizuku.ShizukuState
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.header
import com.example.m3etvlauncher.ui.phone.LocalPhoneUi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RemoteScreen(vm: LauncherViewModel) = if (LocalPhoneUi.current) PhoneRemote(vm) else TvRemote(vm)

/** On the TV: turn the remote on, allow phones, remove them. Phones can pair only while this screen is open. */
@Composable
private fun TvRemote(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val data by RemoteStore.data.collectAsStateWithLifecycle()
    val asking by RemoteServer.asking.collectAsStateWithLifecycle()
    val connected by RemoteServer.connected.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RemoteStore.get(ctx) }
    DisposableEffect(Unit) { RemoteServer.pairingOpen.value = true; onDispose { RemoteServer.pairingOpen.value = false; RemoteServer.asking.value?.answer?.complete(false) } }
    val on = data?.enabled == true
    SettingsPage("スマホリモコン", onBack = { vm.back() }, subtitle = if (on) "スマホの M3E Launcher で「設定 → スマホリモコン」を開くと、このテレビが出ます。新しいスマホは、この画面を開いている間だけつなげます" else "同じ Wi-Fi のスマホからテレビを操作できます") {
        item { SwitchRow("スマホからの操作を受け付ける", "通信は暗号化されます。許可したスマホだけが操作できます", checked = on, icon = Icons.Rounded.Phonelink) { v ->
            RemoteStore.update(ctx) { it.copy(enabled = v) }; RemoteService.sync(ctx)
        } }
        if (on && shizuku != ShizukuState.Ready) item { SettingRow("Shizuku が使えません", "ボタン操作には Shizuku が必要です。文字入力は M3E キーボードでも使えます", trailing = null) { vm.go(com.example.m3etvlauncher.core.Route.LauncherSettings) } }
        if (on) item { SwitchRow("スマホの通知を画面の隅に出す", "スマホ側で選んだアプリの通知だけが出ます", checked = data?.showNotes == true) { v -> RemoteStore.update(ctx) { it.copy(showNotes = v) } } }
        val phones = data?.phones.orEmpty()
        if (phones.isNotEmpty()) header("許可したスマホ")
        phones.forEach { p -> item(key = p.id) {
            var ask by remember { mutableStateOf(false) }
            SettingRow(p.name, if (p.id in connected) "接続中 ・ 押すと削除" else "押すと削除", Icons.Rounded.Smartphone, trailing = null) { ask = true }
            if (ask) M3EDialog(onDismissRequest = { ask = false }, title = { Text("${p.name} を削除しますか？") }, text = { Text("このスマホからは操作できなくなります。") },
                confirmButton = { TextButton(onClick = { ask = false; RemoteStore.update(ctx) { d -> d.copy(phones = d.phones.filter { it.id != p.id }) } }) { Text("削除") } },
                dismissButton = { TextButton(onClick = { ask = false }) { Text("やめる") } })
        } }
    }
    asking?.let { a ->
        M3EDialog(onDismissRequest = { a.answer.complete(false) }, title = { Text("「${a.name}」を許可しますか？") },
            text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("スマホに同じ番号が出ているときだけ許可してください。")
                Text(a.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp).testTag("pair_code"))
            } },
            confirmButton = { TextButton(onClick = { a.answer.complete(true) }) { Text("同じ番号なので許可") } },
            dismissButton = { TextButton(onClick = { a.answer.complete(false) }) { Text("許可しない") } })
    }
}

/** On the phone: pick a TV, then the remote itself. */
@Composable
private fun PhoneRemote(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { RemoteClient(ctx.applicationContext, scope) }
    DisposableEffect(client) { client.discover(); onDispose { client.close() } }
    LaunchedEffect(Unit) { RemoteStore.get(ctx) }
    val data by RemoteStore.data.collectAsStateWithLifecycle()
    val found by client.found.collectAsStateWithLifecycle()
    val code by client.code.collectAsStateWithLifecycle()
    val message by client.message.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<String?>(null) }
    val tvs = data?.tvs.orEmpty()
    val tv = tvs.firstOrNull { it.id == chosen } ?: tvs.singleOrNull().takeIf { chosen == null }
    if (tv == null || chosen == "") SettingsPage("スマホリモコン", onBack = { vm.back() }, subtitle = message ?: "テレビの M3E Launcher で「設定 → スマホリモコン」をオンにして、その画面を開いておいてください") {
        if (tvs.isNotEmpty()) header("登録したテレビ")
        tvs.forEach { t -> item(key = "t" + t.id) { SettingRow(t.name, if (found.any { it.id == t.id }) "見つかりました" else "見つかりません", Icons.Rounded.Tv, onLongClick = null) { chosen = t.id } } }
        header("見つかったテレビ")
        val fresh = found.filter { f -> tvs.none { it.id == f.id } }
        if (fresh.isEmpty()) item { Text("探しています…", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        fresh.forEach { f -> item(key = "f" + f.id) { SettingRow(f.name, "押すとつなぎます", Icons.Rounded.Tv) { client.pair(f) { chosen = it.id } } } }
        if (tvs.isNotEmpty()) item { SettingRow("登録したテレビをすべて消す", "もう一度つなぎ直すときに使います", trailing = null) { RemoteStore.update(ctx) { it.copy(tvs = emptyList()) }; client.close(); client.discover() } }
    } else {
        var track by remember { mutableStateOf<com.example.m3etvlauncher.core.NowPlaying.Track?>(null) }
        // Asks every few seconds while this screen is up; the picture only when the title changed.
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        LaunchedEffect(tv.id) { owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { while (true) { track = client.nowPlaying(tv, track); delay(3_000) } } }
        var notes by remember { mutableStateOf(false) }
        if (notes) { NoteApps(ui.all, tv) { notes = false }; return }
        Remote(tv, message, onBack = { vm.back() }, onList = { chosen = "" },
        onKey = { client.send(tv, Request("key", it.name)) }, onText = { client.send(tv, Request("text", it)) },
        onTheme = { client.send(tv, Request("theme", ThemeShare.export(ui.prefs))) },
        track = track, onMedia = { client.send(tv, Request("media", it.name)) }, onNotes = { notes = true })
    }
    code?.let { c ->
        M3EDialog(onDismissRequest = {}, title = { Text("番号を確認") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("テレビに同じ番号が出ていたら、テレビで「許可」を押してください。違うときは「許可しない」を選んでください。")
            Text(c.chunked(3).joinToString(" "), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp))
        } }, confirmButton = {})
    }
}

/** The remote itself. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Remote(tv: Peer, message: String?, onBack: () -> Unit, onList: () -> Unit, onKey: (RemoteKey) -> Unit, onText: (String) -> Unit, onTheme: () -> Unit,
    track: com.example.m3etvlauncher.core.NowPlaying.Track? = null, onMedia: (com.example.m3etvlauncher.core.NowPlaying.Command) -> Unit = {}, onNotes: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    var pad by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    SettingsPage(tv.name, onBack = onBack, subtitle = message) {
        track?.let { t -> item(key = "now") { com.example.m3etvlauncher.ui.components.NowPlayingCard(t, Modifier.fillMaxWidth(), onCommand = onMedia) } }
        item { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            var text by remember { mutableStateOf("") }
            fun send() { if (text.isNotEmpty()) { onText(text); text = "" } }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().testTag("remote_text"), label = { Text("テレビの入力欄に送る文字") }, shape = RoundedCornerShape(28.dp),
                trailingIcon = { IconButton(onClick = { send() }) { Icon(Icons.AutoMirrored.Rounded.Send, "送る") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(Icons.AutoMirrored.Rounded.Backspace, "1 文字消す", repeat = true) { onKey(RemoteKey.Delete) }
                Key(Icons.AutoMirrored.Rounded.KeyboardReturn, "確定") { onKey(RemoteKey.Enter) }
                Key(Icons.Rounded.PowerSettingsNew, "画面オフ") { onKey(RemoteKey.Sleep) }
                Key(Icons.Rounded.Tv, "画面オン") { onKey(RemoteKey.Wake) }
            }
            TextButton(onClick = { pad = !pad }, modifier = Modifier.testTag("pad_switch")) { Text(if (pad) "方向ボタンにする" else "タッチパッドにする") }
            if (pad) TouchPad(onKey)
            else Box(Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f).clip(MaterialShapes.Cookie12Sided.toShape()).background(c.surfaceContainerHigh)) {
                val m = 74.dp
                Key(Icons.Rounded.KeyboardArrowUp, "上", Modifier.align(Alignment.TopCenter).padding(top = 10.dp), m, Color.Transparent, repeat = true) { onKey(RemoteKey.Up) }
                Key(Icons.Rounded.KeyboardArrowDown, "下", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), m, Color.Transparent, repeat = true) { onKey(RemoteKey.Down) }
                Key(Icons.Rounded.KeyboardArrowLeft, "左", Modifier.align(Alignment.CenterStart).padding(start = 10.dp), m, Color.Transparent, repeat = true) { onKey(RemoteKey.Left) }
                Key(Icons.Rounded.KeyboardArrowRight, "右", Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), m, Color.Transparent, repeat = true) { onKey(RemoteKey.Right) }
                Key(null, "決定", Modifier.align(Alignment.Center), 92.dp, c.primary, MaterialShapes.Cookie9Sided.toShape()) { onKey(RemoteKey.Ok) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(Icons.AutoMirrored.Rounded.ArrowBack, "テレビで戻る") { onKey(RemoteKey.Back) }
                Key(Icons.Rounded.Home, "ホーム") { onKey(RemoteKey.Home) }
                Key(Icons.Rounded.Menu, "メニュー") { onKey(RemoteKey.Menu) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(Icons.AutoMirrored.Rounded.VolumeDown, "音量を下げる", repeat = true) { onKey(RemoteKey.VolumeDown) }
                Key(Icons.AutoMirrored.Rounded.VolumeOff, "ミュート") { onKey(RemoteKey.Mute) }
                Key(Icons.AutoMirrored.Rounded.VolumeUp, "音量を上げる", repeat = true) { onKey(RemoteKey.VolumeUp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(Icons.Rounded.FastRewind, "巻き戻し") { onKey(RemoteKey.Rewind) }
                Key(Icons.Rounded.PlayArrow, "再生・一時停止") { onKey(RemoteKey.PlayPause) }
                Key(Icons.Rounded.FastForward, "早送り") { onKey(RemoteKey.Forward) }
            }
        } }
        item { SettingRow("このスマホのテーマをテレビに送る", "色・背景・内蔵アイコンをテレビにも使います", trailing = null) { onTheme() } }
        item { SettingRow("スマホの通知をテレビに出す", "選んだアプリの通知だけを送ります") { onNotes() } }
        item { SettingRow("別のテレビ", "登録したテレビの一覧") { onList() } }
    }
}

@Composable
private fun Key(icon: ImageVector?, label: String, modifier: Modifier = Modifier, size: Dp = 60.dp, color: Color = MaterialTheme.colorScheme.secondaryContainer, shape: Shape = CircleShape, repeat: Boolean = false, onPress: () -> Unit) {
    val press by rememberUpdatedState(onPress)
    val haptic = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box(
        modifier.size(size).clip(if (down) RoundedCornerShape(size / 4) else shape).background(if (down) c.tertiaryContainer else color)
            .semantics { contentDescription = com.example.m3etvlauncher.core.tr(label); onClick { press(); true } }
            .pointerInput(repeat) { coroutineScope {
                val outer = this
                detectTapGestures(onPress = {
                    down = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); press()
                    val job = if (repeat) outer.launch { delay(450); while (true) { press(); delay(140) } } else null
                    try { tryAwaitRelease() } finally { job?.cancel(); down = false }
                })
            } },
        contentAlignment = Alignment.Center,
    ) {
        val on = if (color == c.primary && !down) c.onPrimary else c.onSurface
        if (icon != null) Icon(icon, null, Modifier.size(size * 0.45f), tint = on) else Text(label, color = on, style = MaterialTheme.typography.titleLarge)
    }
}

/** Which apps' notifications go to the TV. None until picked. */
@Composable
private fun NoteApps(apps: List<com.example.m3etvlauncher.data.AppEntry>, tv: Peer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val data by RemoteStore.data.collectAsStateWithLifecycle()
    val connected by com.example.m3etvlauncher.service.NotificationService.connected.collectAsStateWithLifecycle()
    val on = data?.noteApps.orEmpty()
    androidx.activity.compose.BackHandler { onBack() }
    SettingsPage("テレビに出す通知", onBack = onBack, subtitle = if (connected) "選んだアプリの通知の文がテレビに出ます。テレビ側でも「スマホの通知を画面の隅に出す」をオンにしてください" else "通知の読み取りの許可が必要です") {
        if (!connected) item { SettingRow("通知の読み取りを許可する") { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
        apps.sortedBy { if (it.packageName in on) 0 else 1 }.forEach { a -> item(key = a.packageName) {
            SwitchRow(a.label, checked = a.packageName in on) { v -> RemoteStore.update(ctx) { d -> d.copy(noteTv = tv.id, noteApps = if (v) d.noteApps + a.packageName else d.noteApps - a.packageName) } }
        } }
    }
}

/** Slide to move, tap for OK. Each step of the finger is one press of an arrow. */
@Composable
internal fun TouchPad(onKey: (RemoteKey) -> Unit) {
    val send by rememberUpdatedState(onKey)
    val haptic = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(32.dp)).background(c.surfaceContainerHigh).testTag("touch_pad")
        .semantics { contentDescription = com.example.m3etvlauncher.core.tr("タッチパッド") }
        .pointerInput(Unit) { detectTapGestures { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(RemoteKey.Ok) } }
        .pointerInput(Unit) {
            val step = 44.dp.toPx(); var x = 0f; var y = 0f
            detectDragGestures(onDragStart = { x = 0f; y = 0f }) { ch, d ->
                ch.consume(); x += d.x; y += d.y
                fun go(k: RemoteKey) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(k) }
                // The stronger direction wins, and the other starts over, so a slanted slide goes straight.
                while (kotlin.math.abs(x) >= step || kotlin.math.abs(y) >= step) {
                    if (kotlin.math.abs(x) >= kotlin.math.abs(y)) { go(if (x > 0) RemoteKey.Right else RemoteKey.Left); x -= step * kotlin.math.sign(x); y = 0f }
                    else { go(if (y > 0) RemoteKey.Down else RemoteKey.Up); y -= step * kotlin.math.sign(y); x = 0f }
                }
            }
        }, contentAlignment = Alignment.Center) { Text("すべらせて移動 ・ 軽く押して決定", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
}
