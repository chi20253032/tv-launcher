package com.example.m3etvlauncher.ui.settings

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.text.format.Formatter
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.core.Privileges
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SliderRow
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ---------------- Apps ----------------

@Composable
fun AppsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var showSystem by remember { mutableStateOf(false) }
    val disabled by produceState<List<String>>(emptyList()) {
        value = ShizukuManager.tryExec("pm list packages -d")?.out?.lines()?.map { it.removePrefix("package:").trim() }?.filter { it.isNotBlank() }.orEmpty()
    }
    val system by produceState<List<Pair<String, String>>>(emptyList(), showSystem) {
        value = if (!showSystem) emptyList() else withContext(Dispatchers.IO) {
            ctx.packageManager.getInstalledApplications(0)
                .filter { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 }
                .map { it.packageName to ctx.packageManager.getApplicationLabel(it).toString() }.sortedBy { it.second }
        }
    }
    SettingsPage("アプリ", onBack = { vm.back() }, subtitle = "${ui.all.size} 個のアプリ") {
        ui.all.forEach { a ->
            item(key = a.packageName) {
                SettingRow(a.label, a.packageName, trailing = { Image(a.icon, null, Modifier.size(40.dp)) }) { vm.go(Route.AppInfo(a.packageName)) }
            }
        }
        if (disabled.isNotEmpty()) header("凍結中（無効）のアプリ")
        disabled.forEach { pkg ->
            item(key = "d$pkg") { SettingRow(pkg, "選択すると有効に戻します", Icons.Rounded.Block, trailing = null) { vm.shell("pm enable $pkg", "$pkg を有効化") } }
        }
        header("システムアプリ")
        item { SwitchRow("システムアプリを表示", checked = showSystem) { showSystem = it } }
        system.forEach { (pkg, label) -> item(key = "s$pkg") { SettingRow(label, pkg) { vm.go(Route.AppInfo(pkg)) } } }
    }
}

data class AppDetails(
    val label: String, val version: String, val installed: Long, val updated: Long,
    val enabled: Boolean, val system: Boolean,
    val appBytes: Long, val dataBytes: Long, val cacheBytes: Long,
    val permissions: List<Pair<String, Boolean>>, // runtime permission -> granted
)

private suspend fun loadDetails(ctx: Context, pkg: String): AppDetails? = withContext(Dispatchers.IO) {
    runCatching {
        val pm = ctx.packageManager
        val pi: PackageInfo = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS or com.example.m3etvlauncher.shizuku.LauncherSwitcher.ANY_STATE)
        val ai = pi.applicationInfo!!
        val stats = runCatching {
            ctx.getSystemService(StorageStatsManager::class.java).queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, android.os.Process.myUserHandle())
        }.getOrNull()
        val perms = pi.requestedPermissions.orEmpty().mapIndexedNotNull { i, name ->
            val info = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull() ?: return@mapIndexedNotNull null
            @Suppress("DEPRECATION")
            if (info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE != PermissionInfo.PROTECTION_DANGEROUS) return@mapIndexedNotNull null
            name to ((pi.requestedPermissionsFlags?.get(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0)
        }
        AppDetails(
            pm.getApplicationLabel(ai).toString(), pi.versionName ?: "", pi.firstInstallTime, pi.lastUpdateTime,
            ai.enabled, ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0,
            stats?.appBytes ?: 0, stats?.dataBytes ?: 0, stats?.cacheBytes ?: 0, perms,
        )
    }.getOrNull()
}

@Composable
fun AppInfoScreen(vm: LauncherViewModel, pkg: String) {
    val ctx = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    var notFound by remember { mutableStateOf(false) }
    val d by produceState<AppDetails?>(null, reload) { value = loadDetails(ctx, pkg).also { notFound = it == null } }
    var confirm by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val log by vm.log.collectAsStateWithLifecycle()
    LaunchedEffect(log) { reload++ }
    val df = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.JAPAN) }
    val perms by produceState(emptyMap<String, Boolean>(), reload) {
        value = com.example.m3etvlauncher.core.Parsers.runtimePermissions(ShizukuManager.tryExec("dumpsys package $pkg")?.out.orEmpty())
    }
    fun size(b: Long) = Formatter.formatShortFileSize(ctx, b)

    SettingsPage(d?.label ?: pkg, onBack = { vm.back() }, busy = d == null && !notFound,
        subtitle = if (notFound) "このアプリは見つかりません（アンインストール済みの可能性があります）" else d?.let { "$pkg\nバージョン ${it.version}\nインストール ${df.format(Date(it.installed))} ・ 更新 ${df.format(Date(it.updated))}" }) {
        val info = d ?: run {
            if (notFound) item { SettingRow("戻る", trailing = null) { vm.back() } }
            return@SettingsPage
        }
        item { SettingRow("開く", icon = Icons.Rounded.PlayArrow, trailing = null) { vm.launch(pkg) } }
        item { SettingRow("強制停止", icon = Icons.Rounded.StopCircle, trailing = null) { vm.shell("am force-stop $pkg", "強制停止") } }
        header("ストレージ")
        item { SettingRow("アプリ ${size(info.appBytes)} ・ データ ${size(info.dataBytes)} ・ キャッシュ ${size(info.cacheBytes)}", trailing = null, enabled = false) {} }
        item { SettingRow("キャッシュを削除", icon = Icons.Rounded.CleaningServices, trailing = null) {
            vm.shell("pm clear --cache-only $pkg 2>/dev/null || pm trim-caches 999G", "キャッシュ削除")
        } }
        item { SettingRow("データを削除", "ログイン情報や設定も消えます", Icons.Rounded.DeleteForever, trailing = null) { confirm = Triple("データを削除しますか？", "pm clear $pkg", "データ削除") } }
        if (info.permissions.isNotEmpty()) header("権限")
        info.permissions.forEach { (perm, granted) ->
            item(key = perm) {
                SwitchRow(perm.substringAfterLast('.'), perm, checked = granted) { on ->
                    vm.shell("pm ${if (on) "grant" else "revoke"} $pkg $perm", perm.substringAfterLast('.'))
                }
            }
        }
        header("管理")
        item { SwitchRow("有効", if (info.enabled) "オフにするとアプリを凍結します" else "凍結中", checked = info.enabled) { on ->
            vm.shell(if (on) "pm enable $pkg" else "pm disable-user --user 0 $pkg", if (on) "有効化" else "凍結")
        } }
        if (perms.isNotEmpty()) {
            header("権限")
            perms.forEach { (perm, granted) ->
                item(key = "perm_$perm") {
                    SwitchRow(com.example.m3etvlauncher.core.Parsers.permissionLabel(perm), perm, checked = granted) { on ->
                        vm.shell("pm ${if (on) "grant" else "revoke"} $pkg $perm", if (on) "権限を許可" else "権限を取り消し")
                    }
                }
            }
        }
        item {
            SettingRow(if (info.system) "アップデートをアンインストール / このユーザーから削除" else "アンインストール", icon = Icons.Rounded.Delete, trailing = null) {
                confirm = Triple("${info.label} をアンインストールしますか？", if (info.system) "pm uninstall -k --user 0 $pkg" else "pm uninstall $pkg", "アンインストール")
            }
        }
    }
    confirm?.let { (t, cmd, label) ->
        ConfirmDialog(t, "Shizuku で実行します。", label, onConfirm = {
            vm.shell(cmd, label); if (cmd.startsWith("pm uninstall")) vm.back()
        }, onDismiss = { confirm = null })
    }
}

// ---------------- Storage ----------------

@Composable
fun StorageScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val stat = remember { StatFs(Environment.getDataDirectory().path) }
    val total = stat.totalBytes; val free = stat.availableBytes
    val sizes by produceState<List<Pair<String, Long>>?>(null, ui.all) {
        value = withContext(Dispatchers.IO) {
            val ssm = ctx.getSystemService(StorageStatsManager::class.java)
            ui.all.mapNotNull { a ->
                runCatching {
                    val s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, android.os.Process.myUserHandle())
                    a.label to (s.appBytes + s.dataBytes + s.cacheBytes)
                }.getOrNull()
            }.sortedByDescending { it.second }
        }
    }
    fun f(b: Long) = Formatter.formatShortFileSize(ctx, b)
    SettingsPage("ストレージ", onBack = { vm.back() }, busy = sizes == null, subtitle = "使用 ${f(total - free)} / 全体 ${f(total)}\n空き ${f(free)}") {
        item { UsageMeter((total - free).toFloat() / total) }
        item { SettingRow("すべてのアプリのキャッシュを削除", icon = Icons.Rounded.CleaningServices, trailing = null) { vm.shell("pm trim-caches 999G", "キャッシュ削除") } }
        if (sizes?.isEmpty() == true) item { SettingRow("アプリごとの容量を見るには使用状況の権限が必要です", "ランチャー設定 → 権限をまとめて付与", trailing = null) { vm.go(Route.LauncherSettings) } }
        sizes?.forEach { (label, bytes) -> item(key = label) { SettingRow(label, f(bytes), trailing = null) {} } }
    }
}

// ---------------- Date, time, language ----------------

@Composable
fun DateLanguageScreen(vm: LauncherViewModel) {
    val autoTime = rememberSetting("global", "auto_time", "自動で時刻を設定")
    val autoZone = rememberSetting("global", "auto_time_zone", "自動でタイムゾーン")
    val h24 = rememberSetting("system", "time_12_24", "24 時間表示")
    var zoneDialog by remember { mutableStateOf(false) }
    var langDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val zones = remember { listOf("Asia/Tokyo", "Asia/Seoul", "Asia/Shanghai", "Asia/Singapore", "Europe/London", "Europe/Paris", "America/New_York", "America/Los_Angeles", "UTC") }
    val langs = remember { listOf("ja-JP" to "日本語", "en-US" to "English (US)", "en-GB" to "English (UK)", "ko-KR" to "한국어", "zh-CN" to "简体中文", "zh-TW" to "繁體中文", "fr-FR" to "Français", "de-DE" to "Deutsch", "es-ES" to "Español") }
    SettingsPage("日付・時刻・言語", onBack = { vm.back() }, subtitle = DateFormat.getDateTimeInstance().format(Date())) {
        item { SwitchRow("ネットワークの時刻を使う", checked = autoTime.bool) { autoTime.set(if (it) "1" else "0") } }
        item { SwitchRow("タイムゾーンを自動設定", checked = autoZone.bool) { autoZone.set(if (it) "1" else "0") } }
        item { SettingRow("タイムゾーン", TimeZone.getDefault().id, enabled = !autoZone.bool) { zoneDialog = true } }
        item { SwitchRow("24 時間表示", checked = h24.value.value != "12") { h24.set(if (it) "24" else "12") } }
        header("言語")
        item { SettingRow("システムの言語", Locale.getDefault().displayName) { langDialog = true } }
    }
    if (zoneDialog) ChoiceDialog("タイムゾーン", zones, TimeZone.getDefault().id, { it }, { z ->
        vm.runShell { val e = ShizukuManager.setTimeZone(z); if (e.isBlank()) "タイムゾーンを $z にしました" else "タイムゾーン変更失敗: $e" }
    }, { zoneDialog = false })
    if (langDialog) ChoiceDialog("システムの言語", langs, langs.firstOrNull { it.first.startsWith(Locale.getDefault().language) }, { it.second }, { (tag, _) ->
        vm.runShell { val e = ShizukuManager.setLocales(tag); if (e.isBlank()) "言語を変更しました" else "失敗: $e" }
    }, { langDialog = false })
}

// ---------------- Accessibility ----------------

@Composable
fun AccessibilityScreen(vm: LauncherViewModel) {
    val captions = rememberSetting("secure", "accessibility_captioning_enabled", "字幕")
    val contrast = rememberSetting("secure", "high_text_contrast_enabled", "高コントラストテキスト")
    val invert = rememberSetting("secure", "accessibility_display_inversion_enabled", "色反転")
    val daltonizer = rememberSetting("secure", "accessibility_display_daltonizer_enabled", "色補正")
    val anim = rememberSetting("global", "animator_duration_scale", "アニメーション")
    val font = rememberSetting("system", "font_scale", "文字サイズ")
    SettingsPage("ユーザー補助", onBack = { vm.back() }) {
        item { SwitchRow("字幕", checked = captions.bool) { captions.set(if (it) "1" else "0") } }
        item { SwitchRow("高コントラストテキスト", checked = contrast.bool) { contrast.set(if (it) "1" else "0") } }
        item { SwitchRow("色反転", checked = invert.bool) { invert.set(if (it) "1" else "0") } }
        item { SwitchRow("色補正（色覚サポート）", checked = daltonizer.bool) { daltonizer.set(if (it) "1" else "0") } }
        item { SwitchRow("アニメーションを減らす", checked = anim.value.value == "0" || anim.value.value == "0.0") { anim.set(if (it) "0" else "1") } }
        item { SliderRow("文字サイズ", font.float(1f), 0.85f..1.5f, 12, { "%.2f×".format(it) }) { font.set("%.2f".format(it)) } }
        item { SettingRow("ナレーション（TalkBack）など", "標準のユーザー補助設定を開きます") {
            vm.launchIntent(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } }
    }
}

// ---------------- Developer ----------------

@Composable
fun DeveloperScreen(vm: LauncherViewModel) {
    val adb = rememberSetting("global", "adb_enabled", "USB / ADB デバッグ")
    val wadb = rememberSetting("global", "adb_wifi_enabled", "ワイヤレスデバッグ")
    val win = rememberSetting("global", "window_animation_scale", "ウィンドウアニメ")
    val tr = rememberSetting("global", "transition_animation_scale", "トランジションアニメ")
    val an = rememberSetting("global", "animator_duration_scale", "アニメーター")
    val finish = rememberSetting("global", "always_finish_activities", "アクティビティを保持しない")
    val stay = rememberSetting("global", "stay_on_while_plugged_in", "スリープモードにしない")
    var limitDialog by remember { mutableStateOf(false) }
    SettingsPage("開発者向け", onBack = { vm.back() }, subtitle = "変更は「変更履歴」から元に戻せます") {
        item { SwitchRow("ADB デバッグ", checked = adb.bool) { adb.set(if (it) "1" else "0") } }
        item { SwitchRow("ワイヤレスデバッグ", "Shizuku の起動に使います", checked = wadb.bool) { wadb.set(if (it) "1" else "0") } }
        listOf(win, tr, an).forEach { s ->
            item(key = s.key) { SliderRow(s.label, s.float(1f), 0f..2f, 3, { if (it == 0f) "オフ" else "%.1f×".format(it) }) { s.set("%.1f".format(it)) } }
        }
        item { SwitchRow("アクティビティを保持しない", checked = finish.bool) { finish.set(if (it) "1" else "0") } }
        item { SwitchRow("充電中は画面をオンのまま", checked = stay.int(0) != 0) { stay.set(if (it) "7" else "0") } }
        item { SettingRow("バックグラウンドプロセスの上限", "メモリが少ない機種の軽量化") { limitDialog = true } }
    }
    if (limitDialog) ChoiceDialog("バックグラウンドプロセスの上限", listOf(-1, 0, 1, 2, 4), null, { if (it < 0) "標準" else "最大 $it 個" },
        { vm.shell(if (it < 0) "settings delete global background_process_limit; am set-process-limit -1" else "am set-process-limit $it", "プロセス上限") }, { limitDialog = false })
}

// ---------------- Device info ----------------

@Composable
fun DeviceInfoScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val mem = remember {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    }
    val upMin = SystemClock.elapsedRealtime() / 60_000
    val rows = listOf(
        "機種" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "デバイス名" to (android.provider.Settings.Global.getString(ctx.contentResolver, "device_name") ?: Build.DEVICE),
        "Android" to "${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）",
        "セキュリティパッチ" to Build.VERSION.SECURITY_PATCH,
        "ビルド" to Build.DISPLAY,
        "メモリ" to "${Formatter.formatShortFileSize(ctx, mem.availMem)} 空き / ${Formatter.formatShortFileSize(ctx, mem.totalMem)}",
        "稼働時間" to "${upMin / 1440} 日 ${upMin / 60 % 24} 時間 ${upMin % 60} 分",
        "ランチャー" to "M3E Launcher ${runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()}",
        "ランチャーの署名 SHA-256" to com.example.m3etvlauncher.core.Signing.sha256(ctx),
    )
    var nameDialog by remember { mutableStateOf(false) }
    SettingsPage("デバイス情報", onBack = { vm.back() }) {
        item { SettingRow("デバイス名を変更", "Cast や Bluetooth で表示される名前") { nameDialog = true } }
        rows.forEach { (k, v) -> item(key = k) { SettingRow(k, v, trailing = null) {} } }
        header("操作")
        item { SettingRow("再起動", trailing = null) { vm.go(Route.PowerMenu) } }
        item { SettingRow("システムアップデート / 法的情報", "標準の画面を開きます") {
            vm.launchIntent(android.content.Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS))
        } }
    }
    if (nameDialog) TextInputDialog("デバイス名", rows.first { it.first == "デバイス名" }.second, "名前", onConfirm = { n ->
        if (n.isNotBlank()) vm.runShell {
            App.instance.settings.put("global", "device_name", n, "デバイス名")
            ShizukuManager.tryExec("settings put secure bluetooth_name ${com.example.m3etvlauncher.core.Parsers.shQuote(n)}")
            "デバイス名を「$n」にしました"
        }
    }, onDismiss = { nameDialog = false })
}

// ---------------- History ----------------

@Composable
fun HistoryScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    SettingsPage("変更履歴", onBack = { vm.back() }, subtitle = "選択すると変更前の値に戻します") {
        if (ui.prefs.history.isEmpty()) item { SettingRow("履歴はありません", trailing = null, enabled = false) {} }
        ui.prefs.history.forEach { e ->
            item(key = "${e.time}${e.key}") {
                SettingRow(e.label, "${e.oldValue ?: "未設定"} → ${e.newValue} ・ ${df.format(Date(e.time))}\n${e.namespace}/${e.key}", Icons.AutoMirrored.Rounded.Undo, trailing = null) {
                    scope.launch { App.instance.settings.revert(e) }
                }
            }
        }
    }
}

// ---------------- Keyboard ----------------

@Composable
fun KeyboardScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val imm = remember { ctx.getSystemService(InputMethodManager::class.java) }
    val current = rememberSetting("secure", "default_input_method", "キーボード")
    val enabled = remember(current.value.value) { imm.enabledInputMethodList }
    SettingsPage("キーボード", onBack = { vm.back() }, subtitle = "現在: ${enabled.firstOrNull { it.id == current.value.value }?.loadLabel(ctx.packageManager) ?: current.value.value ?: "不明"}") {
        item { SettingRow("M3E キーボードを使う", "漢字変換つき。テレビはリモコン、スマホはフリック入力", Icons.Rounded.Keyboard, trailing = null) {
            vm.runShell {
                when (val err = Privileges.enableKeyboard(ctx)) {
                    null -> { current.value.value = Privileges.imeId(ctx); "M3E キーボードに切り替えました" }
                    else -> "切り替えに失敗: $err（下の「システムのキーボード設定」からも有効にできます）"
                }
            }
        } }
        item { SettingRow("システムのキーボード設定", "Shizuku なしで M3E キーボードを有効にする", Icons.Rounded.Keyboard) {
            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { imm.showInputMethodPicker() }
        } }
        item { SettingRow("キーボードを選ぶ", "有効なキーボードから切り替え", Icons.Rounded.Keyboard) { imm.showInputMethodPicker() } }
        item {
            val sp = ctx.getSharedPreferences("ime", android.content.Context.MODE_PRIVATE)
            var on by remember { mutableStateOf(sp.getBoolean("clips", true)) }
            SwitchRow("コピー履歴を使う", "コピーした文字をキーボードに 1 時間だけ残します。パスワードは残しません", on) { on = it; sp.edit().putBoolean("clips", it).apply() }
        }
        item { SettingRow("単語の登録", "名前など、変換に出したい言葉を追加します", Icons.Rounded.Keyboard) { vm.go(com.example.m3etvlauncher.core.Route.UserWords) } }
        item { SettingRow("変換の学習を消す", "選んだ漢字の記録を消します。記録は端末の外に出ません", Icons.Rounded.Keyboard, trailing = null) {
            vm.runShell { com.example.m3etvlauncher.core.ImeDictionary.forget(ctx); "変換の学習を消しました" }
        } }
        header("有効なキーボード")
        enabled.forEach { im ->
            item(key = im.id) {
                SettingRow(im.loadLabel(ctx.packageManager).toString(), im.id,
                    trailing = if (im.id == current.value.value) ({ com.example.m3etvlauncher.ui.components.Icon(Icons.Rounded.CheckCircle, null) }) else null) {
                    // Choosing another keyboard also stops "keep our keyboard" from switching back.
                    ctx.getSharedPreferences("keep", android.content.Context.MODE_PRIVATE).edit().putBoolean("keyboard", im.packageName == ctx.packageName).apply()
                    vm.shell("ime set ${im.id}", "キーボード切替"); current.value.value = im.id
                }
            }
        }
    }
}


@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UsageMeter(fraction: Float) {
    androidx.compose.material3.Surface(shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge,
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
            com.example.m3etvlauncher.ui.components.Text("使用率 ${(fraction * 100).toInt()}%", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            androidx.compose.material3.LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(12.dp))
        }
    }
}
