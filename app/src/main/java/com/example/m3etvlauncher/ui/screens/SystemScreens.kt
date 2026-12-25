package com.example.m3etvlauncher.ui.screens

import com.example.m3etvlauncher.ui.components.requestWhenReady
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.media.tv.TvView
import android.net.Uri
import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.TvOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SettingsInputHdmi
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.Profile
import com.example.m3etvlauncher.service.NotificationService
import com.example.m3etvlauncher.service.SleepTimerReceiver
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SliderRow
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NotificationsScreen(vm: LauncherViewModel) {
    val items by NotificationService.items.collectAsStateWithLifecycle()
    val connected by NotificationService.connected.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    SettingsPage("通知", onBack = { vm.back() }, subtitle = if (connected) "${items.size} 件" else "通知の読み取り権限がありません") {
        if (!connected) item {
            SettingRow("権限を付与", "Shizuku で通知へのアクセスを許可します", Icons.Rounded.Lock) {
                vm.runShell { com.example.m3etvlauncher.core.Privileges.grantAll(ctx).joinToString("\n") { "${it.first}: ${if (it.second) "OK" else "失敗"}" } }
            }
        }
        if (items.any { it.clearable }) item { SettingRow("すべて消去", icon = Icons.Rounded.ClearAll, trailing = null) { NotificationService.dismissAll() } }
        val group = vm.ui.value.prefs.groupNotifications
        val groups = if (group) items.groupBy { it.packageName }.toList() else listOf("" to items)
        groups.forEach { (pkg, list) ->
            if (group) {
                val app = vm.ui.value.all.firstOrNull { it.packageName == pkg }
                item(key = "g_$pkg") {
                    SettingRow("${app?.label ?: pkg}（${list.size} 件）", if (list.any { it.clearable }) "選ぶとこのアプリの通知をまとめて消去" else null,
                        Icons.Rounded.ClearAll, trailing = null) { list.filter { it.clearable }.forEach { NotificationService.dismiss(it.key) } }
                }
            }
            list.forEach { n ->
                item(key = n.key) {
                    val app = vm.ui.value.all.firstOrNull { it.packageName == n.packageName }
                    SettingRow(
                        n.title.ifBlank { app?.label ?: n.packageName },
                        "${n.text}\n${app?.label ?: n.packageName} ・ ${DateUtils.getRelativeTimeSpanString(n.time)}",
                        Icons.Rounded.Notifications,
                        trailing = if (n.clearable) ({ com.example.m3etvlauncher.ui.components.Icon(Icons.Rounded.Delete, "消去") }) else null,
                    ) {
                        runCatching { n.contentIntent?.send() }
                        if (n.clearable) NotificationService.dismiss(n.key)
                    }
                }
            }
        }
    }
}

@Composable
fun QuickSettingsScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    val scope = rememberCoroutineScope()
    var wifi by remember { mutableStateOf(false) }
    var bt by remember { mutableStateOf(false) }
    var timerDialog by remember { mutableStateOf(false) }
    val timerEnds by SleepTimerReceiver.endsAt.collectAsStateWithLifecycle()
    val remaining by produceState(0L, timerEnds) { while (timerEnds > 0) { value = (timerEnds - SystemClock.elapsedRealtime()) / 60_000 + 1; delay(10_000) } ; value = 0 }
    LaunchedEffect(Unit) {
        wifi = ShizukuManager.tryExec("settings get global wifi_on")?.out?.trim() == "1"
        bt = ShizukuManager.tryExec("settings get global bluetooth_on")?.out?.trim() == "1"
    }
    SettingsPage("クイック設定", onBack = { vm.back() }) {
        item {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
            SliderRow("音量", am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat(), 0f..max, (max - 1).toInt().coerceAtLeast(0), { it.toInt().toString() }) {
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }
            }
        }
        item { SwitchRow("Wi-Fi", checked = wifi, icon = Icons.Rounded.Wifi) { v -> wifi = v; scope.launch { ShizukuManager.tryExec("cmd wifi set-wifi-enabled ${if (v) "enabled" else "disabled"}") } } }
        item { SwitchRow("Bluetooth", checked = bt, icon = Icons.Rounded.Bluetooth) { v -> bt = v; scope.launch { ShizukuManager.tryExec("cmd bluetooth_manager ${if (v) "enable" else "disable"}") } } }
        item { SettingRow("スリープタイマー", if (remaining > 0) "あと約 $remaining 分" else "オフ", Icons.Rounded.Bedtime) { timerDialog = true } }
        item { SettingRow("画面オフ", "画面を消します（スリープ）", Icons.Rounded.TvOff, trailing = null) { vm.shell("input keyevent 223", "画面オフ") } }
        item { SettingRow("入力切替", icon = Icons.Rounded.SettingsInputHdmi) { vm.go(Route.Inputs) } }
        item { SettingRow("ネットワーク", icon = Icons.Rounded.Wifi) { vm.go(Route.Network) } }
        item { SettingRow("サウンド", icon = Icons.AutoMirrored.Rounded.VolumeUp) { vm.go(Route.Sound) } }
        item { SettingRow("すべての設定", icon = Icons.Rounded.Settings) { vm.go(Route.Settings) } }
    }
    if (timerDialog) ChoiceDialog("スリープタイマー（最後は音量を下げてから消えます）", listOf(0, SleepTimerReceiver.WHEN_MEDIA_ENDS, 15, 30, 60, 90, 120), null,
        { when (it) { 0 -> "オフ"; SleepTimerReceiver.WHEN_MEDIA_ENDS -> "見ている番組・動画が終わったら"; else -> "$it 分" } },
        onSelect = { SleepTimerReceiver.set(ctx, it) }, onDismiss = { timerDialog = false })
}

data class InputItem(val id: String, val label: String, val type: Int, val passthrough: Boolean)

private fun loadInputs(ctx: Context): List<InputItem> = runCatching {
    val tim = ctx.getSystemService(TvInputManager::class.java) ?: return emptyList()
    tim.tvInputList.filter { !it.isHidden(ctx) }.map {
        InputItem(it.id, it.loadCustomLabel(ctx)?.toString() ?: it.loadLabel(ctx).toString(), it.type, it.isPassthroughInput)
    }
}.getOrDefault(emptyList())

@Composable
fun InputsScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val inputs = remember { loadInputs(ctx) }
    val prefs = vm.ui.collectAsState().value.prefs
    var naming by remember { mutableStateOf<InputItem?>(null) }
    var iconFor by remember { mutableStateOf<InputItem?>(null) }
    var pick by remember { mutableStateOf(false) }
    SettingsPage("入力切替", onBack = { vm.back() }, subtitle = if (inputs.isEmpty()) "この端末には切り替えられる入力がありません" else null) {
        item(key = "guide") { SettingRow("番組表", "放送中と、このあとの番組", Icons.Rounded.LiveTv) { vm.go(Route.Guide) } }
        item(key = "hdmi_prompt") {
            com.example.m3etvlauncher.ui.components.SwitchRow("つないだら切り替えを提案", "HDMI機器の電源が入ったときに聞きます", prefs.hdmiPrompt) { v -> vm.updatePrefs { it.copy(hdmiPrompt = v) } }
        }
        if (inputs.isNotEmpty()) item(key = "rename") { SettingRow("名前とアイコンを変える", "例：HDMI 1 → ゲーム機", Icons.Rounded.SettingsInputHdmi) { pick = true } }
        inputs.forEach { i ->
            item(key = i.id) {
                SettingRow(
                    prefs.inputNames[i.id] ?: i.label,
                    when (i.type) { TvInputInfo.TYPE_HDMI -> "HDMI"; TvInputInfo.TYPE_TUNER -> "チューナー"; TvInputInfo.TYPE_COMPOSITE -> "コンポジット"; else -> "入力" } +
                        (if (prefs.inputNames[i.id] != null) "（${i.label}）" else ""),
                    INPUT_ICONS[prefs.inputIcons[i.id]] ?: if (i.type == TvInputInfo.TYPE_TUNER) Icons.Rounded.LiveTv else Icons.Rounded.SettingsInputHdmi,
                ) { vm.go(Route.LiveTv(i.id, i.passthrough)) }
            }
        }
    }
    if (pick) ChoiceDialog("どの入力？", inputs, null, { prefs.inputNames[it.id] ?: it.label },
        onSelect = { naming = it; pick = false }, onDismiss = { pick = false })
    naming?.let { i ->
        com.example.m3etvlauncher.ui.components.TextInputDialog("${i.label} の名前", prefs.inputNames[i.id] ?: i.label,
            onConfirm = { n -> vm.updatePrefs { it.copy(inputNames = if (n.isBlank() || n == i.label) it.inputNames - i.id else it.inputNames + (i.id to n)) }; iconFor = i },
            onDismiss = { naming = null })
    }
    iconFor?.let { i ->
        ChoiceDialog("アイコン", INPUT_ICONS.keys.toList(), prefs.inputIcons[i.id], { it },
            onSelect = { k -> vm.updatePrefs { it.copy(inputIcons = it.inputIcons + (i.id to k)) } }, onDismiss = { iconFor = null; naming = null })
    }
}

/** Icons a TV input can be given. */
val INPUT_ICONS = linkedMapOf(
    "ゲーム" to Icons.Rounded.SportsEsports, "映画" to Icons.Rounded.Movie, "音楽" to Icons.Rounded.MusicNote,
    "パソコン" to Icons.Rounded.Computer, "テレビ" to Icons.Rounded.LiveTv, "HDMI" to Icons.Rounded.SettingsInputHdmi,
)

/** Full-screen TvView tuned to a passthrough input or the tuner's channels; falls back to the system TV app. */
@Composable
fun LiveTvScreen(vm: LauncherViewModel, inputId: String, passthrough: Boolean, channelId: Long = -1) {
    val target: Uri = when { passthrough -> TvContract.buildChannelUriForPassthroughInput(inputId); channelId >= 0 -> TvContract.buildChannelUri(channelId); else -> TvContract.buildChannelsUriForInput(inputId) }
    val ctx = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black).focusable()) {
        AndroidView(factory = {
            TvView(it).apply {
                setCallback(object : TvView.TvInputCallback() {
                    override fun onConnectionFailed(inputId: String?) { failed = true }
                    override fun onDisconnected(inputId: String?) { failed = true }
                })
                runCatching { tune(inputId, target) }.onFailure { failed = true }
            }
        }, modifier = Modifier.fillMaxSize())
        if (failed) Text(
            "このアプリ内では表示できませんでした。システムの TV アプリで開きます…",
            color = Color.White, modifier = Modifier.align(Alignment.Center),
        )
    }
    LaunchedEffect(failed) {
        if (failed) {
            delay(1200)
            vm.launchIntent(Intent(Intent.ACTION_VIEW, target))
            vm.back()
        }
    }
}

@Composable
fun RecentsScreen(vm: LauncherViewModel) {
    val list by produceState<List<AppEntry>?>(null) { value = vm.recents() }
    SettingsPage("最近使ったアプリ", onBack = { vm.back() }, busy = list == null,
        subtitle = if (list?.isEmpty() == true) "使用状況の権限がないか、履歴がありません" else null) {
        list?.forEach { a ->
            item(key = a.packageName) {
                SettingRow(a.label, a.packageName, trailing = {
                    androidx.compose.foundation.Image(a.icon, null, Modifier.size(40.dp))
                }) { vm.launch(a.packageName) }
            }
        }
        item { SettingRow("すべてのアプリ", trailing = null) { vm.go(Route.AllApps) } }
        item { SettingRow("バックグラウンドのアプリをすべて停止", "Shizuku で最近のアプリを強制停止します", trailing = null) {
            vm.runShell {
                list.orEmpty().forEach { ShizukuManager.tryExec("am force-stop ${it.packageName}") }
                "最近のアプリを停止しました"
            }
        } }
    }
}

@Composable
fun ProfilesScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val prefs = ui.prefs
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    var newDialog by remember { mutableStateOf<Boolean?>(null) }   // value = kids?
    var editAllowed by remember { mutableStateOf<Profile?>(null) }
    var deleteP by remember { mutableStateOf<Profile?>(null) }
    var setPin by remember { mutableStateOf(false) }
    var limitFor by remember { mutableStateOf<Profile?>(null) }
    var appLimitFor by remember { mutableStateOf<Profile?>(null) }
    var appLimitApp by remember { mutableStateOf<AppEntry?>(null) }

    fun switchTo(p: Profile) { vm.updatePrefs { it.copy(currentProfileId = p.id) }; vm.home() }

    SettingsPage("プロフィール", onBack = { vm.back() }, subtitle = "現在: ${prefs.profile.name}") {
        prefs.profiles.forEach { p ->
            item(key = p.id) {
                SettingRow(p.name, if (p.kids) "キッズ ・ 許可したアプリ ${p.allowed.size} 個" else "通常", if (p.kids) Icons.Rounded.ChildCare else Icons.Rounded.Person,
                    trailing = if (p.id == prefs.currentProfileId) ({ Text("使用中", color = MaterialTheme.colorScheme.primary) }) else null) {
                    // leaving a kids profile requires the PIN
                    if (prefs.profile.kids && p.id != prefs.currentProfileId && !p.kids) pinFor = p else switchTo(p)
                }
            }
        }
        if (!prefs.profile.kids) {
            header("管理")
            item { SettingRow("プロフィールを追加", icon = Icons.Rounded.Add, trailing = null) { newDialog = false } }
            item { SettingRow("キッズ用プロフィールを追加", if (prefs.pin.isBlank()) "先に保護者用の PIN を設定します" else null, Icons.Rounded.ChildCare, trailing = null) {
                if (prefs.pin.isBlank()) setPin = true else newDialog = true
            } }
            prefs.profiles.filter { !it.kids }.forEach { p ->
                item(key = "auto" + p.id) {
                    val presets = listOf(-1 to -1, 6 to 18, 18 to 23, 22 to 7, 9 to 17, 7 to 9, 12 to 13, 20 to 22)
                    SettingRow("「${p.name}」に自動で切り替える時間", if (p.autoFrom < 0) "手動のみ" else "${p.autoFrom}:00〜${p.autoTo}:00", Icons.Rounded.Bedtime, trailing = null) {
                        val i = presets.indexOf(p.autoFrom to p.autoTo)
                        val (f, t) = presets[(i + 1) % presets.size]
                        vm.updatePrefs { pr -> pr.copy(profiles = pr.profiles.map { if (it.id == p.id) it.copy(autoFrom = f, autoTo = t) else it }) }
                    }
                }
                if (p.autoFrom >= 0) item(key = "days" + p.id) {
                    val presets = listOf(emptySet(), setOf(2, 3, 4, 5, 6), setOf(1, 7))
                    val names = listOf("毎日", "平日", "土日")
                    val i = presets.indexOf(p.autoDays).coerceAtLeast(0)
                    SettingRow("「${p.name}」に切り替える曜日", names[i], Icons.Rounded.Bedtime, trailing = null) {
                        val next = presets[(i + 1) % presets.size]
                        vm.updatePrefs { pr -> pr.copy(profiles = pr.profiles.map { if (it.id == p.id) it.copy(autoDays = next) else it }) }
                    }
                }
            }
            prefs.profiles.filter { it.kids }.forEach { p ->
                item(key = "allow" + p.id) { SettingRow("「${p.name}」で使えるアプリ", icon = Icons.Rounded.Edit) { editAllowed = p } }
                item(key = "applimit" + p.id) { SettingRow("「${p.name}」のアプリごとの時間", if (p.appLimits.isEmpty()) "なし" else p.appLimits.entries.joinToString("、") { (pkg, m) ->
                    (ui.all.firstOrNull { it.packageName == pkg }?.label ?: pkg) + " $m 分" }, Icons.Rounded.Bedtime) { appLimitFor = p } }
                item(key = "limit" + p.id) { SettingRow("「${p.name}」の 1 日の利用時間", if (p.dailyLimitMin <= 0) "制限なし" else "${p.dailyLimitMin} 分", Icons.Rounded.Bedtime) { limitFor = p } }
            }
            prefs.profiles.filter { it.id != "default" }.forEach { p ->
                item(key = "del" + p.id) { SettingRow("「${p.name}」を削除", icon = Icons.Rounded.Delete, trailing = null) { deleteP = p } }
            }
        }
    }

    pinFor?.let { target ->
        TextInputDialog("PIN を入力", label = "PIN", number = true, password = true,
            onConfirm = { if (it == prefs.pin) switchTo(target) }, onDismiss = { pinFor = null })
    }
    newDialog?.let { kids ->
        TextInputDialog(if (kids) "キッズ用プロフィールの名前" else "プロフィールの名前", label = "名前",
            onConfirm = { name -> if (name.isNotBlank()) vm.updatePrefs { it.copy(profiles = it.profiles + Profile(name = name, kids = kids)) } },
            onDismiss = { newDialog = null })
    }
    if (setPin) TextInputDialog("保護者用の PIN（4 桁以上）", label = "PIN", number = true, password = true,
        onConfirm = { pin -> if (pin.length >= 4) { vm.updatePrefs { it.copy(pin = pin) }; newDialog = true } },
        onDismiss = { setPin = false })
    limitFor?.let { p ->
        ChoiceDialog("1 日の利用時間", listOf(0, 30, 60, 90, 120, 180), p.dailyLimitMin, { if (it == 0) "制限なし" else "$it 分" }, { m ->
            vm.updatePrefs { pr -> pr.copy(profiles = pr.profiles.map { if (it.id == p.id) it.copy(dailyLimitMin = m) else it }) }
        }, { limitFor = null })
    }
    appLimitFor?.let { p ->
        val apps = ui.all.filter { it.packageName in p.allowed }
        if (appLimitApp == null) ChoiceDialog("時間を決めるアプリ", apps, null, { a -> a.label + (p.appLimits[a.packageName]?.let { "（$it 分）" } ?: "") },
            { appLimitApp = it }, { if (appLimitApp == null) appLimitFor = null })
    }
    appLimitApp?.let { a ->
        val p = appLimitFor
        if (p != null) ChoiceDialog("${a.label} の 1 日の時間", listOf(0, 15, 30, 45, 60, 90, 120), p.appLimits[a.packageName] ?: 0, { if (it == 0) "制限なし" else "$it 分" }, { m ->
            vm.updatePrefs { pr -> pr.copy(profiles = pr.profiles.map { if (it.id == p.id) it.copy(appLimits = if (m == 0) it.appLimits - a.packageName else it.appLimits + (a.packageName to m)) else it }) }
        }, { appLimitApp = null; appLimitFor = null })
    }
    deleteP?.let { p ->
        ConfirmDialog("「${p.name}」を削除しますか？", "お気に入りなどの設定も消えます。", "削除",
            onConfirm = { vm.updatePrefs { it.copy(profiles = it.profiles - p, currentProfileId = if (it.currentProfileId == p.id) "default" else it.currentProfileId) } },
            onDismiss = { deleteP = null })
    }
    editAllowed?.let { p -> AllowedAppsDialog(vm, p) { editAllowed = null } }
}

@Composable
private fun AllowedAppsDialog(vm: LauncherViewModel, p: Profile, onDismiss: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val current = ui.prefs.profiles.firstOrNull { it.id == p.id } ?: return
    com.example.m3etvlauncher.ui.components.M3EDialog(
        onDismissRequest = onDismiss,
        title = { Text("「${p.name}」で使えるアプリ") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn {
                ui.all.forEach { a ->
                    item(key = a.packageName) {
                        SwitchRow(a.label, checked = a.packageName in current.allowed) { on ->
                            vm.updatePrefs { pr ->
                                pr.copy(profiles = pr.profiles.map {
                                    if (it.id == p.id) it.copy(allowed = if (on) it.allowed + a.packageName else it.allowed - a.packageName) else it
                                })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("完了") } },
    )
}

@Composable
fun PowerMenuScreen(vm: LauncherViewModel) {
    var confirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    val focus = remember { FocusRequester() }
    SettingsPage("電源", onBack = { vm.back() }) {
        item { Box(Modifier.focusRequester(focus)) { SettingRow("画面オフ（スリープ）", icon = Icons.Rounded.DarkMode, trailing = null) { vm.shell("input keyevent 223", "スリープ") } } }
        item { SettingRow("再起動", icon = Icons.Rounded.RestartAlt, trailing = null) { confirm = "再起動しますか？" to "svc power reboot" } }
        item { SettingRow("電源を切る", icon = Icons.Rounded.PowerSettingsNew, trailing = null) { confirm = "電源を切りますか？" to "svc power shutdown" } }
        item { SettingRow("スリープタイマー", icon = Icons.Rounded.Bedtime) { vm.go(Route.QuickSettings) } }
    }
    confirm?.let { (title, cmd) -> ConfirmDialog(title, "Shizuku で実行します。", onConfirm = { vm.shell(cmd) }, onDismiss = { confirm = null }) }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
}

