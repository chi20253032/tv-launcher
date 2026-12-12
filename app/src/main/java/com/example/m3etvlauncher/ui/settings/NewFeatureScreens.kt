package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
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

    SettingsPage("ホームの並び", onBack = { vm.back() }, subtitle = "行を選ぶと表示を切り替えます。上下ボタンで並べ替えます。") {
        rows.forEachIndexed { i, rs ->
            item(key = rs.row.name) {
                SettingRow(rs.row.label, if (rs.visible) "表示" else "非表示", trailing = { Switch(checked = rs.visible, onCheckedChange = null) }) {
                    save(rows.map { if (it.row == rs.row) it.copy(visible = !it.visible) else it })
                }
            }
            item(key = rs.row.name + "_move") {
                SettingRow("「${rs.row.label}」を移動", "${i + 1} 番目", trailing = null) { moving = rs.row }
            }
        }
        item { SettingRow("初期状態に戻す", icon = Icons.Rounded.Restore, trailing = null) { save(HomeRow.entries.map { RowSetting(it) }) } }
    }
    moving?.let { row ->
        ChoiceDialog("「${row.label}」を…", listOf(-1, 1), null, { if (it < 0) "上へ" else "下へ" }, { d ->
            val list = rows.toMutableList()
            val i = list.indexOfFirst { it.row == row }
            val j = (i + d).coerceIn(0, list.lastIndex)
            list.add(j, list.removeAt(i))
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

