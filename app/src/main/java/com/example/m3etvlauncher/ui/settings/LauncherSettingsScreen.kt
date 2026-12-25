package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Privileges
import com.example.m3etvlauncher.data.City
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.launch

@Composable
fun LauncherSettingsScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    val homes by vm.homes.collectAsStateWithLifecycle()
    val homesEnabled by vm.homesEnabled.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val prefs = ui.prefs
    val scope = rememberCoroutineScope()
    var selected by remember(homes, homesEnabled) { mutableStateOf(homes.filter { it.known && homesEnabled[it.packageName] == true }.map { it.packageName }.toSet()) }
    var confirm by remember { mutableStateOf(false) }
    var pickLanguage by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var cityQuery by remember { mutableStateOf(false) }
    var cities by remember { mutableStateOf<List<City>?>(null) }
    var tmdbDialog by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }
    var bgDialog by remember { mutableStateOf(false) }
    var styleDialog by remember { mutableStateOf(false) }
    var paletteDialog by remember { mutableStateOf(false) }
    var gestureDialog by remember { mutableStateOf<String?>(null) }
    var menuItemsDialog by remember { mutableStateOf(false) }
    var iconPackDialog by remember { mutableStateOf(false) }
    var tintDialog by remember { mutableStateOf(false) }
    var contrastDialog by remember { mutableStateOf(false) }
    var customColorDialog by remember { mutableStateOf(false) }
    var bgUrlDialog by remember { mutableStateOf(false) }
    var restoreConfirm by remember { mutableStateOf(false) }
    var ssIntervalDialog by remember { mutableStateOf(false) }
    var ssTimeoutDialog by remember { mutableStateOf(false) }
    var bedDialog by remember { mutableStateOf(false) }
    var cardDialog by remember { mutableStateOf(false) }
    var modeDialog by remember { mutableStateOf(false) }
    var uiModeDialog by remember { mutableStateOf(false) }
    var phoneColsDialog by remember { mutableStateOf(false) }
    val isPhone = com.example.m3etvlauncher.ui.phone.LocalPhoneUi.current
    val sleepTimeout = rememberSetting("system", "screen_off_timeout", "画面オフまで")
    val ssTimeoutLabel = (sleepTimeout.value.value?.toLongOrNull())?.let { "${it / 60_000} 分" } ?: "端末の設定"
    var found by remember { mutableStateOf<List<com.example.m3etvlauncher.core.Backup.Found>?>(null) }
    var chosen by remember { mutableStateOf<com.example.m3etvlauncher.core.Backup.Found?>(null) }
    var backupTick by remember { mutableIntStateOf(0) }
    val fmt = remember { java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.JAPAN) }
    fun lastText(s: com.example.m3etvlauncher.core.Backup.Source): String {
        backupTick.let { }
        val t = com.example.m3etvlauncher.core.Backup.lastSaved(ctx, s)
        return if (t == 0L) "なし" else fmt.format(java.util.Date(t))
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.runShell { chosen = com.example.m3etvlauncher.core.Backup.readPicked(ctx, uri); "ファイルを読み込みました" }
    }
    val ready = shizuku == ShizukuState.Ready

    SettingsPage("ランチャー設定", onBack = { vm.back() }, busy = busy, subtitle = log) {
        header("Shizuku")
        item {
            SettingRow(
                when (shizuku) { ShizukuState.NotRunning -> "Shizuku が起動していません"; ShizukuState.NoPermission -> "Shizuku の権限が必要です"; ShizukuState.Ready -> "Shizuku 接続済み" },
                when (shizuku) { ShizukuState.NotRunning -> "Shizuku アプリでサービスを開始してから、ここを選択"; ShizukuState.NoPermission -> "選択して許可"; ShizukuState.Ready -> "システム操作が使えます" },
                Icons.Rounded.Security, trailing = null,
            ) {
                if (shizuku == ShizukuState.NoPermission) {
                    if (!ShizukuManager.requestPermission()) vm.runShell { "Shizuku で拒否されています。Shizuku アプリの「認可済みアプリ」で M3E Launcher を許可してください" }
                } else ShizukuManager.refresh()
            }
        }
        item { SettingRow("権限をまとめて付与", "通知・使用状況・Bluetooth・マイク・写真・番組情報", Icons.Rounded.Key, enabled = ready, trailing = null) {
            vm.runShell {
                val r = Privileges.grantAll(ctx); val failed = r.filterNot { it.second }.map { it.first }
                "${r.size - failed.size} / ${r.size} 件付与" + if (failed.isEmpty()) "" else "（失敗: ${failed.joinToString("・")}）"
            }
        } }
        item { SettingRow("Shizuku 診断", "接続状態・各機能・実行したコマンドの記録", Icons.Rounded.Security) { vm.go(com.example.m3etvlauncher.core.Route.ShizukuDiag) } }
        item { SwitchRow("連携機能を自動で維持", "キーボード・スクリーンセーバー・音量表示がリセットされたら Shizuku で戻します", checked = prefs.keepServices, enabled = ready) { v ->
            vm.updatePrefs { it.copy(keepServices = v) }
        } }

        header("速さと更新")
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val FC = com.example.m3etvlauncher.core.FullCompile
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var st by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(FC.lastStatus) }
            androidx.compose.runtime.LaunchedEffect(prefs.fullCompile) {
                st = FC.status(ctx)
                if (!prefs.fullCompile && FC.isFull(st)) st = FC.ensure(ctx, false)
            }
            SwitchRow("アプリ全体を最適化", "全部を先に機械語にして速く動かします（Shizuku が必要）・今: " + when {
                FC.isFull(st) -> "全体を最適化済み"; st == null -> "確認できません（Shizuku を確認）"
                else -> "一部だけ（$st）" + (FC.lastError?.let { "・失敗: $it" } ?: "") }, prefs.fullCompile) { v -> vm.updatePrefs { it.copy(fullCompile = v) } }
        }
        item {
            val FC = com.example.m3etvlauncher.core.FullCompile
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            SettingRow("今すぐ最適化", "読み込み画面を出して全体を機械語にします") { scope.launch { FC.optimizeWithScreen(ctx) } }
        }
        item {
            val upd by vm.update.collectAsStateWithLifecycle()
            SwitchRow("新しいバージョンを確認", upd?.let { "新しいバージョン ${it.version} があります" } ?: "GitHub の最新リリースを確認します", prefs.updateCheck) { v -> vm.updatePrefs { it.copy(updateCheck = v) } }
        }
        item { val ctx0 = androidx.compose.ui.platform.LocalContext.current; SettingRow("更新を今すぐ確認", vm.update.collectAsStateWithLifecycle().value?.let { "${it.version} を開く" } ?: "") {
            val act = ctx0 as? android.app.Activity
            if (android.os.Build.VERSION.SDK_INT >= 33 && act != null &&
                act.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                act.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41)
            vm.checkUpdateNow()
        } }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var crashes by remember { mutableStateOf(com.example.m3etvlauncher.core.CrashLog.list(ctx)) }
            var show by remember { mutableStateOf(false) }
            val groups = remember(crashes) { com.example.m3etvlauncher.core.CrashLog.grouped(ctx) }
            SettingRow("エラーの記録", if (crashes.isEmpty()) "記録はありません" else "${groups.size} 種類・${crashes.size} 件（端末の中だけに保存）") { if (crashes.isNotEmpty()) show = true }
            if (show) com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = { show = false },
                title = { com.example.m3etvlauncher.ui.components.Text("エラーの記録") },
                text = { androidx.compose.foundation.lazy.LazyColumn { items(groups.size) { i -> com.example.m3etvlauncher.ui.components.Text("【${groups[i].count} 回】\n" + groups[i].latest.readText().take(1500), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp)) } } },
                confirmButton = { androidx.compose.material3.TextButton(onClick = {
                    val text = com.example.m3etvlauncher.core.CrashLog.report(ctx)
                    ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("エラーの記録", text))
                    runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "エラーの記録を共有").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { com.example.m3etvlauncher.ui.components.Text("コピー・共有") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { com.example.m3etvlauncher.core.CrashLog.clear(ctx); crashes = emptyList(); show = false }) { com.example.m3etvlauncher.ui.components.Text("消す") } })
        }
        header("標準ランチャーの置き換え")
        homes.forEach { h ->
            item(key = h.packageName) {
                SettingRow(h.label, "${h.packageName} ・ ${if (homesEnabled[h.packageName] == true) "有効" else "無効"}${if (h.known) " ・ 標準" else ""}",
                    trailing = { Checkbox(checked = h.packageName in selected, onCheckedChange = null) }) {
                    selected = if (h.packageName in selected) selected - h.packageName else selected + h.packageName
                }
            }
        }
        item { SettingRow("デフォルトにしてチェックしたものを無効化", icon = Icons.Rounded.Home, enabled = ready && !busy, trailing = null) { confirm = true } }
        homes.forEach { h ->
            item(key = "open_${h.packageName}") { SettingRow("${h.label} をアプリとして開く", "標準のランチャーは変えません", Icons.Rounded.Home, trailing = null) { vm.openStockLauncher(h) } }
        }
        item { SettingRow("元に戻す", "無効化したランチャーを有効に戻します", Icons.Rounded.Restore, enabled = ready && !busy, trailing = null) { vm.restore() } }

        header("見た目")
        item { SettingRow("表示の言語", prefs.language.label) { pickLanguage = true } }
        item { SettingRow("表示の言語", prefs.language.label, Icons.Rounded.Language) { pickLanguage = true } }
        item { SettingRow("テーマ", prefs.themeSeed.label, Icons.Rounded.Palette) { themeDialog = true } }
        if (prefs.themeSeed == ThemeSeed.Custom) item { SettingRow("好きな色", com.example.m3etvlauncher.ui.components.PRESET_COLORS.firstOrNull { it.second == prefs.customSeed }?.first ?: "カスタム") { customColorDialog = true } }
        if (prefs.themeSeed == ThemeSeed.Banner) item { SettingRow("アプリの色を使う範囲", prefs.tintScope.label) { tintDialog = true } }
        item { SettingRow("配色のスタイル", prefs.paletteStyle.label + " ・ 1 色から画面全体の色を作る方法") { paletteDialog = true } }
        item { SettingRow("コントラスト", prefs.contrastLevel.label + " ・ 文字と背景の差") { contrastDialog = true } }
        item { SettingRow("明るさ", prefs.themeMode.label) { modeDialog = true } }
        item { SettingRow("動きの強さ", prefs.motionLevel.label + " ・ 画面の切り替えやアイコンの弾み方") {
            val next = com.example.m3etvlauncher.data.MotionLevel.entries.let { it[(prefs.motionLevel.ordinal + 1) % it.size] }
            vm.updatePrefs { it.copy(motionLevel = next) }
        } }
        item { SettingRow("長押しメニューの項目", if (prefs.menuHidden.isEmpty()) "すべて表示" else "${prefs.menuHidden.size} 個を非表示") { menuItemsDialog = true } }
        item { SwitchRow("アプリを開くアニメーション", "アイコンの形が広がってアプリが開きます", prefs.launchAnimation) { v -> vm.updatePrefs { it.copy(launchAnimation = v) } } }
        if (isPhone) {
            header("スマホのホーム")
            item { SwitchRow("再生中のものを表示", "再生中の曲や動画を、検索の下に出します（通知の読み取りの許可が必要）", checked = prefs.phoneNowPlaying) { v -> vm.updatePrefs { it.copy(phoneNowPlaying = v) } } }
            item { SwitchRow("壁紙を表示", checked = prefs.phoneShowWallpaper) { v -> vm.updatePrefs { it.copy(phoneShowWallpaper = v) } } }
            item { SettingRow("アプリの列数", if (prefs.phoneColumns == 0) "画面に合わせる" else "${prefs.phoneColumns} 列") { phoneColsDialog = true } }
            item { SwitchRow("テーマアイコン", "対応アプリのアイコンをテーマの色にします（Android 13 以降）", prefs.themedIcons) { v -> vm.updatePrefs { it.copy(themedIcons = v) } } }
            listOf("swipe_up" to "上にスワイプ", "swipe_down" to "下にスワイプ", "double_tap" to "ダブルタップ", "pinch_in" to "ピンチイン", "pinch_out" to "ピンチアウト", "two_down" to "2本指で下へ", "two_up" to "2本指で上へ").forEach { (k, name) ->
                item(key = "g_$k") { SettingRow(name, prefs.gesture(k).action.label + if (k == "double_tap") " ・ 画面オフは Shizuku が必要です" else "") { gestureDialog = k } }
            }
        }
        item {
            val tctx = androidx.compose.ui.platform.LocalContext.current
            SettingRow("テーマをコピー・共有", "色・背景・内蔵アイコンを文字にして、別の端末に貼り付けられます") {
                val text = "M3E-THEME " + com.example.m3etvlauncher.core.ThemeShare.export(prefs)
                tctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("M3E テーマ", text))
                runCatching { tctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "テーマを共有").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
        item {
            val tctx = androidx.compose.ui.platform.LocalContext.current
            var msg by remember { mutableStateOf<String?>(null) }
            SettingRow("テーマを貼り付け", msg ?: "コピーしたテーマ（M3E-THEME …）を読み込みます") {
                val clip = tctx.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(tctx)?.toString().orEmpty()
                val next = com.example.m3etvlauncher.core.ThemeShare.apply(prefs, clip)
                if (next == null) msg = "クリップボードにテーマがありません" else { vm.updatePrefs { next }; msg = "テーマを読み込みました" }
            }
        }
        item { SettingRow("アイコンパック", IconPackLabel(prefs.iconPack)) { iconPackDialog = true } }
        if (prefs.iconPack.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX)) item {
            var open by remember { mutableStateOf(false) }
            val S = com.example.m3etvlauncher.core.IconShapes.STYLES
            SettingRow("アイコンの色", S.firstOrNull { it.first == prefs.iconStyle }?.second ?: "アプリの色") { open = true }
            if (open) ChoiceDialog("アイコンの色", S, S.firstOrNull { it.first == prefs.iconStyle }, { it.second },
                { v -> vm.updatePrefs { it.copy(iconStyle = v.first) } }, { open = false })
        }
        if (prefs.iconPack.isNotBlank()) item {
            SwitchRow("テレビでもパックのアイコン", if (prefs.tvPackIcons) "バナーの代わりにパックのアイコンを表示" else "バナーのあるアプリはバナーを表示", prefs.tvPackIcons) { v -> vm.updatePrefs { it.copy(tvPackIcons = v) } }
        }
        item { SettingRow("画面の種類", prefs.uiMode.label + " ・ テレビ用とスマホ用のホームを切り替えます") { uiModeDialog = true } }
        if (!isPhone) item { SettingRow("背景", prefs.backgroundMode.label + if (prefs.backgroundMode == com.example.m3etvlauncher.data.BackgroundMode.Image) "（${prefs.backgroundUrl.ifBlank { "未設定" }}）" else "") { bgDialog = true } }
        if (!isPhone && prefs.backgroundMode == com.example.m3etvlauncher.data.BackgroundMode.Generated) {
            item { SettingRow("背景のスタイル", prefs.backdropStyle.label) { styleDialog = true } }
            item { SwitchRow("背景をゆっくり動かす", "省電力モードでは止まります", prefs.backdropMotion) { v -> vm.updatePrefs { it.copy(backdropMotion = v) } } }
        }
        if (!isPhone) item { SettingRow("ホームの並び", "行の並べ替えと表示・非表示") { vm.go(com.example.m3etvlauncher.core.Route.HomeLayout) } }
        if (!isPhone) item { SettingRow("カードの大きさ", prefs.cardSize.label + " ・ 小さくすると 1 列に多く並びます") { cardDialog = true } }
        item { SwitchRow("通知をアプリごとにまとめる", checked = prefs.groupNotifications) { v -> vm.updatePrefs { it.copy(groupNotifications = v) } } }
        if (!isPhone) item { SettingRow("リモコンのボタン", "色ボタン・数字ボタンの割り当て") { vm.go(com.example.m3etvlauncher.core.Route.Buttons) } }
        if (!isPhone) item { SwitchRow("選んだものを上に大きく表示", "ホームの上に、選んだ作品やアプリの名前・説明・画像を出します", checked = prefs.heroPanel) { v -> vm.updatePrefs { it.copy(heroPanel = v) } } }
        if (!isPhone) item { SwitchRow("フォーカス時に動画プレビュー", checked = prefs.previewVideos) { v -> vm.updatePrefs { it.copy(previewVideos = v) } } }

        header("省エネモード")
        item { SwitchRow("省エネモード", "オンにすると下で選んだ項目を控えめにします（自動では切り替わりません）", checked = prefs.ecoMode) { v -> vm.updatePrefs { it.copy(ecoMode = v) } } }
        item { SwitchRow("背景のぼかしをやめる", checked = prefs.ecoBlur, enabled = prefs.ecoMode) { v -> vm.updatePrefs { it.copy(ecoBlur = v) } } }
        item { SwitchRow("動画プレビューを止める", checked = prefs.ecoVideo, enabled = prefs.ecoMode) { v -> vm.updatePrefs { it.copy(ecoVideo = v) } } }
        item { SwitchRow("アニメーションを控えめにする", checked = prefs.ecoMotion, enabled = prefs.ecoMode) { v -> vm.updatePrefs { it.copy(ecoMotion = v) } } }
        item { SwitchRow("自動更新の間隔を長くする", "天気・番組情報", checked = prefs.ecoRefresh, enabled = prefs.ecoMode) { v -> vm.updatePrefs { it.copy(ecoRefresh = v) } } }

        header("情報")
        item { SettingRow("天気の地域", prefs.weatherCity, Icons.Rounded.Cloud) { cityQuery = true } }
        item { SettingRow("TMDB API キー", if (prefs.tmdbKey.isBlank()) "未設定（作品の詳細・検索・ウォッチリストに必要）" else "設定済み", Icons.Rounded.Movie) { tmdbDialog = true } }

        header("システム連携")
        item { SwitchRow("独自の音量表示", "ユーザー補助サービスで音量キーを処理します", checked = prefs.volumeOverlay, icon = Icons.Rounded.VolumeUp, enabled = ready) { v ->
            vm.updatePrefs { it.copy(volumeOverlay = v) }
            vm.runShell { if (Privileges.enableVolumeOverlay(ctx, v)) "音量表示を${if (v) "有効" else "無効"}にしました" else "失敗しました" }
        } }
        item { SettingRow("スクリーンセーバーを M3E にする", "時計と写真のスライドショー", Icons.Rounded.Slideshow, enabled = ready, trailing = null) {
            vm.runShell { if (Privileges.enableScreensaver(ctx)) "スクリーンセーバーを設定しました" else "失敗しました" }
        } }
        item { SwitchRow("スクリーンセーバーに端末内の写真を使う", checked = prefs.screensaverLocalPhotos) { v -> vm.updatePrefs { it.copy(screensaverLocalPhotos = v) } } }
        item { SettingRow("スクリーンセーバーの写真 URL", "${prefs.screensaverUrls.size} 件 ・ 選択して追加") { urlDialog = true } }
        if (prefs.screensaverUrls.isNotEmpty()) item { SettingRow("写真 URL をすべて削除", trailing = null) { vm.updatePrefs { it.copy(screensaverUrls = emptyList()) } } }
        item { SettingRow("スクリーンセーバーを今すぐ開始", if (ready) "M3E スクリーンセーバーを表示します" else "Shizuku なしではアプリ内で表示します", trailing = null) { vm.runShell { Privileges.startScreensaver(ctx) } } }

        header("スクリーンセーバー")
        item { SettingRow("写真の切り替え間隔", "${prefs.ssIntervalSec} 秒") { ssIntervalDialog = true } }
        item { SwitchRow("時計を表示", checked = prefs.ssClock) { v -> vm.updatePrefs { it.copy(ssClock = v) } } }
        item { SwitchRow("天気を表示", checked = prefs.ssWeather) { v -> vm.updatePrefs { it.copy(ssWeather = v) } } }
        item { SwitchRow("画面焼け防止（時計の位置を少しずつずらす）", checked = prefs.ssShift) { v -> vm.updatePrefs { it.copy(ssShift = v) } } }
        item { SwitchRow("写真をシャッフル", checked = prefs.ssShuffle) { v -> vm.updatePrefs { it.copy(ssShuffle = v) } } }
        item { SettingRow("スクリーンセーバーが始まるまで", ssTimeoutLabel, enabled = ready) { ssTimeoutDialog = true } }

        header("保護者向け")
        item { SettingRow("キッズの就寝時間", if (prefs.kidsBedStart < 0) "オフ" else "${prefs.kidsBedStart}:00 〜 ${prefs.kidsBedEnd}:00 は使えません") { bedDialog = true } }
        item { SettingRow("PIN", if (prefs.pin.isBlank()) "未設定（キッズプロフィールから出るときに使います）" else "設定済み", Icons.Rounded.Lock) { pinDialog = true } }

        header("バックアップ（アンインストールしても残ります）")
        item { SwitchRow("自動バックアップ", "設定やお気に入りを変えるたびに保存します", checked = prefs.autoBackup) { v ->
            vm.updatePrefs { it.copy(autoBackup = v) }
            if (v) vm.runShell { com.example.m3etvlauncher.core.Backup.save(ctx, prefs.copy(autoBackup = true)).message }
        } }
        item { SwitchRow("Shizuku に保存（おすすめ）", "${com.example.m3etvlauncher.core.Backup.SHIZUKU_PATH} ・ 最終: ${lastText(com.example.m3etvlauncher.core.Backup.Source.Shizuku)}",
            checked = prefs.backupShizuku, enabled = ready) { v -> vm.updatePrefs { it.copy(backupShizuku = v) } } }
        item { SwitchRow("ダウンロードフォルダに保存", "Download/${com.example.m3etvlauncher.core.Backup.DIR}/${com.example.m3etvlauncher.core.Backup.FILE} ・ 最終: ${lastText(com.example.m3etvlauncher.core.Backup.Source.Downloads)}",
            checked = prefs.backupDownloads) { v -> vm.updatePrefs { it.copy(backupDownloads = v) } } }
        item { SwitchRow("PIN と TMDB キーも含める", checked = prefs.backupSecrets) { v -> vm.updatePrefs { it.copy(backupSecrets = v) } } }
        item { SettingRow("今すぐバックアップ", trailing = null) {
            vm.runShell { com.example.m3etvlauncher.core.Backup.save(ctx, prefs).message.also { backupTick++ } }
        } }
        item { SettingRow("バックアップから復元", "見つかったバックアップを選んで読み込みます", trailing = null) {
            vm.runShell {
                found = com.example.m3etvlauncher.core.Backup.find(ctx)
                if (found.isNullOrEmpty()) { found = null; "バックアップが見つかりません。ファイルから選ぶこともできます" } else "バックアップが ${found!!.size} 件見つかりました"
            }
        } }
        item { SettingRow("ファイルから復元", "ダウンロードなどの backup.json を選びます", trailing = null) {
            runCatching { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }
                .onFailure { vm.runShell { "この端末にはファイル選択画面がありません。Shizuku から復元してください" } }
        } }

        item { SettingRow("QR でバックアップ", "スマホのカメラで設定を持ち出せます") { vm.go(com.example.m3etvlauncher.core.Route.QrBackup) } }

        header("その他")
        item { SettingRow("初回ガイドをもう一度表示", trailing = null) { vm.updatePrefs { it.copy(onboardingDone = false) }; vm.replace(com.example.m3etvlauncher.core.Route.Onboarding) } }
    }

    if (confirm) ConfirmDialog(
        "標準ランチャーを無効化しますか？",
        "対象: ${selected.joinToString().ifEmpty { "なし（デフォルト設定のみ）" }}\n\nGoogle TV の launcherx を無効にすると、一部の設定画面への導線が使えなくなることがあります。" +
            "問題があれば「元に戻す」、または adb で `pm enable <パッケージ>` を実行してください。",
        onConfirm = { vm.takeOver(selected) }, onDismiss = { confirm = false },
    )
    if (phoneColsDialog) ChoiceDialog("アプリの列数", listOf(0, 4, 5, 6, 7, 8), prefs.phoneColumns, { if (it == 0) "画面に合わせる" else "$it 列" }, { c -> vm.updatePrefs { it.copy(phoneColumns = c) } }, { phoneColsDialog = false })
    if (uiModeDialog) ChoiceDialog("画面の種類", com.example.m3etvlauncher.data.UiMode.entries, prefs.uiMode, { it.label }, { m -> vm.updatePrefs { it.copy(uiMode = m) }; vm.home() }, { uiModeDialog = false })
    if (modeDialog) ChoiceDialog("明るさ", com.example.m3etvlauncher.data.ThemeMode.entries, prefs.themeMode, { it.label }, { m -> vm.updatePrefs { it.copy(themeMode = m) } }, { modeDialog = false })
    if (cardDialog) ChoiceDialog("カードの大きさ", com.example.m3etvlauncher.data.CardSize.entries, prefs.cardSize, { it.label }, { c -> vm.updatePrefs { it.copy(cardSize = c) } }, { cardDialog = false })
    if (pickLanguage) ChoiceDialog("表示の言語", com.example.m3etvlauncher.core.AppLanguage.entries, prefs.language, { it.label }, { l -> vm.updatePrefs { it.copy(language = l) } }, { pickLanguage = false })
    if (themeDialog) ChoiceDialog("テーマ", ThemeSeed.entries, prefs.themeSeed, { it.label }, { s -> vm.updatePrefs { it.copy(themeSeed = s) }; if (s == ThemeSeed.Custom) customColorDialog = true }, { themeDialog = false })
    if (cityQuery) TextInputDialog("地域名で検索", label = "例: 大阪", onConfirm = { q ->
        scope.launch { cities = runCatching { App.instance.weather.searchCity(q) }.getOrDefault(emptyList()) }
    }, onDismiss = { cityQuery = false })
    cities?.let { list ->
        ChoiceDialog("地域を選択", list, null, { "${it.name}（${it.admin}）" }, { c ->
            vm.updatePrefs { it.copy(weatherCity = c.name, weatherLat = c.lat, weatherLon = c.lon) }
        }, { cities = null })
    }
    if (tmdbDialog) TextInputDialog("TMDB API キー（v3 キーまたは v4 トークン）", prefs.tmdbKey, "API キー",
        onConfirm = { k -> vm.updatePrefs { it.copy(tmdbKey = k.trim()) } }, onDismiss = { tmdbDialog = false })
    if (pinDialog) TextInputDialog("新しい PIN（空欄で解除）", label = "4 桁以上", number = true, password = true,
        onConfirm = { p -> vm.updatePrefs { it.copy(pin = p) } }, onDismiss = { pinDialog = false })
    if (bgDialog) ChoiceDialog("背景", com.example.m3etvlauncher.data.BackgroundMode.entries, prefs.backgroundMode, { it.label }, { m ->
        vm.updatePrefs { it.copy(backgroundMode = m) }
        if (m == com.example.m3etvlauncher.data.BackgroundMode.Image) bgUrlDialog = true
    }, { bgDialog = false })
    if (tintDialog) ChoiceDialog("アプリの色を使う範囲", com.example.m3etvlauncher.data.TintScope.entries, prefs.tintScope, { it.label },
        { v -> vm.updatePrefs { it.copy(tintScope = v) } }, { tintDialog = false })
    if (iconPackDialog) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val packs = remember { listOf("" to "なし（アプリのアイコン）") + com.example.m3etvlauncher.core.IconShapes.entries() + com.example.m3etvlauncher.core.IconPacks.list(ctx) }
        ChoiceDialog("アイコンパック", packs, packs.firstOrNull { it.first == prefs.iconPack }, { it.second },
            { pk -> vm.updatePrefs { it.copy(iconPack = pk.first) } }, { iconPackDialog = false })
    }
    if (menuItemsDialog) com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = { menuItemsDialog = false },
        title = { com.example.m3etvlauncher.ui.components.Text("長押しメニューに出す項目") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn {
                items(com.example.m3etvlauncher.ui.home.MENU_ITEMS.size) { i ->
                    val k = com.example.m3etvlauncher.ui.home.MENU_ITEMS[i]
                    SwitchRow(k, checked = k !in prefs.menuHidden) { on -> vm.updatePrefs { it.copy(menuHidden = if (on) it.menuHidden - k else it.menuHidden + k) } }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { menuItemsDialog = false }) { com.example.m3etvlauncher.ui.components.Text("閉じる") } })
    gestureDialog?.let { k ->
        ChoiceDialog("ジェスチャーの動作", com.example.m3etvlauncher.data.KeyAction.entries.filter { it != com.example.m3etvlauncher.data.KeyAction.App },
            prefs.gesture(k).action, { it.label },
            { a -> vm.updatePrefs { it.copy(phoneGestures = it.phoneGestures + (k to com.example.m3etvlauncher.data.KeyBinding(a))) } }, { gestureDialog = null })
    }
    if (paletteDialog) ChoiceDialog("配色のスタイル", com.example.m3etvlauncher.core.PaletteStyle.entries, prefs.paletteStyle, { it.label },
        { v -> vm.updatePrefs { it.copy(paletteStyle = v) } }, { paletteDialog = false })
    if (contrastDialog) ChoiceDialog("コントラスト", com.example.m3etvlauncher.core.ContrastLevel.entries, prefs.contrastLevel, { it.label },
        { v -> vm.updatePrefs { it.copy(contrastLevel = v) } }, { contrastDialog = false })
    if (customColorDialog) com.example.m3etvlauncher.ui.components.ColorPickerDialog("好きな色",
        com.example.m3etvlauncher.ui.components.PRESET_COLORS.map { (n, c) -> n to c }, prefs.customSeed,
        dark = prefs.effectiveThemeMode != com.example.m3etvlauncher.data.ThemeMode.Light,
        onSelect = { c -> if (c != null) vm.updatePrefs { it.copy(customSeed = c) } }, onDismiss = { customColorDialog = false })
    if (styleDialog) ChoiceDialog("背景のスタイル", com.example.m3etvlauncher.data.BackdropStyle.entries, prefs.backdropStyle, { it.label }, { st ->
        vm.updatePrefs { it.copy(backdropStyle = st) }
    }, { styleDialog = false })
    if (bgUrlDialog) TextInputDialog("背景画像の URL", prefs.backgroundUrl, "https://…", onConfirm = { u ->
        vm.updatePrefs { it.copy(backgroundUrl = u.trim()) }
    }, onDismiss = { bgUrlDialog = false })
    found?.let { list ->
        ChoiceDialog("復元するバックアップ", list, null, label = { "${it.source.label}\n${it.summary}" },
            onSelect = { chosen = it; found = null }, onDismiss = { found = null })
    }
    chosen?.let { f ->
        ConfirmDialog("バックアップから復元しますか？", "${f.source.label}: ${f.summary}\n\n今の設定は上書きされます。", "復元", onConfirm = {
            chosen = null
            vm.runShell { App.instance.prefs.update { com.example.m3etvlauncher.core.Backup.merge(it, f.envelope) }; "復元しました" }
        }, onDismiss = { chosen = null })
    }
    if (urlDialog) TextInputDialog("写真の URL を追加", label = "https://…", onConfirm = { u ->
        if (u.startsWith("http")) vm.updatePrefs { it.copy(screensaverUrls = it.screensaverUrls + u.trim()) }
    }, onDismiss = { urlDialog = false })
    if (ssIntervalDialog) ChoiceDialog("写真の切り替え間隔", listOf(5, 10, 20, 30, 60, 120), prefs.ssIntervalSec, label = { "$it 秒" },
        onSelect = { v -> vm.updatePrefs { it.copy(ssIntervalSec = v) }; ssIntervalDialog = false }, onDismiss = { ssIntervalDialog = false })
    if (ssTimeoutDialog) ChoiceDialog("スクリーンセーバーが始まるまで", listOf(1, 3, 5, 10, 15, 30, 60), sleepTimeout.value.value?.toLongOrNull()?.let { (it / 60_000).toInt() },
        label = { "$it 分" }, onSelect = { m -> sleepTimeout.set((m * 60_000L).toString()); ssTimeoutDialog = false }, onDismiss = { ssTimeoutDialog = false })
    if (bedDialog) ChoiceDialog("キッズの就寝時間", listOf(-1 to -1, 19 to 7, 20 to 7, 21 to 7, 22 to 7, 21 to 6), prefs.kidsBedStart to prefs.kidsBedEnd,
        label = { if (it.first < 0) "オフ" else "${it.first}:00 〜 翌 ${it.second}:00" },
        onSelect = { (a, b) -> vm.updatePrefs { it.copy(kidsBedStart = a, kidsBedEnd = b) }; bedDialog = false }, onDismiss = { bedDialog = false })
}


@androidx.compose.runtime.Composable
private fun IconPackLabel(pkg: String): String {
    if (pkg.isBlank()) return "なし"
    com.example.m3etvlauncher.core.IconShapes.label(pkg)?.let { return "$it（内蔵）" }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(pkg) {
        runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }
}
