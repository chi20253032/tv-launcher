package com.example.m3etvlauncher.ui.companion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.AppLanguage
import com.example.m3etvlauncher.core.PhoneHome
import com.example.m3etvlauncher.core.Usage
import com.example.m3etvlauncher.core.remote.Named
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.core.remote.UsageReport
import com.example.m3etvlauncher.service.CompanionService
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.Icon
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.NowPlayingCard
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.Text
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String, val icon: ImageVector) { Remote("リモコン", Icons.Rounded.SettingsRemote), Apps("アプリ", Icons.Rounded.Apps), Send("送る", Icons.AutoMirrored.Rounded.Send), Guide("番組表", Icons.Rounded.CalendarViewDay), Family("家族", Icons.Rounded.FamilyRestroom), More("その他", Icons.Rounded.MoreHoriz) }

/** The whole app on a phone or tablet: the TV's other half. */
@Composable
fun Companion(m: CompanionModel, open: PairLink?, onOpened: () -> Unit) {
    val tvs by m.tvs.collectAsStateWithLifecycle(); val home by m.home.collectAsStateWithLifecycle(); val ctx = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }; var notes by rememberSaveable { mutableStateOf(false) }
    // A link from another app or page only asks: nobody else may decide which TV this phone trusts.
    open?.let { l -> ConfirmDialog("「${l.name}」とつなぎますか？", "今テレビに出ている QR コードを読み取ったときだけ「つなぐ」を押してください。", "つなぐ", onConfirm = { m.pair(l) }, onDismiss = onOpened) }
    val code by m.client.code.collectAsStateWithLifecycle()
    code?.let { c -> M3EDialog(onDismissRequest = {}, title = { Text("番号を確認") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text("テレビに同じ番号が出ていたら、テレビで「許可」を押してください。違うときは「許可しない」を選んでください。")
        Text(c.chunked(3).joinToString(" "), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp)) } }, confirmButton = {}) }
    LaunchedEffect(tvs.size) { if (tvs.isNotEmpty()) adding = false }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxSize()) { when {
        notes -> NoteApps(m) { notes = false }
        adding || tvs.isEmpty() -> PairScreen(m, tvs.isNotEmpty()) { adding = false }
        else -> Panes(m, onAdd = { adding = true }, onNotes = { notes = true })
    } }
    HomeNews(home) { m.home.value = PhoneHome.State.Released; ctx.getSharedPreferences("companion", 0).edit().putBoolean("home_told", true).apply() }
}

/** Once after the update: what became of the home screen. */
@Composable
private fun HomeNews(home: PhoneHome.State?, onDone: () -> Unit) {
    val ctx = LocalContext.current; val sp = remember { ctx.getSharedPreferences("companion", 0) }
    var hidden by remember { mutableStateOf(sp.getBoolean("home_told", false) || !PhoneHome.backupFile(ctx).exists()) }
    if (hidden || home == null || home == PhoneHome.State.Tv) return
    fun close() { hidden = true; onDone() }
    M3EDialog(onDismissRequest = { close() }, title = { Text(if (home == PhoneHome.State.Stuck) "別のホームアプリが必要です" else "スマホのホームは終了しました") },
        text = { Text(if (home == PhoneHome.State.Stuck) "このスマホにはほかのホームアプリが見つからないため、M3E Launcher がまだホームに登録されています。ほかのホームアプリを入れるか有効にすると、自動で切り替わります。"
            else "8.0 から、スマホやタブレットでは「テレビと連携するアプリ」になりました。ホーム画面は前に使っていたものに戻っています。前の配置は「その他」から書き出せます。") },
        confirmButton = { TextButton(onClick = { if (home == PhoneHome.State.Stuck) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }; close() }) { Text(if (home == PhoneHome.State.Stuck) "ホームの設定を開く" else "わかった") } })
}

// ---- pairing ----

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PairScreen(m: CompanionModel, canLeave: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current; val found by m.client.found.collectAsStateWithLifecycle(); val tvs by m.tvs.collectAsStateWithLifecycle(); val said by m.message.collectAsStateWithLifecycle(); val c = MaterialTheme.colorScheme
    var scan by rememberSaveable { mutableStateOf(false) }; var asTv by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) scan = true else m.message.value = "カメラを使えないときは、下の一覧からテレビを選んでください" }
    BackHandler(canLeave || scan) { if (scan) scan = false else onBack() }
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding().testTag("pair"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("テレビとつなぐ", style = MaterialTheme.typography.displaySmallEmphasized) }
        item { Text("テレビの M3E Launcher で「設定 → スマホリモコン」を開いて、受け付けをオンにしてください。QR コードが出ます。", color = c.onSurfaceVariant) }
        said?.let { item { Text(it, color = c.tertiary, style = MaterialTheme.typography.titleSmall) } }
        item { if (scan) Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(36.dp)).background(c.surfaceContainerHigh)) {
            QrScanner(Modifier.fillMaxSize(), onFail = { scan = false; m.message.value = "カメラを開けませんでした。下の一覧からテレビを選んでください" }) { t -> PairLink.parse(t)?.let { scan = false; m.pair(it) } }
        } else Button(onClick = { if (ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scan = true else camera.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth().height(64.dp).testTag("scan")) { Text("QR コードを読み取る", style = MaterialTheme.typography.titleMedium) } }
        header("近くのテレビ")
        val fresh = found.filter { f -> tvs.none { it.id == f.id } }
        if (fresh.isEmpty()) item { Row(verticalAlignment = Alignment.CenterVertically) { LoadingIndicator(Modifier.size(48.dp)); Text("探しています…", Modifier.padding(start = 12.dp), color = c.onSurfaceVariant) } }
        fresh.forEach { f -> item(key = f.id) { SettingRow(f.name, "押して、テレビと番号を見くらべます", Icons.Rounded.Tv) { m.client.pair(f) { p -> m.choose(p) } } } }
        if (canLeave) item { TextButton(onClick = onBack) { Text("戻る") } }
        else item { TextButton(onClick = { asTv = true }) { Text("この端末がテレビのとき") } }
    }
    if (asTv) UseAsTv(scope) { asTv = false }
}

@Composable
private fun UseAsTv(scope: kotlinx.coroutines.CoroutineScope, onDismiss: () -> Unit) { val ctx = LocalContext.current
    ConfirmDialog("この端末をテレビとして使う", "テレビにつなぐ箱などで、テレビと判別されなかったときに使います。テレビ用のホーム画面になります。スマホやタブレットでは押さないでください。", "テレビとして使う",
        onConfirm = { scope.launch { PhoneHome.useAsTv(ctx.applicationContext, true); ctx.startActivity(Intent(ctx, com.example.m3etvlauncher.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) } }, onDismiss = onDismiss) }

// ---- main screen ----

@Composable
private fun Panes(m: CompanionModel, onAdd: () -> Unit, onNotes: () -> Unit) {
    val info by m.info.collectAsStateWithLifecycle(); val layout by m.layout.collectAsStateWithLifecycle(); val link by m.link.collectAsStateWithLifecycle(); val tv by m.tv.collectAsStateWithLifecycle()
    val track by m.track.collectAsStateWithLifecycle(); val said by m.message.collectAsStateWithLifecycle(); val sending by m.sending.collectAsStateWithLifecycle(); val old by m.old.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Remote) }; val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(layout.keepOn) { view.keepScreenOn = layout.keepOn; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(said) { if (said != null) { delay(5_000); m.message.value = null } }
    BackHandler(tab != Tab.Remote) { tab = Tab.Remote }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { m.send(Request("voice", it)) } }
    val act = remember(m) { RemoteActions(m::send, m::move, m::type, m::edit, voice = { runCatching { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }.onFailure { m.message.value = "このスマホには音声入力のアプリがありません" } }, frame = m::frame) }
    @Composable fun Remote(mod: Modifier) = Column(mod.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        track?.let { t -> NowPlayingCard(t, Modifier.fillMaxWidth()) { m.send(Request("media", it.name)) } }
        info?.ask?.let { a -> AskCard(m, a.profile, a.minutes) }
        RemotePane(info, layout, act)
    }
    @Composable fun Other(t: Tab, mod: Modifier) = Box(mod.imePadding()) { when (t) {
        Tab.Remote -> Remote(Modifier.fillMaxSize()); Tab.Apps -> AppsPane(m, info); Tab.Send -> SendPane(m); Tab.Guide -> GuidePane(m); Tab.Family -> FamilyPane(m, info); Tab.More -> MorePane(m, info, onAdd, onNotes)
    } }
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize()) {
            Head(tv, info, link, old, said, sending, onFix = { why -> when (why) { Trouble.NoWifi -> runCatching { view.context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) }; Trouble.Removed -> { tv?.let(m::forget); onAdd() }; Trouble.Away -> m.retry() } }, onTv = { tab = Tab.More })
            if (wide) Row(Modifier.weight(1f).testTag("wide")) {
                Remote(Modifier.width(400.dp).fillMaxHeight().imePadding())
                NavigationRail(containerColor = androidx.compose.ui.graphics.Color.Transparent) { Tab.entries.filter { it != Tab.Remote }.forEach { t -> val on = (if (tab == Tab.Remote) Tab.Apps else tab) == t
                    NavigationRailItem(on, { tab = t }, { Icon(t.icon, null) }, Modifier.testTag("tab_${t.name}"), label = { Text(t.label) }) } }
                Other(if (tab == Tab.Remote) Tab.Apps else tab, Modifier.weight(1f).fillMaxHeight())
            } else {
                Other(tab, Modifier.weight(1f).fillMaxWidth())
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) { Tab.entries.forEach { t -> NavigationBarItem(tab == t, { tab = t }, { Icon(t.icon, null) }, Modifier.testTag("tab_${t.name}"), label = { Text(t.label, maxLines = 1) }) } }
            }
        }
    }
}

/** Which TV, what is on it, and, when it can't be reached, why and what helps. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Head(tv: Peer?, info: TvInfo?, link: LinkState, old: Boolean, said: String?, sending: Float?, onFix: (Trouble) -> Unit, onTv: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onTv).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(tv?.name.orEmpty(), style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(when { link is LinkState.Trying -> "つないでいます…"; link is LinkState.Off -> "つながっていません"; !info?.appName.isNullOrBlank() -> "表示中: ${info?.appName}"; else -> "つながっています" }, color = if (link == LinkState.On) c.primary else c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            if (link is LinkState.Trying) LoadingIndicator(Modifier.size(40.dp))
        }
        (link as? LinkState.Off)?.let { o -> Surface(shape = RoundedCornerShape(24.dp), color = c.errorContainer, contentColor = c.onErrorContainer, modifier = Modifier.fillMaxWidth().testTag("trouble")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(o.why.text); Button(onClick = { onFix(o.why) }) { Text(o.why.fix) } } } }
        if (old) Text("テレビ側が 8.0 より前のため、使える機能はボタンと文字入力などに限られます。テレビの M3E Launcher を更新してください", color = c.tertiary, style = MaterialTheme.typography.bodySmall)
        if (link == LinkState.On && info != null && !info.shizuku) Text("テレビで Shizuku が動いていないため、ボタン操作ができません。テレビで Shizuku を開始してください", color = c.error, style = MaterialTheme.typography.bodySmall)
        AnimatedVisibility(said != null) { Text(said.orEmpty(), color = c.tertiary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("said")) }
        sending?.let { p -> LinearWavyProgressIndicator({ p }, Modifier.fillMaxWidth()) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AskCard(m: CompanionModel, who: String, minutes: Int) { val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, modifier = Modifier.fillMaxWidth().testTag("ask")) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("$who さんが「あと $minutes 分」とお願いしています", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { m.send(Request("grant", "$minutes")) }) { Text("$minutes 分のばす") }; FilledTonalButton(onClick = { m.send(Request("grant", "15")) }) { Text("15 分だけ") }; TextButton(onClick = { m.send(Request("grant", "0")) }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = c.onTertiaryContainer)) { Text("今日はおしまい") } }
    } } }

@Composable
private fun AppsPane(m: CompanionModel, info: TvInfo?) {
    val apps by m.apps.collectAsStateWithLifecycle(); val icons by m.icons.collectAsStateWithLifecycle(); val layout by m.layout.collectAsStateWithLifecycle(); var q by remember { mutableStateOf("") }; val c = MaterialTheme.colorScheme
    @Composable fun One(a: Named) { LaunchedEffect(a.id) { m.icon(a.id) }; val b = icons[a.id]; val img = remember(b) { b?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(if (a.id == info?.app) c.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent).clickable { m.launchApp(a) }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (img != null) Image(img, null, Modifier.size(56.dp)) else Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(c.surfaceContainerHigh))
            androidx.compose.material3.Text(a.name, color = if (a.id == info?.app) c.onSecondaryContainer else c.onSurface, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) } }
    LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize().testTag("apps"), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("テレビのアプリを探す") }, singleLine = true, shape = RoundedCornerShape(28.dp)) }
        if (apps.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("テレビにつながると、アプリの一覧が出ます", color = c.onSurfaceVariant) }
        val recent = if (q.isBlank()) layout.recent.mapNotNull { r -> apps.firstOrNull { it.id == r } } else emptyList()
        if (recent.isNotEmpty()) { item(span = { GridItemSpan(maxLineSpan) }) { Text("最近ここから開いたアプリ", style = MaterialTheme.typography.titleSmall, color = c.primary) }; items(recent, key = { "r" + it.id }) { One(it) }; item(span = { GridItemSpan(maxLineSpan) }) { Text("すべて", style = MaterialTheme.typography.titleSmall, color = c.primary) } }
        items(apps.filter { q.isBlank() || q.trim().lowercase() in it.name.lowercase() }, key = { it.id }) { One(it) }
    }
}

@Composable
private fun PaneList(tag: String, content: LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize().testTag(tag), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun SendPane(m: CompanionModel) {
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { m.upload(it, "slide") }
    val video = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { m.upload(listOf(it), "video") } }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { m.upload(it, "file") }
    val apk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { m.upload(listOf(it), "apk") } }
    PaneList("send") {
        header("テレビへ")
        item { SettingRow("写真をスライドショーで見る", "30 枚まで選べます") { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
        item { SettingRow("動画をテレビで再生", "送り終わってから再生します") { video.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) } }
        item { SettingRow("ファイルを送る", "テレビの「ダウンロード」の中の M3E に入ります") { files.launch(arrayOf("*/*")) } }
        item { SettingRow("アプリ（APK）を送る", "テレビの画面で確認してからインストールします") { apk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) } }
        item { SettingRow("このスマホのテーマをテレビに送る", "前に M3E Launcher で作った色や背景をテレビに使います") { m.launch { m.send(Request("theme", com.example.m3etvlauncher.core.ThemeShare.export(App.instance.prefs.current()))) } } }
        item { SettingRow("リンクを開く", "ブラウザなどの「共有」から「テレビで開く」を選んでください", trailing = null) {} }
        header("テレビから")
        item { SettingRow("テレビの画面を写真に保存", "コピー防止のかかった動画は黒く写ります") { m.screenshot() } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuidePane(m: CompanionModel) {
    val g by m.guide.collectAsStateWithLifecycle(); val link by m.link.collectAsStateWithLifecycle(); val f = remember { SimpleDateFormat("H:mm", Locale.getDefault()) }
    LaunchedEffect(link) { if (link == LinkState.On) m.loadGuide() }
    PaneList("guide") {
        item { FilledTonalButton(onClick = { m.loadGuide() }) { Text("更新") } }
        val list = g
        if (list == null) item { LoadingIndicator(Modifier.size(56.dp)) }
        else if (list.isEmpty()) item { Text("テレビに番組の情報がありません。理由は、テレビの番組表で「なぜ空？」を押すと分かります", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else list.forEach { ch -> item(key = ch.id) { SettingRow("${ch.number} ${ch.name}".trim(), listOfNotNull(if (ch.on.isBlank()) null else "${ch.on}（${f.format(Date(ch.until))} まで）", if (ch.next.isBlank()) null else "次 ${f.format(Date(ch.nextAt))} ${ch.next}").joinToString("\n").ifBlank { "番組情報なし" }, Icons.Rounded.Tv, trailing = null) { m.send(Request("tune", ch.id.toString())) } } }
    }
}

@Composable
private fun FamilyPane(m: CompanionModel, info: TvInfo?) {
    var text by remember { mutableStateOf("") }; var report by remember { mutableStateOf<UsageReport?>(null) }; val c = MaterialTheme.colorScheme; val scope = rememberCoroutineScope()
    fun say(t: String) = m.send(Request("message", t))
    PaneList("family") {
        header("テレビに大きく出す")
        item { SettingRow("ごはんだよ", trailing = null) { say("ごはんだよ") } }
        item { SettingRow("お風呂わいたよ", trailing = null) { say("お風呂わいたよ") } }
        item { SettingRow("もう寝る時間だよ", trailing = null) { say("もう寝る時間だよ") } }
        item { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("自由に書く") }, shape = RoundedCornerShape(28.dp), trailingIcon = { androidx.compose.material3.IconButton(onClick = { if (text.isNotBlank()) { say(text); text = "" } }) { Icon(Icons.AutoMirrored.Rounded.Send, "送る") } }) }
        header("子どもの利用時間")
        if (info?.parent != true) item { Text("テレビの「設定 → スマホリモコン」でこのスマホを選び、「保護者のスマホにする」をオンにすると使えます", Modifier.padding(horizontal = 20.dp), color = c.onSurfaceVariant) }
        else {
            info.ask?.let { a -> item { AskCard(m, a.profile, a.minutes) } }
            val k = info.kids
            item { Text(if (k == null) "今はキッズプロフィールではありません" else "${k.profile}: 今日 ${k.used} 分" + if (k.limit > 0) "（上限 ${k.limit} 分）" else "（上限なし）", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium) }
            if (k != null) item { Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15, 30, 60).forEach { n -> FilledTonalButton(onClick = { m.send(Request("grant", "$n")) }) { Text("＋$n 分") } } } }
            item { SettingRow("テレビの利用レポート", "今日のアプリ別と、この 1 週間") { scope.launch { report = m.usage() } } }
            report?.let { r ->
                if (r.today.isEmpty()) item { Text("今日の記録がまだないか、テレビで使用状況の許可がありません", Modifier.padding(horizontal = 20.dp), color = c.onSurfaceVariant) }
                r.today.forEachIndexed { i, x -> item(key = "u$i") { SettingRow(x.name, Usage.format(x.minutes), trailing = null) {} } }
                item { Text("この 1 週間: " + r.week.joinToString("、") { "${it.name} ${Usage.format(it.minutes)}" }, Modifier.padding(horizontal = 20.dp)) }
            }
        }
    }
}

@Composable
private fun MorePane(m: CompanionModel, info: TvInfo?, onAdd: () -> Unit, onNotes: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val tvs by m.tvs.collectAsStateWithLifecycle(); val tv by m.tv.collectAsStateWithLifecycle(); val found by m.client.found.collectAsStateWithLifecycle(); val layout by m.layout.collectAsStateWithLifecycle(); val home by m.home.collectAsStateWithLifecycle(); val upd by m.updates.release.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf<Peer?>(null) }; var copy by remember { mutableStateOf<Pair<Peer, Peer>?>(null) }; var pickTo by remember { mutableStateOf<Peer?>(null) }; var forget by remember { mutableStateOf<Peer?>(null) }; var lang by remember { mutableStateOf(false) }; var asTv by remember { mutableStateOf(false) }; var sleep by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u: Uri? -> u?.let { m.message.value = if (runCatching { ctx.contentResolver.openOutputStream(it)!!.use { o -> PhoneHome.backupFile(ctx).inputStream().use { i -> i.copyTo(o) } } }.isSuccess) "書き出しました" else "書き出せませんでした" } }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { m.edit { it.copy(notification = true) }; CompanionService.sync(ctx) } else m.message.value = "通知の許可がないと、通知欄のリモコンは出せません" }
    PaneList("more") {
        upd?.let { r -> item { SettingRow("新しいバージョン ${r.version} があります", "開いてダウンロード") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) } } } }
        header("テレビ")
        tvs.forEach { t -> item(key = t.id) { SettingRow(t.name, (if (t.id == tv?.id) "操作中" else "押すとこのテレビに切り替え") + if (found.any { it.id == t.id }) " ・ 見つかりました" else "", Icons.Rounded.Tv, trailing = { TextButton(onClick = { menu = t }) { Text("…") } }) { m.choose(t) } } }
        item { SettingRow("テレビを追加", icon = Icons.Rounded.Add) { onAdd() } }
        if (tvs.size > 1) item { SettingRow("すべてのテレビの画面を消す", trailing = null) { m.everyTv(Request("key", RemoteKey.Sleep.name), "すべてのテレビの画面を消しました") } }
        item { SettingRow("スリープタイマー", "時間がたったらテレビの画面を消します") { sleep = true } }
        val macros = info?.macros.orEmpty()
        if (macros.isNotEmpty()) { header("マクロ"); macros.forEach { x -> item(key = "m" + x.id) { SettingRow(x.name.ifBlank { "名前なし" }, "押すとテレビで実行", trailing = null) { m.send(Request("action", "Macro ${x.id}")) } } } }
        header("使い方")
        item { SwitchRow("通知欄とロック画面にリモコンを出す", "家にいる間、テレビとつながったままにします。子どもからのお願いもここに届きます", layout.notification) { v ->
            if (v && android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else { m.edit { it.copy(notification = v) }; CompanionService.sync(ctx) } } }
        item { SwitchRow("テレビの入力欄が開いたらキーボードを出す", "テレビで M3E キーボードを使っているときに働きます", layout.autoType) { v -> m.edit { it.copy(autoType = v) } } }
        item { SwitchRow("画面をつけたままにする", "タブレットを置きっぱなしのリモコンにするときに", layout.keepOn) { v -> m.edit { it.copy(keepOn = v) } } }
        item { SettingRow("スマホの通知をテレビに出す", "選んだアプリの通知だけを送ります") { onNotes() } }
        item { SettingRow("ホーム画面にリモコンを置く", "ウィジェットを追加します") { if (!com.example.m3etvlauncher.service.RemoteWidget.pin(ctx)) m.message.value = "ホーム画面を長押しして、ウィジェットから「テレビのリモコン」を追加してください" } }
        header("このアプリ")
        item { SettingRow("表示の言語") { lang = true } }
        item { SettingRow("アップデートを確認", "今は ${com.example.m3etvlauncher.BuildConfig.VERSION_NAME}", trailing = null) { m.updates.checkNow { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } } } }
        if (PhoneHome.backupFile(ctx).exists()) item { SettingRow("前のホームの設定を書き出す", "7 系のスマホ用ホームの配置と設定です。PIN なども含むので、人に渡さないでください") { save.launch("m3e-phone-home.json") } }
        if (home == PhoneHome.State.Stuck) item { SettingRow("ホームの設定を開く", "ほかのホームアプリを選んでください") { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) } } }
        item { SettingRow("この端末をテレビとして使う", "テレビにつなぐ箱でテレビと判別されなかったとき") { asTv = true } }
    }
    menu?.let { t -> ChoiceDialog(t.name, listOfNotNull("このテレビを操作", if (tvs.size > 1) "設定を別のテレビにコピー" else null, "登録を消す"), null, { it }, onSelect = { w -> when (w) { "このテレビを操作" -> m.choose(t); "登録を消す" -> forget = t; else -> pickTo = t } }, onDismiss = { menu = null }) }
    pickTo?.let { from -> ChoiceDialog("コピー先のテレビ", tvs.filter { it.id != from.id }, null, { it.name }, onSelect = { copy = from to it }, onDismiss = { pickTo = null }) }
    copy?.let { (a, b) -> ConfirmDialog("設定をコピー", "「${b.name}」のランチャーの設定が「${a.name}」と同じになります。今の設定は消えます。PIN と API キーは変わりません。", "コピー", onConfirm = { m.copySettings(a, b) }, onDismiss = { copy = null }) }
    forget?.let { t -> ConfirmDialog("登録を消す", "「${t.name}」の登録をこのスマホから消しますか？", "消す", onConfirm = { m.forget(t) }, onDismiss = { forget = null }) }
    if (lang) ChoiceDialog("表示の言語", AppLanguage.entries, null, { it.label }, onSelect = { l -> scope.launch { App.instance.prefs.update { it.copy(language = l) } } }, onDismiss = { lang = false })
    if (sleep) ChoiceDialog("スリープタイマー", listOf(0, 15, 30, 60, 90, 120), null, { if (it == 0) "なし" else "$it 分" }, onSelect = { m.send(Request("sleep", "$it")) }, onDismiss = { sleep = false })
    if (asTv) UseAsTv(scope) { asTv = false }
}

/** Which apps' notifications go to the TV. None until picked. */
@Composable
private fun NoteApps(m: CompanionModel, onBack: () -> Unit) {
    val ctx = LocalContext.current; val data by RemoteStore.data.collectAsStateWithLifecycle(); val tv by m.tv.collectAsStateWithLifecycle()
    val connected by com.example.m3etvlauncher.service.NotificationService.connected.collectAsStateWithLifecycle(); val on = data?.noteApps.orEmpty()
    val apps by androidx.compose.runtime.produceState<List<Named>>(emptyList()) { value = m.phoneApps() }; val before = remember { on }
    BackHandler { onBack() }
    SettingsPage("テレビに出す通知", onBack = onBack, busy = apps.isEmpty(), subtitle = if (connected) "選んだアプリの通知の文がテレビに出ます。テレビ側でも「スマホの通知を画面の隅に出す」をオンにしてください" else "通知の読み取りの許可が必要です") {
        if (!connected) item { SettingRow("通知の読み取りを許可する") { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
        apps.sortedBy { if (it.id in before) 0 else 1 }.forEach { a -> item(key = a.id) { SwitchRow(a.name, checked = a.id in on) { v -> RemoteStore.update(ctx) { d -> d.copy(noteTv = tv?.id.orEmpty(), noteApps = if (v) d.noteApps + a.id else d.noteApps - a.id) } } } }
    }
}
