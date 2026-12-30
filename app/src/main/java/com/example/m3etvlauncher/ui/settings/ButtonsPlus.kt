package com.example.m3etvlauncher.ui.settings

import android.view.KeyEvent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Actions
import com.example.m3etvlauncher.core.Privileges
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.core.SmartHome
import com.example.m3etvlauncher.core.StepNames
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.data.LearnedButton
import com.example.m3etvlauncher.data.Macro
import com.example.m3etvlauncher.data.MacroStep
import com.example.m3etvlauncher.data.PanelItem
import com.example.m3etvlauncher.data.StepKind
import com.example.m3etvlauncher.service.Teach
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.Text
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Starts the overlay service when something needs it; the row says what is missing. */
@Composable
internal fun OverlayRow(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Privileges.overlayEnabled(ctx)) }
    LaunchedEffect(Unit) { while (true) { on = Privileges.overlayEnabled(ctx); delay(1_500) } }
    if (!on) SettingRow("連携サービスがオフです", "押すとオンにします（Shizuku が必要です）。使えないときは、テレビの設定 → ユーザー補助で「M3E テレビ連携」をオンにしてください", Icons.Rounded.SettingsRemote) {
        vm.runShell { if (Privileges.enableVolumeOverlay(ctx, true)) "連携サービスをオンにしました" else "オンにできませんでした。Shizuku を起動してください" }
    }
}

/** Buttons taught to the launcher; they work over every app. */
@Composable
fun LearnedButtonsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val list = ui.prefs.buttons
    val waiting by Teach.waiting.collectAsStateWithLifecycle(); val got by Teach.got.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { Teach.waiting.value = false } }
    LaunchedEffect(got) {
        val (id, code) = got ?: return@LaunchedEffect; Teach.got.value = null
        if (list.none { it.key == id }) vm.updatePrefs { p ->
            // The guide button is what most people want to change: ours at once, the TV's own on a long press.
            val b = if (code == KeyEvent.KEYCODE_GUIDE) LearnedButton(id, "番組表", KeyBinding(KeyAction.Guide), long = KeyBinding(KeyAction.Original)) else LearnedButton(id, StepNames.key(code, id))
            p.copy(buttons = p.buttons + b)
        }
        vm.go(Route.LearnedEdit(id))
    }
    SettingsPage("ボタンの割り当て", onBack = { vm.back() }, subtitle = "リモコンのボタンを覚えさせると、動画アプリの途中でも使えます。決定・方向・戻る・ホーム・電源は変えられません") {
        item(key = "overlay") { OverlayRow(vm) }
        item { SettingRow("ボタンを覚えさせる", "押してから、リモコンの変えたいボタンを押します", Icons.Rounded.Add) { Teach.start() } }
        item { SettingRow("番組表ボタンを置き換える", "短く押すと M3E の番組表、長押しでテレビ本来の番組表", Icons.Rounded.Tv) {
            val id = "k${KeyEvent.KEYCODE_GUIDE}"
            vm.updatePrefs { p -> p.copy(buttons = p.buttons.filter { it.key != id } + LearnedButton(id, "番組表", KeyBinding(KeyAction.Guide), long = KeyBinding(KeyAction.Original))) }
        } }
        if (list.isNotEmpty()) header("覚えたボタン")
        list.forEach { b -> item(key = b.key) { SettingRow(b.name, "短押し: ${name(vm, b.press)} ・ 長押し: ${name(vm, b.long)} ・ 2 回: ${name(vm, b.double)}") { vm.go(Route.LearnedEdit(b.key)) } } }
        header("関連する設定")
        item { SettingRow("マクロ", "いくつかの操作を 1 つにまとめて、ボタンに割り当てます") { vm.go(Route.Macros) } }
        item { SettingRow("サイドパネル", "動画の上に出すパネルの中身と順番") { vm.go(Route.PanelSetup) } }
        item { SettingRow("ホームでの色ボタン・数字ボタン", "ホーム画面を出している間だけの割り当て") { vm.go(Route.Buttons) } }
    }
    if (waiting) M3EDialog(onDismissRequest = { Teach.waiting.value = false }, title = { Text("リモコンのボタンを押してください") },
        text = { Text("変えたいボタンを 1 回押します。反応がないボタンは、テレビがアプリに知らせていないため使えません。") }, confirmButton = {},
        dismissButton = { TextButton(onClick = { Teach.waiting.value = false }) { Text("やめる") } })
}

private fun name(vm: LauncherViewModel, b: KeyBinding): String = when (b.action) {
    KeyAction.None -> "なし"
    KeyAction.App -> vm.ui.value.all.firstOrNull { it.packageName == b.pkg }?.label ?: b.pkg
    KeyAction.Macro -> vm.ui.value.prefs.macros.firstOrNull { it.id == b.pkg }?.name ?: "マクロ"
    else -> b.action.label
}

/** Picks an action, then what it needs: an app, a macro or a device. */
@Composable
internal fun PickBinding(vm: LauncherViewModel, title: String, now: KeyBinding, onPick: (KeyBinding) -> Unit, onDismiss: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val ctx = LocalContext.current
    var step by remember { mutableStateOf<KeyAction?>(null) }
    val devices by SmartHome.entities.collectAsStateWithLifecycle()
    fun done(b: KeyBinding) { onPick(b); onDismiss() }
    when (step) {
        null -> ChoiceDialog(title, KeyAction.entries.toList(), now.action, { it.label }, onSelect = { a -> if (a in setOf(KeyAction.App, KeyAction.Macro, KeyAction.Smart)) step = a else done(KeyBinding(a)) }, onDismiss = { if (step == null) onDismiss() })
        KeyAction.App -> ChoiceDialog("起動するアプリ", ui.all.filter { it.packageName !in ui.prefs.profile.hidden }, null, { it.label }, onSelect = { done(KeyBinding(KeyAction.App, it.packageName)) }, onDismiss = onDismiss)
        KeyAction.Macro -> if (ui.prefs.macros.isEmpty()) Nothing("マクロがまだありません。先に「マクロ」の画面で作ってください", onDismiss)
            else ChoiceDialog("マクロ", ui.prefs.macros, null, { it.name.ifBlank { "名前なし" } }, onSelect = { done(KeyBinding(KeyAction.Macro, it.id)) }, onDismiss = onDismiss)
        else -> { LaunchedEffect(Unit) { SmartHome.refresh(ctx) }
            if (devices.isEmpty()) Nothing("機器が見つかりません。設定 → スマートホームで Home Assistant につないでください", onDismiss)
            else ChoiceDialog("機器", devices, null, { it.name }, onSelect = { done(KeyBinding(KeyAction.Smart, it.id)) }, onDismiss = onDismiss) }
    }
}

@Composable
private fun Nothing(text: String, onDismiss: () -> Unit) = M3EDialog(onDismissRequest = onDismiss, title = { Text("まだ使えません") }, text = { Text(text) }, confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } })

@Composable
fun LearnedEditScreen(vm: LauncherViewModel, key: String) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val b = ui.prefs.buttons.firstOrNull { it.key == key }
    var pick by remember { mutableStateOf<String?>(null) }; var app by remember { mutableStateOf(false) }; var rename by remember { mutableStateOf(false) }
    fun save(n: LearnedButton) = vm.updatePrefs { p -> p.copy(buttons = p.buttons.map { if (it.key == key) n else it }) }
    SettingsPage(b?.name ?: "ボタン", onBack = { vm.back() }, subtitle = "割り当てのない押し方は、ボタン本来の動作のままです") {
        if (b == null) return@SettingsPage
        item { SettingRow("名前", b.name) { rename = true } }
        item { SettingRow("短く押したとき", if (b.press.action == KeyAction.None) "ボタン本来の動作" else name(vm, b.press)) { pick = "press" } }
        item { SettingRow("長く押したとき", name(vm, b.long)) { pick = "long" } }
        item { SettingRow("2 回続けて押したとき", name(vm, b.double) + if (b.double.action != KeyAction.None) "（短押しの反応が少しだけ遅くなります）" else "") { pick = "double" } }
        header("このアプリの間だけ変える")
        b.perApp.forEach { (pkg, x) -> item(key = "a$pkg") { SettingRow(ui.all.firstOrNull { it.packageName == pkg }?.label ?: pkg, "短押し: ${name(vm, x)} ・ 押すと変更、長押しで削除", onLongClick = { save(b.copy(perApp = b.perApp - pkg)) }) { pick = "app:$pkg" } } }
        item { SettingRow("アプリを追加", "たとえば動画アプリの間だけ別の動作にします", Icons.Rounded.Add) { app = true } }
        item { SettingRow("このボタンの割り当てを消す", "元の動作に戻ります", Icons.Rounded.Delete, trailing = null) { vm.updatePrefs { p -> p.copy(buttons = p.buttons.filter { it.key != key }) }; vm.back() } }
    }
    if (b == null) return
    pick?.let { w -> PickBinding(vm, "割り当て", when (w) { "press" -> b.press; "long" -> b.long; "double" -> b.double; else -> b.perApp[w.removePrefix("app:")] ?: KeyBinding() },
        onPick = { x -> save(when (w) { "press" -> b.copy(press = x); "long" -> b.copy(long = x); "double" -> b.copy(double = x); else -> b.copy(perApp = b.perApp + (w.removePrefix("app:") to x)) }) }, onDismiss = { pick = null }) }
    if (app) ChoiceDialog("アプリ", ui.all, null, { it.label }, onSelect = { pick = "app:${it.packageName}" }, onDismiss = { app = false })
    if (rename) TextInputDialog("ボタンの名前", b.name, onConfirm = { save(b.copy(name = it.ifBlank { b.name })) }, onDismiss = { rename = false })
}

@Composable
fun MacrosScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val rec by Actions.recording.collectAsStateWithLifecycle()
    // Coming back here ends a recording.
    LaunchedEffect(Unit) {
        val steps = Actions.recording.value ?: return@LaunchedEffect; Actions.recording.value = null
        // The way back (Home or Back) is not part of what was wanted.
        val clean = steps.dropLastWhile { it.kind == StepKind.Wait || it.value == "3" || it.value == "4" }
        if (clean.isNotEmpty()) { val m = Macro(name = "録画した操作", steps = clean); vm.updatePrefs { it.copy(macros = it.macros + m) }; vm.go(Route.MacroEdit(m.id)) }
        else vm.toast("ボタンが 1 つも記録されませんでした")
    }
    SettingsPage("マクロ", onBack = { Actions.recording.value = null; vm.back() }, subtitle = "いくつかの操作を順番に行います。ボタン・サイドパネル・スマホから呼び出せます") {
        item(key = "overlay") { OverlayRow(vm) }
        item { SettingRow("操作を録画する", if (rec != null) "録画中です。ホームボタンで終わります" else "ホームに移るので、覚えさせたい操作をしてください。終わったら設定 → マクロに戻ります", Icons.Rounded.PlayArrow) {
            if (!com.example.m3etvlauncher.core.SidePanel.available) vm.toast("先に連携サービスをオンにしてください") else { Actions.recording.value = emptyList(); vm.home() }
        } }
        item { SettingRow("手で作る", "ボタン・待ち時間・アプリを並べます", Icons.Rounded.Add) { val m = Macro(name = "新しいマクロ"); vm.updatePrefs { it.copy(macros = it.macros + m) }; vm.go(Route.MacroEdit(m.id)) } }
        if (ui.prefs.macros.isNotEmpty()) header("作ったマクロ")
        ui.prefs.macros.forEach { m -> item(key = m.id) { SettingRow(m.name.ifBlank { "名前なし" }, "${m.steps.size} 個の手順") { vm.go(Route.MacroEdit(m.id)) } } }
    }
}

@Composable
fun MacroEditScreen(vm: LauncherViewModel, id: String) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val m = ui.prefs.macros.firstOrNull { it.id == id }; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var add by remember { mutableStateOf(false) }; var kind by remember { mutableStateOf<StepKind?>(null) }; var rename by remember { mutableStateOf(false) }; var at by remember { mutableStateOf<Int?>(null) }; var delete by remember { mutableStateOf(false) }
    fun save(n: Macro) = vm.updatePrefs { p -> p.copy(macros = p.macros.map { if (it.id == id) n else it }) }
    SettingsPage(m?.name ?: "マクロ", onBack = { vm.back() }) {
        if (m == null) return@SettingsPage
        item { SettingRow("名前", m.name) { rename = true } }
        item { SettingRow("試す", "今すぐ実行します（ボタン操作には Shizuku が必要です）", Icons.Rounded.PlayArrow) { com.example.m3etvlauncher.core.App.instance.scope.launch { val r = Actions.macro(ctx, m); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { vm.toast(r ?: "実行しました") } } } }
        header("手順")
        m.steps.forEachIndexed { i, s -> item(key = "s$i") { SettingRow("${i + 1}. ${StepNames.step(s, ui.all.associate { it.packageName to it.label })}", "押すと並べ替え・削除", trailing = null) { at = i } } }
        if (m.steps.size < Actions.MAX_STEPS) item { SettingRow("手順を足す", icon = Icons.Rounded.Add) { add = true } }
        item { SettingRow("このマクロを消す", icon = Icons.Rounded.Delete, trailing = null) { delete = true } }
    }
    if (m == null) return
    fun plus(k: StepKind, v: String) = save(m.copy(steps = m.steps + MacroStep(k, v)))
    if (add) ChoiceDialog("手順を足す", StepKind.entries.toList(), null, { it.label }, onSelect = { kind = it }, onDismiss = { add = false })
    when (kind) {
        StepKind.Key -> ChoiceDialog("ボタン", StepNames.KEYS, null, { it.second }, onSelect = { plus(StepKind.Key, it.first.toString()) }, onDismiss = { kind = null })
        StepKind.Wait -> ChoiceDialog("待つ時間", listOf(300, 500, 1_000, 2_000, 3_000, 5_000, 10_000), null, { "${it / 1000f} 秒" }, onSelect = { plus(StepKind.Wait, it.toString()) }, onDismiss = { kind = null })
        StepKind.Action -> ChoiceDialog("機能", KeyAction.entries.filter { it !in setOf(KeyAction.None, KeyAction.App, KeyAction.Macro, KeyAction.Smart, KeyAction.Original) }, null, { it.label }, onSelect = { plus(StepKind.Action, it.name) }, onDismiss = { kind = null })
        StepKind.App -> ChoiceDialog("アプリ", ui.all, null, { it.label }, onSelect = { plus(StepKind.App, it.packageName) }, onDismiss = { kind = null })
        StepKind.Smart -> { val devices by SmartHome.entities.collectAsStateWithLifecycle(); LaunchedEffect(Unit) { scope.launch { SmartHome.refresh(ctx) } }
            ChoiceDialog("機器", devices, null, { it.name }, onSelect = { plus(StepKind.Smart, it.id) }, onDismiss = { kind = null }) }
        null -> Unit
    }
    at?.let { i -> ChoiceDialog("手順 ${i + 1}", listOf("上へ", "下へ", "消す"), null, { it }, onSelect = { w ->
        val l = m.steps.toMutableList(); if (i in l.indices) { val s = l.removeAt(i); if (w != "消す") l.add((if (w == "上へ") i - 1 else i + 1).coerceIn(0, l.size), s) }; save(m.copy(steps = l)) }, onDismiss = { at = null }) }
    if (rename) TextInputDialog("マクロの名前", m.name, onConfirm = { save(m.copy(name = it)) }, onDismiss = { rename = false })
    if (delete) ConfirmDialog("マクロを消す", "「${m.name}」を消しますか？", "消す", onConfirm = { vm.back(); vm.updatePrefs { p -> p.copy(macros = p.macros.filter { it.id != id }) } }, onDismiss = { delete = false })
}

@Composable
fun PanelSetupScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val p = ui.prefs
    val list = p.panelItems + PanelItem.entries.filter { it !in p.panelItems }
    SettingsPage("サイドパネル", onBack = { vm.back() }, subtitle = "動画などの上に出すパネルです。開くには「ボタンの割り当て」でボタンを決めるか、スマホのリモコンを使います") {
        item(key = "overlay") { OverlayRow(vm) }
        item { SettingRow("今すぐ開いてみる", icon = Icons.Rounded.PlayArrow) { if (com.example.m3etvlauncher.core.SidePanel.available) com.example.m3etvlauncher.core.SidePanel.open.value = true else vm.toast("先に連携サービスをオンにしてください") } }
        header("中身と順番")
        list.forEachIndexed { i, k ->
            item(key = k.name) { SwitchRow(k.label, "${i + 1} 番目", k !in p.panelHidden) { v -> vm.updatePrefs { it.copy(panelHidden = if (v) it.panelHidden - k else it.panelHidden + k) } } }
            if (i > 0) item(key = k.name + "up") { SettingRow("「${k.label}」を上へ", trailing = null) { val l = list.toMutableList(); l.add(i - 1, l.removeAt(i)); vm.updatePrefs { it.copy(panelItems = l) } } }
        }
    }
}
