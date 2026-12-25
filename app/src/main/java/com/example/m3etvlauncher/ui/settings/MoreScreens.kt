package com.example.m3etvlauncher.ui.settings

import androidx.compose.ui.input.key.onPreviewKeyEvent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Restore
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Backup
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import com.example.m3etvlauncher.ui.home.AppMenu

/** Contents of one app folder. */
@Composable
fun FolderScreen(vm: LauncherViewModel, id: String) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val folder = ui.prefs.profile.folders.firstOrNull { it.id == id }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    if (folder == null) { androidx.compose.runtime.LaunchedEffect(Unit) { vm.back() }; return }
    val apps = folder.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
    SettingsPage(folder.name, onBack = { vm.back() }, subtitle = "${apps.size} 個のアプリ ・ メニューボタンか長押しで外せます") {
        if (apps.isEmpty()) item { SettingRow("アプリがありません", "ホームでアプリを長押しして「フォルダに追加…」を選びます", trailing = null) {} }
        apps.forEach { a ->
            item(key = a.packageName) {
                SettingRow(a.label, a.packageName, trailing = { Image(a.icon, null, Modifier.size(40.dp)) },
                    onLongClick = { menuFor = a }) { vm.launch(a.packageName) }
            }
        }
        header("フォルダ")
        item { SettingRow("名前を変更", folder.name, Icons.Rounded.Edit) { rename = true } }
        item {
            com.example.m3etvlauncher.ui.components.SwitchRow("ホームに自分の列として表示", "フォルダの代わりに「${folder.name}」という列でアプリを並べます", folder.asRow) { v ->
                vm.updatePrefs { p -> p.copy(profiles = p.profiles.map { pr -> if (pr.id != p.profile.id) pr else pr.copy(folders = pr.folders.map { if (it.id == id) it.copy(asRow = v) else it }) }) }
            }
        }
        if (folder.asRow) {
            item { SettingRow("この列のカードの大きさ", folder.cardSize?.label ?: "ホームと同じ", Icons.Rounded.Edit) {
                val next = when (folder.cardSize) { null -> com.example.m3etvlauncher.data.CardSize.Small; com.example.m3etvlauncher.data.CardSize.Small -> com.example.m3etvlauncher.data.CardSize.Normal
                    com.example.m3etvlauncher.data.CardSize.Normal -> com.example.m3etvlauncher.data.CardSize.Large; com.example.m3etvlauncher.data.CardSize.Large -> null }
                vm.updatePrefs { p -> p.copy(profiles = p.profiles.map { pr -> if (pr.id != p.profile.id) pr else pr.copy(folders = pr.folders.map { if (it.id == id) it.copy(cardSize = next) else it }) }) }
            } }
            item { SettingRow("この列を上へ", "ホームでの並び順を一つ上げます", Icons.Rounded.Edit, trailing = null) {
                vm.updatePrefs { p -> p.copy(profiles = p.profiles.map { pr -> if (pr.id != p.profile.id) pr else {
                    val l = pr.folders.toMutableList(); val i = l.indexOfFirst { it.id == id }
                    if (i > 0) { val f = l.removeAt(i); l.add(i - 1, f) }; pr.copy(folders = l) } }) }
            } }
        }
        item { SettingRow("フォルダを削除", "中のアプリは消えません", Icons.Rounded.Delete, trailing = null) { delete = true } }
    }
    if (rename) TextInputDialog("フォルダ名", folder.name, onConfirm = { vm.renameFolder(id, it) }, onDismiss = { rename = false })
    if (delete) ConfirmDialog("フォルダを削除", "「${folder.name}」を削除しますか？", "削除", onConfirm = { vm.deleteFolder(id) }, onDismiss = { delete = false })
    menuFor?.let { AppMenu(vm, it, it.packageName in ui.prefs.profile.favorites, ui.prefs.profile.kids, folderId = id) { menuFor = null } }
}

/** Remote button mapping: color keys and number keys. */
val BINDABLE_KEYS = listOf("RED" to "赤ボタン", "GREEN" to "緑ボタン", "YELLOW" to "黄ボタン", "BLUE" to "青ボタン") +
    (1..9).map { "$it" to "数字 $it" } +
    listOf("RED" to "赤ボタン", "GREEN" to "緑ボタン", "YELLOW" to "黄ボタン", "BLUE" to "青ボタン").map { (k, n) -> "${k}_long" to "$n（長押し）" }

@Composable
fun ButtonsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val prefs = ui.prefs
    var editing by remember { mutableStateOf<String?>(null) }
    var pickApp by remember { mutableStateOf<String?>(null) }
    fun label(key: String): String {
        val b = prefs.keyBindings[key]
        if (b == null || b.action == KeyAction.None) {
            val n = key.toIntOrNull()
            return if (n != null && prefs.numberKeysOpenFavorites) "お気に入り $n 番目を起動" else "なし"
        }
        return if (b.action == KeyAction.App) "起動: " + (ui.all.firstOrNull { it.packageName == b.pkg }?.label ?: b.pkg) else b.action.label
    }
    SettingsPage("リモコンのボタン", onBack = { vm.back() }, subtitle = "色ボタン・数字ボタンに機能を割り当てます（ホーム表示中に有効）") {
        item { SwitchRow("数字ボタンでお気に入りを起動", "割り当てのない数字は N 番目のお気に入りを開きます", prefs.numberKeysOpenFavorites) { v -> vm.updatePrefs { it.copy(numberKeysOpenFavorites = v) } } }
        header("割り当て")
        BINDABLE_KEYS.forEach { (key, name) ->
            item(key = "k$key") { SettingRow(name, label(key)) { editing = key } }
        }
        item { SettingRow("すべて解除", trailing = null) { vm.updatePrefs { it.copy(keyBindings = emptyMap()) } } }
    }
    editing?.let { key ->
        ChoiceDialog("${BINDABLE_KEYS.first { it.first == key }.second} の割り当て", KeyAction.entries.toList(), prefs.keyBindings[key]?.action ?: KeyAction.None,
            { it.label }, onSelect = { a ->
                if (a == KeyAction.App) pickApp = key
                else vm.updatePrefs { it.copy(keyBindings = it.keyBindings + (key to KeyBinding(a))) }
            }, onDismiss = { editing = null })
    }
    pickApp?.let { key ->
        val apps = ui.all.filter { it.packageName !in prefs.profile.hidden }
        ChoiceDialog("起動するアプリ", apps, null, { it.label },
            onSelect = { app -> vm.updatePrefs { it.copy(keyBindings = it.keyBindings + (key to KeyBinding(KeyAction.App, app.packageName))) } },
            onDismiss = { pickApp = null })
    }
}

/** Renders [text] as a QR code bitmap (black on white). */
fun qrBitmap(text: String, size: Int = 720): Bitmap? = runCatching {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}.getOrNull()

@Composable
fun QrBackupScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Built off the main thread, only while this screen is open.
    val code by androidx.compose.runtime.produceState("", ui.prefs) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Backup.compact(ui.prefs) } }
    val bmp by androidx.compose.runtime.produceState<Bitmap?>(null, code) { value = if (code.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { qrBitmap(code) } }
    var paste by remember { mutableStateOf(false) }
    SettingsPage("QR でバックアップ", onBack = { vm.back() },
        subtitle = "スマホのカメラで読み取り、出てきた文字をメモなどに保存してください。PIN と API キーは含みません。（${code.length} 文字）") {
        item {
            Box(Modifier.background(Color.White).padding(16.dp).testTag("qr")) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), "バックアップの QR コード", Modifier.size(360.dp))
                else if (code.isEmpty()) Text("作成中…", color = Color.Black)
                else Text("設定が多すぎて QR コードにできません。ファイルのバックアップを使ってください。", color = Color.Black)
            }
        }
        item { SettingRow("QR の文字から復元", "スマホのリモコンアプリなどで M3E1: で始まる文字を貼り付けます", Icons.Rounded.Restore) { paste = true } }
        item { SettingRow("ファイルのバックアップ", "設定 → ランチャー → バックアップ", Icons.Rounded.QrCode, trailing = null) { vm.back() } }
    }
    if (paste) TextInputDialog("QR の文字", label = "M3E1:…", onConfirm = { t ->
        val env = Backup.fromCompact(t)
        if (env == null) vm.runShell { "読み取れませんでした。M3E1: から最後まで貼り付けてください。" }
        else vm.runShell { App.instance.prefs.update { cur -> Backup.merge(cur, env) }; "QR から復元しました" }
    }, onDismiss = { paste = false })
}

private typealias App = com.example.m3etvlauncher.core.App


/** Searchable index of the launcher's own settings: (item, where it lives, route). */
val SETTINGS_INDEX: List<Triple<String, String, com.example.m3etvlauncher.core.Route>> = run {
    fun on(route: com.example.m3etvlauncher.core.Route, where: String, vararg items: String) = items.map { Triple(it, where, route) }
    on(Route.LauncherSettings, "ランチャー設定", "テーマ", "明るさ", "画面の種類", "スマホ", "背景", "カードの大きさ", "通知をアプリごとにまとめる", "リモコンのボタン", "動画プレビュー",
        "省エネモード", "Shizuku", "権限をまとめて付与", "Shizuku 診断", "標準のランチャー", "元のランチャーを開く", "天気の地域", "TMDB API キー",
        "スクリーンセーバー", "写真の切り替え間隔", "キッズの就寝時間", "PIN", "バックアップ", "自動バックアップ", "QR でバックアップ", "復元", "初回ガイド") +
    on(Route.Remote, "スマホリモコン", "スマホリモコン", "スマホからテレビに文字入力", "スマホの通知をテレビに出す", "タッチパッド") +
    on(Route.Automation, "自動化", "自動化", "時刻で音量を変える", "ルーティン") +
    on(Route.Guide, "番組表", "番組表") +
    on(Route.UserWords, "キーボード", "単語の登録", "ユーザー辞書") +
    on(Route.HomeLayout, "ホームの並び", "ホームの並び", "行の表示・非表示") +
    on(Route.Profiles, "プロフィール", "プロフィール", "キッズ", "利用時間", "アプリごとの時間", "使えるアプリ") +
    on(Route.Usage, "今日の利用時間", "利用時間") +
    on(Route.History, "変更履歴", "元に戻す", "変更履歴") +
    on(Route.Network, "ネットワーク", "Wi-Fi", "保存済みネットワーク", "プロキシ", "プライベート DNS", "MAC アドレス", "IP アドレス") +
    on(Route.Bluetooth, "Bluetooth", "Bluetooth", "ペアリング", "リモコン") +
    on(Route.Display, "画面と映像", "画面オフ", "スリープ", "常に画面オン", "文字サイズ", "画面サイズ", "表示密度", "解像度", "フレームレート", "HDMI-CEC", "HDR") +
    on(Route.Sound, "サウンド", "音量", "操作音", "サラウンド") +
    on(Route.Apps, "アプリ", "アプリ", "システムアプリ", "権限", "強制停止", "アンインストール", "キャッシュ") +
    on(Route.Storage, "ストレージ", "ストレージ", "空き容量", "キャッシュを削除") +
    on(Route.DateLanguage, "日付・時刻・言語", "時刻", "タイムゾーン", "24 時間表示", "言語") +
    on(Route.Keyboard, "キーボード", "キーボード", "M3E キーボード", "入力方法") +
    on(Route.Accessibility, "ユーザー補助", "字幕", "高コントラスト", "色反転", "色補正", "アニメーションを減らす", "TalkBack") +
    on(Route.Developer, "開発者向け", "ADB", "ワイヤレスデバッグ", "アニメーション速度", "アクティビティを保持しない", "バックグラウンドプロセス") +
    on(Route.DeviceInfo, "デバイス情報", "デバイス名", "機種", "Android バージョン", "メモリ", "再起動", "署名") +
    on(Route.QuickSettings, "クイック設定", "スリープタイマー", "画面オフ") +
    on(Route.ShizukuDiag, "Shizuku 診断", "診断", "コマンドの記録")
}

/** Settings that only exist on one kind of home, so search doesn't offer them on the other. */
private val PHONE_ONLY = setOf("スマホ")
private val TV_ONLY = setOf("背景", "カードの大きさ", "リモコンのボタン", "動画プレビュー")
fun forDevice(phone: Boolean, e: Triple<String, String, com.example.m3etvlauncher.core.Route>) =
    if (phone) e.first !in TV_ONLY && e.third != com.example.m3etvlauncher.core.Route.Buttons else e.first !in PHONE_ONLY

fun searchSettings(q: String, phone: Boolean = false): List<Triple<String, String, com.example.m3etvlauncher.core.Route>> {
    val t = q.trim().lowercase()
    if (t.isEmpty()) return emptyList()
    return SETTINGS_INDEX.filter { forDevice(phone, it) && (t in it.first.lowercase() || t in it.second.lowercase() || t in com.example.m3etvlauncher.core.tr(it.first).lowercase()) }
        .sortedBy { if (it.first.lowercase().startsWith(t)) 0 else 1 }
}

@Composable
fun SettingsSearchScreen(vm: LauncherViewModel) {
    var q by remember { mutableStateOf("") }
    val phoneUi = com.example.m3etvlauncher.ui.phone.LocalPhoneUi.current
    val results = remember(q, phoneUi) { searchSettings(q, phoneUi) }
    SettingsPage("設定を検索", onBack = { vm.back() }, subtitle = if (q.isBlank()) "例: DNS、スリープ、キーボード" else "${results.size} 件") {
        item(key = "q") {
            androidx.compose.material3.OutlinedTextField(q, { q = it }, singleLine = true, label = { Text("検索") },
                modifier = Modifier.fillMaxWidth().testTag("settings_query").onPreviewKeyEvent { e ->
                    // Back on the field leaves the screen (the IME, when shown, gets Back first).
                    if (e.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_BACK) false
                    else { if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) vm.back(); true }
                })
        }
        results.forEachIndexed { i, (title, where, route) ->
            item(key = "r$i$title") { SettingRow(title, where) { vm.go(route) } }
        }
        if (q.isNotBlank() && results.isEmpty()) item(key = "none") { SettingRow("見つかりません", "別の言葉で探してください", trailing = null) {} }
    }
}

