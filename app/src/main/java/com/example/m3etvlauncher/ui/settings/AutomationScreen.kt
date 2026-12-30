package com.example.m3etvlauncher.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Automation
import com.example.m3etvlauncher.core.DoKind
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.core.Rule
import com.example.m3etvlauncher.core.RuleAction
import com.example.m3etvlauncher.core.TriggerKind
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.ThemeMode
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DAY_NAMES = listOf("日", "月", "火", "水", "木", "金", "土")
private fun clock(min: Int) = "%d:%02d".format(Locale.ROOT, min / 60, min % 60)
private fun days(r: Rule) = if (r.days.isEmpty()) "毎日" else r.days.sorted().joinToString("・") { DAY_NAMES[it - 1] }
private fun label(apps: List<AppEntry>, pkg: String) = apps.firstOrNull { it.packageName == pkg }?.label ?: pkg

internal fun describe(r: Rule, apps: List<AppEntry>): String {
    val on = when (r.on) { TriggerKind.Time -> clock(r.minute); TriggerKind.App -> label(apps, r.target); TriggerKind.Hdmi -> "HDMI" }
    return "$on（${days(r)}）→ " + r.actions.joinToString("、") { describe(it, apps) }.ifBlank { "動作なし" }
}
private fun describe(a: RuleAction, apps: List<AppEntry>) = a.kind.label + when (a.kind) {
    DoKind.OpenApp -> ": " + label(apps, a.value); DoKind.Volume, DoKind.Brightness -> ": ${a.value}%"
    DoKind.Theme -> ": " + (ThemeMode.entries.firstOrNull { it.name == a.value }?.label ?: a.value)
    DoKind.Eco -> if (a.value == "on") ": オン" else ": オフ"; DoKind.ScreenOff -> ""
}

@Composable
fun AutomationScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val log by Automation.log.collectAsStateWithLifecycle()
    val time = remember { SimpleDateFormat("M/d H:mm", Locale.getDefault()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current; val hints = remember { com.example.m3etvlauncher.core.LaunchStats.habits(ctx) }
    SettingsPage("自動化", onBack = { vm.back() }, subtitle = "時刻・アプリ・HDMI をきっかけに、決めた動作をします。ここで作ったものだけが動きます") {
        ui.prefs.rules.forEach { r -> item(key = r.id) { SettingRow(r.name.ifBlank { "名前なし" } + if (r.enabled) "" else "（オフ）", describe(r, ui.all), Icons.Rounded.AutoAwesome) { vm.go(Route.RuleEdit(r.id)) } } }
        item { SettingRow("新しく作る", icon = Icons.Rounded.Add, trailing = null) {
            val r = Rule(name = "自動化 ${ui.prefs.rules.size + 1}", enabled = false)
            vm.updatePrefs { it.copy(rules = it.rules + r) }; vm.go(Route.RuleEdit(r.id))
        } }
        if (ui.prefs.suggestRules) hints.filter { h -> h.key !in ui.prefs.refusedRules && ui.prefs.rules.none { r -> r.actions.any { it.value == h.pkg } } }.take(3).let { l ->
            if (l.isNotEmpty()) header("おすすめ（よく使う時間から）")
            l.forEach { h -> item(key = h.key) { SettingRow("毎日 ${h.hour} 時ごろに「${ui.all.firstOrNull { it.packageName == h.pkg }?.label ?: h.pkg}」を開く", "これまでに ${h.times} 回、この時間に開いています。押すと作ります（長押しで今後出さない）", Icons.Rounded.AutoAwesome, onLongClick = { vm.updatePrefs { it.copy(refusedRules = it.refusedRules + h.key) } }) {
                val r = Rule(name = "${h.hour} 時の自動起動", enabled = false, minute = h.hour * 60, actions = listOf(com.example.m3etvlauncher.core.RuleAction(com.example.m3etvlauncher.core.DoKind.OpenApp, h.pkg)))
                vm.updatePrefs { it.copy(rules = it.rules + r) }; vm.go(Route.RuleEdit(r.id))
            } } }
        }
        if (log.isNotEmpty()) header("動いた記録")
        log.take(20).forEach { l -> item { SettingRow("${time.format(Date(l.time))}  ${l.name}", l.result, trailing = null) {} } }
    }
}

@Composable
fun RuleEditScreen(vm: LauncherViewModel, id: String) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val r = ui.prefs.rules.firstOrNull { it.id == id }
    fun edit(f: (Rule) -> Rule) = vm.updatePrefs { p -> p.copy(rules = p.rules.map { if (it.id == id) f(it) else it }) }
    var ask by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf<DoKind?>(null) }
    val done = { ask = null; kind = null }
    SettingsPage(r?.name?.ifBlank { "自動化" } ?: "自動化", onBack = { vm.back() }, subtitle = r?.let { describe(it, ui.all) }) {
        if (r == null) return@SettingsPage
        item { SwitchRow("オンにする", if (r.actions.isEmpty()) "先に動作を追加してください" else null, r.enabled, enabled = r.actions.isNotEmpty() && (r.on != TriggerKind.App || r.target.isNotBlank())) { v -> edit { it.copy(enabled = v) } } }
        item { SettingRow("名前", r.name) { ask = "name" } }
        header("きっかけ")
        item { SettingRow("きっかけ", r.on.label) { ask = "on" } }
        when (r.on) {
            TriggerKind.Time -> item { SettingRow("時刻", clock(r.minute)) { ask = "time" } }
            TriggerKind.App -> item { SettingRow("アプリ", if (r.target.isBlank()) "選んでください" else label(ui.all, r.target)) { ask = "app" } }
            TriggerKind.Hdmi -> item { SettingRow("HDMI", "どの HDMI でも動きます", trailing = null) {} }
        }
        item { SettingRow("曜日", days(r)) { ask = "days" } }
        header("動作（上から順に動きます）")
        r.actions.forEachIndexed { i, a -> item { SettingRow(describe(a, ui.all), "押すと外します", Icons.Rounded.Delete, trailing = null) {
            edit { x -> x.actions.filterIndexed { j, _ -> j != i }.let { l -> x.copy(actions = l, enabled = x.enabled && l.isNotEmpty()) } } } } }
        item { SettingRow("動作を追加", icon = Icons.Rounded.Add) { ask = "do" } }
        header("その他")
        item { SettingRow("今すぐ試す", "動作だけを 1 回動かします", Icons.Rounded.PlayArrow, enabled = r.actions.isNotEmpty(), trailing = null) { vm.runShell { Automation.run(ctx, r); Automation.log.value.firstOrNull()?.result ?: "" } } }
        item { SettingRow("削除", icon = Icons.Rounded.Delete, trailing = null) { ask = "delete" } }
    }
    if (r == null) return
    fun add(value: String) { val k = kind ?: return; edit { it.copy(actions = it.actions + RuleAction(k, value)) } }
    if (kind == null) when (ask) {
        "name" -> TextInputDialog("名前", r.name, onConfirm = { n -> edit { it.copy(name = n.take(40)) } }, onDismiss = done)
        // Changing the trigger turns the rule off until it is complete again.
        "on" -> ChoiceDialog("きっかけ", TriggerKind.entries, r.on, { it.label }, { k -> edit { it.copy(on = k, target = if (k == it.on) it.target else "", enabled = it.enabled && (k != TriggerKind.App || k == it.on)) } }, done)
        "time" -> ChoiceDialog("時刻", (0 until 24).toList(), r.minute / 60, { clock(it * 60) }, { h -> edit { it.copy(minute = h * 60 + it.minute % 60) }; ask = "minute" }, { if (ask == "time") ask = null })
        "minute" -> ChoiceDialog("分", (0 until 12).map { it * 5 }, r.minute % 60, { clock(r.minute / 60 * 60 + it) }, { m -> edit { it.copy(minute = it.minute / 60 * 60 + m) } }, done)
        "app" -> ChoiceDialog("アプリ", ui.all, null, { it.label }, { a -> edit { it.copy(target = a.packageName) } }, done)
        "days" -> ChoiceDialog("曜日", listOf<Pair<String, Set<Int>>>("毎日" to emptySet(), "平日" to setOf(2, 3, 4, 5, 6), "土日" to setOf(1, 7)) + DAY_NAMES.mapIndexed { i, n -> "${n}曜日" to setOf(i + 1) },
            null, { it.first }, { d -> edit { it.copy(days = d.second) } }, done)
        "do" -> ChoiceDialog("動作", DoKind.entries, null, { it.label }, { k -> if (k == DoKind.ScreenOff) edit { it.copy(actions = it.actions + RuleAction(k)) } else kind = k }, { if (kind == null) ask = null })
        "delete" -> ConfirmDialog("この自動化を削除しますか？", r.name, "削除", onConfirm = { vm.back(); vm.updatePrefs { p -> p.copy(rules = p.rules.filter { it.id != id }) } }, onDismiss = done)
    } else when (kind) {
        DoKind.OpenApp -> ChoiceDialog("アプリを開く", ui.all, null, { it.label }, { add(it.packageName) }, done)
        DoKind.Volume, DoKind.Brightness -> ChoiceDialog(kind!!.label, (if (kind == DoKind.Volume) listOf(0) else emptyList()) + (1..10).map { it * 10 }, null, { "$it%" }, { add("$it") }, done)
        DoKind.Theme -> ChoiceDialog(kind!!.label, ThemeMode.entries, null, { it.label }, { add(it.name) }, done)
        DoKind.Eco -> ChoiceDialog(kind!!.label, listOf("on", "off"), null, { if (it == "on") "オン" else "オフ" }, { add(it) }, done)
        else -> Unit
    }
}
