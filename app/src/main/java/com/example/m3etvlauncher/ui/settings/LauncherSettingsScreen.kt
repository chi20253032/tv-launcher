package com.example.m3etvlauncher.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
    var themeDialog by remember { mutableStateOf(false) }
    var cityQuery by remember { mutableStateOf(false) }
    var cities by remember { mutableStateOf<List<City>?>(null) }
    var tmdbDialog by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }
    var bgDialog by remember { mutableStateOf(false) }
    var bgUrlDialog by remember { mutableStateOf(false) }
    var restoreConfirm by remember { mutableStateOf(false) }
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
            vm.runShell { Privileges.grantAll(ctx).joinToString("\n") { "${it.first}: ${if (it.second) "OK" else "失敗"}" } }
        } }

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
        item { SettingRow("元に戻す", "無効化したランチャーを有効に戻します", Icons.Rounded.Restore, enabled = ready && !busy, trailing = null) { vm.restore() } }

        header("見た目")
        item { SettingRow("テーマ", prefs.themeSeed.label, Icons.Rounded.Palette) { themeDialog = true } }
        item { SettingRow("背景", prefs.backgroundMode.label + if (prefs.backgroundMode == com.example.m3etvlauncher.data.BackgroundMode.Image) "（${prefs.backgroundUrl.ifBlank { "未設定" }}）" else "") { bgDialog = true } }
        item { SettingRow("ホームの並び", "行の並べ替えと表示・非表示") { vm.go(com.example.m3etvlauncher.core.Route.HomeLayout) } }
        item { SwitchRow("フォーカス時に動画プレビュー", checked = prefs.previewVideos) { v -> vm.updatePrefs { it.copy(previewVideos = v) } } }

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
        item { SettingRow("スクリーンセーバーを今すぐ開始", trailing = null, enabled = ready) { vm.shell("am start -n com.android.systemui/.Somnambulator", "開始") } }

        header("保護者向け")
        item { SettingRow("PIN", if (prefs.pin.isBlank()) "未設定（キッズプロフィールから出るときに使います）" else "設定済み", Icons.Rounded.Lock) { pinDialog = true } }

        header("バックアップ")
        item { SettingRow("設定をバックアップ", "ダウンロードフォルダに ${com.example.m3etvlauncher.core.Backup.FILE} を保存", trailing = null) {
            vm.runShell { com.example.m3etvlauncher.core.Backup.export(ctx, prefs) }
        } }
        item { SettingRow("バックアップから復元", "プロフィール・お気に入り・テーマなどを読み込みます", trailing = null) { restoreConfirm = true } }

        header("その他")
        item { SettingRow("初回ガイドをもう一度表示", trailing = null) { vm.updatePrefs { it.copy(onboardingDone = false) }; vm.replace(com.example.m3etvlauncher.core.Route.Onboarding) } }
    }

    if (confirm) ConfirmDialog(
        "標準ランチャーを無効化しますか？",
        "対象: ${selected.joinToString().ifEmpty { "なし（デフォルト設定のみ）" }}\n\nGoogle TV の launcherx を無効にすると、一部の設定画面への導線が使えなくなることがあります。" +
            "問題があれば「元に戻す」、または adb で `pm enable <パッケージ>` を実行してください。",
        onConfirm = { vm.takeOver(selected) }, onDismiss = { confirm = false },
    )
    if (themeDialog) ChoiceDialog("テーマ", ThemeSeed.entries, prefs.themeSeed, { it.label }, { s -> vm.updatePrefs { it.copy(themeSeed = s) } }, { themeDialog = false })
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
    if (bgUrlDialog) TextInputDialog("背景画像の URL", prefs.backgroundUrl, "https://…", onConfirm = { u ->
        vm.updatePrefs { it.copy(backgroundUrl = u.trim()) }
    }, onDismiss = { bgUrlDialog = false })
    if (restoreConfirm) ConfirmDialog("バックアップから復元しますか？", "今の設定は上書きされます。", "復元", onConfirm = {
        vm.runShell {
            val restored = com.example.m3etvlauncher.core.Backup.import(ctx)
            App.instance.prefs.update { restored.copy(history = it.history, onboardingDone = true) }
            "復元しました"
        }
    }, onDismiss = { restoreConfirm = false })
    if (urlDialog) TextInputDialog("写真の URL を追加", label = "https://…", onConfirm = { u ->
        if (u.startsWith("http")) vm.updatePrefs { it.copy(screensaverUrls = it.screensaverUrls + u.trim()) }
    }, onDismiss = { urlDialog = false })
}
