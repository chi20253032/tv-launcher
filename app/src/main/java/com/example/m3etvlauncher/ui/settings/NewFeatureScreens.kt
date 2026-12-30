package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Restore
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.core.Usage
import com.example.m3etvlauncher.data.HomeRow
import com.example.m3etvlauncher.data.RowSetting
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.header

/** Reorder and show/hide home rows. */
@Composable
fun HomeLayoutScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val rows = ui.prefs.rows
    var moving by remember { mutableStateOf<HomeRow?>(null) }
    fun save(list: List<RowSetting>) = vm.updatePrefs { it.copy(homeRows = list) }

    SettingsPage("ホームの並び", onBack = { vm.back() }, subtitle = "行を選ぶと表示を切り替えます。順番とカードの大きさは行ごとに変えられます。") {
        rows.forEachIndexed { i, rs ->
            item(key = rs.row.name) {
                SettingRow(rs.row.label, if (rs.visible) "表示" else "非表示", trailing = { Switch(checked = rs.visible, onCheckedChange = null) }) {
                    save(rows.map { if (it.row == rs.row) it.copy(visible = !it.visible) else it })
                }
            }
            item(key = rs.row.name + "_move") {
                SettingRow("「${rs.row.label}」の位置と大きさ", "${i + 1} 番目 ・ " + (rs.size?.label ?: "大きさは共通"), trailing = null) { moving = rs.row }
            }
        }
        item { SettingRow("初期状態に戻す", icon = Icons.Rounded.Restore, trailing = null) { save(HomeRow.entries.map { RowSetting(it) }) } }
    }
    moving?.let { row ->
        ChoiceDialog("「${row.label}」を…", listOf("上へ", "下へ", "大きさは共通") + com.example.m3etvlauncher.data.CardSize.entries.map { it.label }, null, { it }, { w ->
            val list = rows.toMutableList()
            val i = list.indexOfFirst { it.row == row }
            val d = when (w) { "上へ" -> -1; "下へ" -> 1; else -> 0 }
            if (d == 0) list[i] = list[i].copy(size = com.example.m3etvlauncher.data.CardSize.entries.firstOrNull { it.label == w })
            else list.add((i + d).coerceIn(0, list.lastIndex), list.removeAt(i))
            save(list)
        }, { moving = null })
    }
}

/** Today's foreground time per app (digital wellbeing). */
@Composable
fun UsageScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val usage by produceState<Map<String, Long>?>(null) { value = Usage.todayMinutes(ctx) }
    val byPkg = remember(ui.all) { ui.all.associateBy { it.packageName } }
    val list = usage.orEmpty().entries.sortedByDescending { it.value }
    SettingsPage(
        "今日の利用時間", onBack = { vm.back() }, busy = usage == null,
        subtitle = if (usage?.isEmpty() == true) "使用状況の権限がないか、まだ記録がありません"
        else "合計 ${Usage.format(list.sumOf { it.value })}",
    ) {
        if (usage?.isEmpty() == true) item {
            SettingRow("権限を付与", "ランチャー設定 → 権限をまとめて付与") { vm.go(Route.LauncherSettings) }
        }
        item(key = "week") { WeekChart() }
        if (list.isNotEmpty()) header("アプリ別")
        list.forEach { (pkg, min) ->
            val app = byPkg[pkg]
            item(key = pkg) {
                SettingRow(app?.label ?: pkg, Usage.format(min),
                    trailing = app?.let { a -> { Image(a.icon, null, Modifier.size(40.dp)) } }) { vm.go(Route.AppInfo(pkg)) }
            }
        }
    }
}


/** Bars for the last 7 days of screen time. */
@Composable
private fun WeekChart() {
    val ctx = LocalContext.current
    val week by produceState<List<Pair<String, Long>>?>(null) { value = Usage.weekMinutes(ctx) }
    val w = week ?: return
    val max = (w.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        com.example.m3etvlauncher.ui.components.Text("この 1 週間（平均 ${Usage.format(w.sumOf { it.second } / w.size)}）", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.Row(Modifier.padding(top = 12.dp).height(140.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
            w.forEachIndexed { i, (label, min) ->
                androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    androidx.compose.foundation.layout.Box(Modifier.size(width = 36.dp, height = (100f * min / max).coerceAtLeast(4f).dp)
                        .background(if (i == w.lastIndex) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                    com.example.m3etvlauncher.ui.components.Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** Shizuku diagnostics: server state, what each integration needs, and every command run. */
@Composable
fun ShizukuDiagScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val state by com.example.m3etvlauncher.shizuku.ShizukuManager.state.collectAsStateWithLifecycle()
    val log by com.example.m3etvlauncher.shizuku.ShizukuManager.commandLog.collectAsStateWithLifecycle()
    val checks by produceState<List<Pair<String, String>>>(emptyList(), state) {
        value = com.example.m3etvlauncher.core.Privileges.diagnose(ctx)
    }
    val fmt = remember { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.JAPAN) }
    SettingsPage("Shizuku 診断", onBack = { vm.back() }) {
        header("接続")
        item { SettingRow("状態", when (state) {
            com.example.m3etvlauncher.shizuku.ShizukuState.Ready -> "接続済み"
            com.example.m3etvlauncher.shizuku.ShizukuState.NoPermission -> "権限がありません（選択して許可）"
            com.example.m3etvlauncher.shizuku.ShizukuState.NotRunning -> "起動していません"
        }, trailing = null) {
            if (state == com.example.m3etvlauncher.shizuku.ShizukuState.NoPermission) com.example.m3etvlauncher.shizuku.ShizukuManager.requestPermission()
            else com.example.m3etvlauncher.shizuku.ShizukuManager.refresh()
        } }
        item { SettingRow("サーバー", com.example.m3etvlauncher.shizuku.ShizukuManager.serverVersion()?.let { v ->
            "バージョン $v ・ ${when (com.example.m3etvlauncher.shizuku.ShizukuManager.serverUid()) { 0 -> "root"; 2000 -> "adb（shell）"; null -> "不明"; else -> "uid ${com.example.m3etvlauncher.shizuku.ShizukuManager.serverUid()}" }}"
        } ?: "不明", trailing = null) {} }
        header("連携機能")
        checks.forEach { (k, v) -> item(key = "c_$k") { SettingRow(k, v, trailing = null) {} } }
        header("実行したコマンド（新しい順）")
        if (log.isEmpty()) item { SettingRow("まだありません", trailing = null) {} }
        log.take(100).forEachIndexed { i, e ->
            item(key = "l_${e.time}_$i") {
                SettingRow("${fmt.format(java.util.Date(e.time))}  ${if (e.code == 0) "成功" else "失敗 (${e.code})"}",
                    e.command + if (e.error.isNotBlank()) "\n${e.error}" else "", trailing = null) {}
            }
        }
    }
}
