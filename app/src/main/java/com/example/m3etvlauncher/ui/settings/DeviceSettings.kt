package com.example.m3etvlauncher.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SliderRow
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------- Network ----------------

private typealias WifiNet = com.example.m3etvlauncher.core.Parsers.WifiNet
private fun parseScan(out: String) = com.example.m3etvlauncher.core.Parsers.wifiScan(out)

@Composable
fun NetworkScreen(vm: LauncherViewModel) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var nets by remember { mutableStateOf<List<WifiNet>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var connectTo by remember { mutableStateOf<WifiNet?>(null) }
    var proxyDialog by remember { mutableStateOf(false) }
    val proxy = rememberSetting("global", "http_proxy", "プロキシ")
    val dnsMode = rememberSetting("global", "private_dns_mode", "プライベート DNS")
    val dnsHost = rememberSetting("global", "private_dns_specifier", "DNS ホスト名")
    var dnsDialog by remember { mutableStateOf(false) }
    var dnsHostDialog by remember { mutableStateOf(false) }
    var mac by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        mac = ShizukuManager.tryExec("ip link show wlan0 2>/dev/null; ip link show eth0 2>/dev/null")?.out.orEmpty()
            .lines().mapNotNull { Regex("link/ether ([0-9a-f:]{17})").find(it)?.groupValues?.get(1) }.joinToString(" / ")
    }

    suspend fun refresh() {
        scanning = true
        enabled = ShizukuManager.tryExec("settings get global wifi_on")?.out?.trim() == "1"
        status = ShizukuManager.tryExec("cmd wifi status")?.out?.lines()?.firstOrNull { "connected" in it.lowercase() || "SSID" in it }.orEmpty()
        ip = ShizukuManager.tryExec("ip -4 -o addr show | awk '{print \$2\" \"\$4}' | grep -v '^lo'")?.out.orEmpty()
        if (enabled) {
            ShizukuManager.tryExec("cmd wifi start-scan"); delay(3000)
            nets = parseScan(ShizukuManager.tryExec("cmd wifi list-scan-results")?.out.orEmpty())
        }
        scanning = false
    }
    LaunchedEffect(Unit) { refresh() }

    SettingsPage("ネットワーク", onBack = { vm.back() }, busy = scanning, subtitle = listOf(status, ip).filter { it.isNotBlank() }.joinToString("\n")) {
        item { SwitchRow("Wi-Fi", checked = enabled, icon = Icons.Rounded.Wifi) { v ->
            enabled = v; scope.launch { ShizukuManager.tryExec("cmd wifi set-wifi-enabled ${if (v) "enabled" else "disabled"}"); delay(1500); refresh() }
        } }
        item { SettingRow("再スキャン", icon = Icons.Rounded.Refresh, trailing = null) { scope.launch { refresh() } } }
        if (nets.isNotEmpty()) header("利用できるネットワーク")
        nets.forEach { n ->
            item(key = n.bssid) {
                SettingRow(n.ssid, "${signal(n.level)} ・ ${n.security.uppercase()}", if (n.secure) Icons.Rounded.Lock else Icons.Rounded.LockOpen) {
                    if (n.secure) connectTo = n else vm.shell("cmd wifi connect-network ${com.example.m3etvlauncher.core.Parsers.shQuote(n.ssid)} open", "${n.ssid} に接続")
                }
            }
        }
        header("詳細")
        item { SettingRow("保存済みネットワークを削除", "すべての保存済み Wi-Fi を削除します", trailing = null) {
            vm.runShell {
                val ids = com.example.m3etvlauncher.core.Parsers.networkIds(ShizukuManager.tryExec("cmd wifi list-networks")?.out.orEmpty())
                ids.forEach { ShizukuManager.tryExec("cmd wifi forget-network $it") }
                "${ids.size} 件削除しました"
            }
        } }
        item { SettingRow("プロキシ", proxy.value.value ?: "なし") { proxyDialog = true } }
        header("プライベート DNS")
        item { SettingRow("プライベート DNS", when (dnsMode.value.value) { "off" -> "オフ"; "hostname" -> "指定: ${dnsHost.value.value.orEmpty()}"; else -> "自動" }) { dnsDialog = true } }
        if (mac.isNotBlank()) item { SettingRow("MAC アドレス", mac, trailing = null) {} }
    }
    if (dnsDialog) ChoiceDialog("プライベート DNS", listOf("off", "opportunistic", "hostname"), dnsMode.value.value ?: "opportunistic",
        { when (it) { "off" -> "オフ"; "hostname" -> "ホスト名を指定…"; else -> "自動" } },
        { if (it == "hostname") dnsHostDialog = true else dnsMode.set(it) }, { dnsDialog = false })
    if (dnsHostDialog) TextInputDialog("DNS のホスト名", dnsHost.value.value.orEmpty(), "例: dns.google", onConfirm = { h ->
        if (h.isNotBlank()) { dnsHost.set(h.trim()); dnsMode.set("hostname") }
    }, onDismiss = { dnsHostDialog = false })
    connectTo?.let { n ->
        TextInputDialog("${n.ssid} のパスワード", label = "パスワード", password = true,
            onConfirm = { pw -> vm.shell("cmd wifi connect-network ${com.example.m3etvlauncher.core.Parsers.shQuote(n.ssid)} ${n.security} ${com.example.m3etvlauncher.core.Parsers.shQuote(pw)}", "${n.ssid} に接続") },
            onDismiss = { connectTo = null })
    }
    if (proxyDialog) TextInputDialog("プロキシ（host:port、空欄で解除）", proxy.value.value.orEmpty(), "host:port",
        onConfirm = { if (it.isBlank()) vm.shell("settings delete global http_proxy && settings put global http_proxy :0", "プロキシ解除") else proxy.set(it) },
        onDismiss = { proxyDialog = false })
}

private fun signal(rssi: Int) = when { rssi > -55 -> "電波: 強"; rssi > -70 -> "電波: 中"; else -> "電波: 弱" }

// ---------------- Bluetooth ----------------

@SuppressLint("MissingPermission")
@Composable
fun BluetoothScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val adapter: BluetoothAdapter? = remember { ctx.getSystemService(BluetoothManager::class.java)?.adapter }
    val found = remember { mutableStateListOf<BluetoothDevice>() }
    var tick by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hasPerm = android.os.Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED

    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        if (d != null && found.none { it.address == d.address }) found.add(d)
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> scanning = false
                    else -> tick++
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND); addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED); addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(r); adapter?.cancelDiscovery() } }
    }

    var unpair by remember { mutableStateOf<BluetoothDevice?>(null) }
    unpair?.let { d ->
        com.example.m3etvlauncher.ui.components.ConfirmDialog(
            "「${runCatching { d.name }.getOrNull() ?: d.address}」のペアリングを解除しますか？",
            "リモコンの場合、解除すると操作できなくなります。別のリモコンや入力手段があることを確認してください。", "解除",
            onConfirm = { runCatching { d.javaClass.getMethod("removeBond").invoke(d) }; tick++ },
            onDismiss = { unpair = null },
        )
    }
    val bonded = remember(tick, hasPerm) { if (hasPerm) runCatching { adapter?.bondedDevices?.toList() }.getOrNull().orEmpty() else emptyList() }
    SettingsPage("Bluetooth", onBack = { vm.back() }, busy = scanning,
        subtitle = if (adapter == null) "Bluetooth がありません" else if (!hasPerm) "権限がありません。ランチャー設定で「権限をまとめて付与」を実行してください" else null) {
        if (adapter == null) return@SettingsPage
        item { SwitchRow("Bluetooth", checked = adapter.isEnabled, icon = Icons.Rounded.Bluetooth) { v ->
            scope.launch { ShizukuManager.tryExec("cmd bluetooth_manager ${if (v) "enable" else "disable"}"); delay(1500); tick++ }
        } }
        if (bonded.isNotEmpty()) header("ペアリング済み")
        bonded.forEach { d ->
            item(key = "b" + d.address) {
                val battery = runCatching { d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int }.getOrDefault(-1)
                SettingRow(runCatching { d.name }.getOrNull() ?: d.address, listOfNotNull(d.address, battery.takeIf { it >= 0 }?.let { "電池 $it%" }).joinToString(" ・ "), trailing = null) {
                    unpair = d
                }
            }
        }
        header("新しいデバイス")
        item { SettingRow(if (scanning) "検索中…" else "デバイスを検索", "リモコン・ゲームパッド・イヤホンなどをペアリングモードにしてください", Icons.Rounded.BluetoothSearching, trailing = null) {
            found.clear(); scanning = runCatching { adapter.startDiscovery() }.getOrDefault(false)
        } }
        found.filter { f -> bonded.none { it.address == f.address } }.forEach { d ->
            item(key = "f" + d.address) { SettingRow(runCatching { d.name }.getOrNull() ?: d.address, "選択してペアリング", trailing = null) { runCatching { d.createBond() } } }
        }
    }
}

// ---------------- Display ----------------

@Composable
fun DisplayScreen(vm: LauncherViewModel) {
    val timeout = rememberSetting("system", "screen_off_timeout", "画面オフまでの時間")
    val font = rememberSetting("system", "font_scale", "文字サイズ")
    val stayOn = rememberSetting("global", "stay_on_while_plugged_in", "常に画面オン")
    val ssDelay = rememberSetting("secure", "sleep_timeout", "スリープまでの時間")
    val matchRate = rememberSetting("secure", "match_content_frame_rate", "フレームレートを合わせる")
    val cec = rememberSetting("global", "hdmi_control_enabled", "HDMI-CEC")
    val cecOff = rememberSetting("global", "hdmi_control_auto_device_off_enabled", "テレビと一緒にオフ")
    val cecWake = rememberSetting("global", "hdmi_control_auto_wakeup_enabled", "テレビも起動")
    var rateDialog by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf("") }
    var density by remember { mutableStateOf("") }
    var timeoutDialog by remember { mutableStateOf(false) }
    var ssDialog by remember { mutableStateOf(false) }
    var sizeDialog by remember { mutableStateOf(false) }
    var densityDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        size = ShizukuManager.tryExec("wm size")?.out.orEmpty()
        density = ShizukuManager.tryExec("wm density")?.out.orEmpty()
    }
    val signal = androidx.compose.runtime.produceState("", Unit) { value = displaySignal(com.example.m3etvlauncher.core.App.instance) }.value
    SettingsPage("画面と映像", onBack = { vm.back() }) {
        if (signal.isNotBlank()) item(key = "signal") { SettingRow("今の出力", signal, trailing = null) {} }
        item { SettingRow("画面オフ / スクリーンセーバーまで", fmtMs(timeout.value.value)) { timeoutDialog = true } }
        item { SettingRow("スリープまでの時間", fmtMs(ssDelay.value.value)) { ssDialog = true } }
        item { SwitchRow("電源接続中は常に画面オン", checked = stayOn.int(0) != 0) { stayOn.set(if (it) "7" else "0") } }
        item { SliderRow("文字サイズ", font.float(1f), 0.85f..1.3f, 8, { "%.2f×".format(it) }) { font.set("%.2f".format(it)) } }
        header("解像度（上級者向け）")
        item { SettingRow("画面サイズ", size.replace("\n", " / ")) { sizeDialog = true } }
        item { SettingRow("表示密度（DPI）", density.replace("\n", " / ")) { densityDialog = true } }
        item { SettingRow("解像度と密度をリセット", trailing = null) { vm.shell("wm size reset && wm density reset", "リセット") } }
        header("映像")
        item { SettingRow("フレームレートを動画に合わせる", when (matchRate.value.value) { "0" -> "しない"; "2" -> "常に"; "1" -> "途切れない場合のみ"; else -> "端末の標準" }) { rateDialog = true } }
        if (cec.value.value != null) {
            header("HDMI-CEC（テレビとの連動）")
            item { SwitchRow("HDMI-CEC", "テレビのリモコンで操作・電源連動", checked = cec.bool) { cec.set(if (it) "1" else "0") } }
            if (cecOff.value.value != null) item { SwitchRow("テレビの電源と一緒にオフ", checked = cecOff.bool, enabled = cec.bool) { cecOff.set(if (it) "1" else "0") } }
            if (cecWake.value.value != null) item { SwitchRow("この端末の起動でテレビもオン", checked = cecWake.bool, enabled = cec.bool) { cecWake.set(if (it) "1" else "0") } }
        }
        item { SettingRow("HDR・画質モード", "メーカー依存のため標準の設定を開きます") {
            vm.launchIntent(Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS))
        } }
    }
    if (rateDialog) ChoiceDialog("フレームレートを動画に合わせる", listOf("1", "2", "0"), matchRate.value.value,
        { when (it) { "0" -> "しない"; "2" -> "常に（切り替え時に一瞬暗くなります）"; else -> "途切れない場合のみ" } }, { matchRate.set(it) }, { rateDialog = false })
    if (timeoutDialog) ChoiceDialog("画面オフまで", listOf(300_000, 900_000, 1_800_000, 3_600_000, 14_400_000, Int.MAX_VALUE), timeout.value.value?.toIntOrNull(),
        { fmtMs(it.toString()) }, { timeout.set(it.toString()) }, { timeoutDialog = false })
    if (ssDialog) ChoiceDialog("スリープまで", listOf(1_800_000, 3_600_000, 7_200_000, 14_400_000, Int.MAX_VALUE), ssDelay.value.value?.toIntOrNull(),
        { fmtMs(it.toString()) }, { ssDelay.set(it.toString()) }, { ssDialog = false })
    if (sizeDialog) TextInputDialog("画面サイズ（例: 1920x1080）", label = "幅x高さ", onConfirm = { if (Regex("""\d+x\d+""").matches(it)) vm.shell("wm size $it", "画面サイズ") }, onDismiss = { sizeDialog = false })
    if (densityDialog) TextInputDialog("表示密度（例: 320）", label = "DPI", number = true, onConfirm = { it.toIntOrNull()?.let { d -> vm.shell("wm density $d", "表示密度") } }, onDismiss = { densityDialog = false })
}

private fun fmtMs(v: String?): String {
    val ms = v?.toLongOrNull() ?: return "不明"
    if (ms >= Int.MAX_VALUE) return "しない"
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} 時間" else "$min 分"
}

// ---------------- Sound ----------------

@Composable
fun SoundScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    val effects = rememberSetting("system", "sound_effects_enabled", "システム音")
    val surround = rememberSetting("global", "encoded_surround_output", "サラウンド出力")
    val outputs = remember { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { outName(it) }.distinct() }
    var surroundDialog by remember { mutableStateOf(false) }
    SettingsPage("サウンド", onBack = { vm.back() }) {
        listOf(AudioManager.STREAM_MUSIC to "メディア", AudioManager.STREAM_SYSTEM to "システム", AudioManager.STREAM_NOTIFICATION to "通知").forEach { (s, label) ->
            item(key = label) {
                val max = am.getStreamMaxVolume(s).toFloat()
                SliderRow("$label の音量", am.getStreamVolume(s).toFloat(), 0f..max, (max - 1).toInt().coerceAtLeast(0), { it.toInt().toString() }) {
                    runCatching { am.setStreamVolume(s, it.toInt(), 0) }
                }
            }
        }
        item { SwitchRow("操作音", checked = effects.bool) { effects.set(if (it) "1" else "0") } }
        item { SettingRow("サラウンド出力", when (surround.value.value) { "1" -> "なし（PCM）"; "2" -> "常に"; "3" -> "手動"; else -> "自動" }) { surroundDialog = true } }
        header("出力先")
        outputs.forEach { o -> item(key = "o$o") { SettingRow(o, trailing = null) {} } }
    }
    if (surroundDialog) ChoiceDialog("サラウンド出力", listOf("0", "1", "2"), surround.value.value,
        { when (it) { "1" -> "なし（PCM）"; "2" -> "常に"; else -> "自動" } }, { surround.set(it) }, { surroundDialog = false })
}

private fun outName(d: AudioDeviceInfo) = when (d.type) {
    AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI（${d.productName}）"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth（${d.productName}）"
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "内蔵スピーカー"
    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB（${d.productName}）"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "ヘッドホン"
    else -> d.productName.toString()
}


/** What the TV is outputting now: resolution, refresh rate, HDR formats the display supports, and the audio route. */
fun displaySignal(ctx: android.content.Context): String = runCatching {
    val dm = ctx.getSystemService(android.hardware.display.DisplayManager::class.java)
    val d = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)
    val mode = d.mode
    val hdr = (d.hdrCapabilities?.supportedHdrTypes ?: IntArray(0)).map {
        when (it) { 1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> "HDR($it)" }
    }
    val am = ctx.getSystemService(android.media.AudioManager::class.java)
    val out = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).map {
        when (it.type) {
            android.media.AudioDeviceInfo.TYPE_HDMI -> "HDMI"; android.media.AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
            android.media.AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"; android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
            android.media.AudioDeviceInfo.TYPE_USB_DEVICE, android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
            android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "本体スピーカー"; else -> null
        }
    }.filterNotNull().distinct()
    buildString {
        append("${mode.physicalWidth}×${mode.physicalHeight} ・ ${"%.0f".format(mode.refreshRate)}Hz")
        append(" ・ HDR: ").append(if (hdr.isEmpty()) "なし" else hdr.joinToString("/"))
        if (out.isNotEmpty()) append(" ・ 音声: ").append(out.joinToString("/"))
    }
}.getOrDefault("")
