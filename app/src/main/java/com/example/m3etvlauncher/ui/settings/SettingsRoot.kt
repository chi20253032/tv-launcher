package com.example.m3etvlauncher.ui.settings

import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.HealthAndSafety
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.shizuku.ShizukuState
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.header

@Composable
fun SettingsRootScreen(vm: LauncherViewModel) {
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    SettingsPage("設定", onBack = { vm.back() }) {
        if (shizuku != ShizukuState.Ready) item {
            SettingRow("Shizuku が使えません", "多くの設定は Shizuku が必要です。ランチャー設定から接続してください", Icons.Rounded.Warning) {
                vm.go(Route.LauncherSettings)
            }
        }
        header("ランチャー")
        item { SettingRow("設定を検索", "項目名で探して開きます", Icons.Rounded.Search) { vm.go(Route.SettingsSearch) } }
        item {
            val upd by vm.update.collectAsStateWithLifecycle()
            upd?.let { r -> SettingRow("新しいバージョン ${r.version} があります", "開いてダウンロード", Icons.Rounded.Dashboard) { vm.checkUpdateNow() } }
        }
        item { SettingRow("ランチャー設定", "テーマ・標準ランチャー・天気・TMDB・スクリーンセーバー", Icons.Rounded.Dashboard) { vm.go(Route.LauncherSettings) } }
        item { SettingRow("ホームの並び", "行の並べ替えと表示・非表示", Icons.Rounded.ViewAgenda) { vm.go(Route.HomeLayout) } }
        item { SettingRow("スマホリモコン", "同じ Wi-Fi のスマホからテレビを操作し、文字を打つ", Icons.Rounded.Phonelink) { vm.go(Route.Remote) } }
        item { SettingRow("自動化", "時刻やアプリをきっかけに、音量や画面を自動で変える", Icons.Rounded.AutoAwesome) { vm.go(Route.Automation) } }
        item { SettingRow("番組表", "放送中と、このあとの番組", Icons.Rounded.Tv) { vm.go(Route.Guide) } }
        item { SettingRow("ボタンの割り当て", "リモコンのボタンを覚えさせる・マクロ・サイドパネル", Icons.Rounded.SettingsRemote) { vm.go(Route.Learned) } }
        item { SettingRow("スマートホーム", "Home Assistant の照明やエアコンを操作", Icons.Rounded.Lightbulb) { vm.go(Route.SmartHome) } }
        item { SettingRow("テーマセット", "見た目を保存して切り替える・共有する", Icons.Rounded.Palette) { vm.go(Route.ThemeSets) } }
        item { SettingRow("自己診断", "うまく動かないときに調べて直します", Icons.Rounded.HealthAndSafety) { vm.go(Route.SelfCheck) } }
        item { SettingRow("プロフィール", icon = Icons.Rounded.Person) { vm.go(Route.Profiles) } }
        item { SettingRow("今日の利用時間", icon = Icons.Rounded.HourglassBottom) { vm.go(Route.Usage) } }
        item { SettingRow("変更履歴（元に戻す）", "ここで変えたシステム設定を戻せます", Icons.Rounded.History) { vm.go(Route.History) } }
        header("デバイス")
        item { SettingRow("ネットワークとインターネット", icon = Icons.Rounded.Wifi) { vm.go(Route.Network) } }
        item { SettingRow("Bluetooth とリモコン", icon = Icons.Rounded.Bluetooth) { vm.go(Route.Bluetooth) } }
        item { SettingRow("画面と映像", icon = Icons.Rounded.Tv) { vm.go(Route.Display) } }
        item { SettingRow("サウンド", icon = Icons.AutoMirrored.Rounded.VolumeUp) { vm.go(Route.Sound) } }
        item { SettingRow("アプリ", icon = Icons.Rounded.Apps) { vm.go(Route.Apps) } }
        item { SettingRow("ストレージ", icon = Icons.Rounded.Storage) { vm.go(Route.Storage) } }
        item { SettingRow("日付・時刻・言語", icon = Icons.Rounded.Language) { vm.go(Route.DateLanguage) } }
        item { SettingRow("キーボード", icon = Icons.Rounded.Keyboard) { vm.go(Route.Keyboard) } }
        item { SettingRow("ユーザー補助", icon = Icons.Rounded.Accessibility) { vm.go(Route.Accessibility) } }
        item { SettingRow("開発者向けオプション", icon = Icons.Rounded.Code) { vm.go(Route.Developer) } }
        item { SettingRow("デバイス情報", icon = Icons.Rounded.Info) { vm.go(Route.DeviceInfo) } }
        header("その他")
        item {
            SettingRow("標準の設定を開く", "メーカー独自の項目や、ここにない設定", Icons.AutoMirrored.Rounded.OpenInNew) {
                vm.launchIntent(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }
}
