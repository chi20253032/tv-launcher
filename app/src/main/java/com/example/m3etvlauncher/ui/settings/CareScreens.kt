package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.core.SelfCheck
import com.example.m3etvlauncher.core.SettingsUndo
import com.example.m3etvlauncher.core.SmartHome
import com.example.m3etvlauncher.core.ThemeShare
import com.example.m3etvlauncher.data.ThemeSet
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.Text
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.launch

/** Everything the launcher depends on, each with a button that repairs it. */
@Composable
fun SelfCheckScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf<String?>(null) }; var undo by remember { mutableStateOf(false) }
    val list by produceState<List<SelfCheck.Item>?>(null, again) { value = null; value = SelfCheck.run(ctx) }
    val bad = list.orEmpty().filter { !it.ok }
    SettingsPage("自己診断", onBack = { vm.back() }, busy = list == null || busy != null, subtitle = busy ?: when { list == null -> "確認しています…"; bad.isEmpty() -> "問題は見つかりませんでした"; else -> "${bad.size} 件に気になる点があります" }) {
        item { SettingRow("もう一度調べる", icon = Icons.Rounded.Refresh, trailing = null) { again++ } }
        if (bad.count { it.fix != null } > 1) item { SettingRow("まとめて直す", "直せるものを順番に直します", trailing = null) { scope.launch { for (i in bad) { busy = "「${i.name}」を直しています…"; i.fix?.invoke() }; busy = null; again++ } } }
        list.orEmpty().sortedBy { it.ok }.forEach { i -> item(key = i.name) {
            SettingRow(i.name, i.state + if (!i.ok && i.fix != null) " ・ 押すと直します" else "", if (i.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, trailing = null) {
                val f = i.fix; if (!i.ok && f != null) scope.launch { busy = "「${i.name}」を直しています…"; val r = f(); busy = null; r?.let { vm.toast(it) }; again++ } else i.open?.let { vm.go(it) }
            }
        } }
        val before = SettingsUndo.available(ctx)
        if (before != null) { header("アップデート"); item { SettingRow("更新前の設定に戻す", "${before} からの更新の直前に保存した設定です。アプリのバージョンは変わりません", trailing = null) { undo = true } } }
    }
    if (undo) ConfirmDialog("更新前の設定に戻す", "今の設定は消えて、アップデート直前の設定になります。よろしいですか？", "戻す", onConfirm = { vm.runShell { if (SettingsUndo.restore(ctx)) "更新前の設定に戻しました" else "戻せませんでした" } }, onDismiss = { undo = false })
}

@Composable
fun SmartHomeScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val ui by vm.ui.collectAsStateWithLifecycle()
    val conf by SmartHome.config.collectAsStateWithLifecycle(); val list by SmartHome.entities.collectAsStateWithLifecycle()
    var said by remember { mutableStateOf<String?>(null) }; var url by remember { mutableStateOf(false) }; var token by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    fun load() = scope.launch { busy = true; said = SmartHome.refresh(ctx); busy = false }
    LaunchedEffect(Unit) { if (SmartHome.load(ctx).token.isNotBlank()) load() }
    val c = conf ?: SmartHome.Config()
    SettingsPage("スマートホーム", onBack = { vm.back() }, busy = busy, subtitle = said ?: "家にある Home Assistant につないで、照明やエアコンをテレビから操作します") {
        item { SettingRow("Home Assistant のアドレス", c.url.ifBlank { "例: 192.168.1.5:8123" }) { url = true } }
        item { SettingRow("アクセストークン", if (c.token.isBlank()) "Home Assistant のプロフィール → 長期間有効なアクセストークンで作ります。スマホのリモコンから貼り付けると楽です" else "登録済み（このテレビの中だけに保存し、バックアップには入れません）") { token = true } }
        item { SettingRow("つないで確かめる", icon = Icons.Rounded.Refresh, trailing = null) { load() } }
        if (c.token.isNotBlank()) item { SettingRow("つながりを消す", trailing = null) { SmartHome.save(ctx, SmartHome.Config()); said = null } }
        if (list.isNotEmpty()) header("機器（オンにしたものがサイドパネルに出ます）")
        list.forEach { e -> item(key = e.id) {
            SwitchRow(e.name, (if (e.oneShot) "シーン・スクリプト" else if (e.on) "オン" else "オフ") + " ・ ${e.id}", e.id in ui.prefs.smartPinned) { v -> vm.updatePrefs { it.copy(smartPinned = if (v) it.smartPinned + e.id else it.smartPinned - e.id) } }
        } }
    }
    if (url) TextInputDialog("Home Assistant のアドレス", c.url, "http://192.168.1.5:8123", onConfirm = { t -> SmartHome.cleanUrl(t)?.let { SmartHome.save(ctx, c.copy(url = it)); said = null } ?: run { said = "アドレスが正しくありません" } }, onDismiss = { url = false })
    if (token) TextInputDialog("アクセストークン", "", "トークン", password = true, onConfirm = { t -> if (t.isNotBlank()) { SmartHome.save(ctx, c.copy(token = t.trim())); load() } }, onDismiss = { token = false })
}

/** Looks saved under a name, to switch between or share. */
@Composable
fun ThemeSetsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val sets = ui.prefs.themeSets
    var add by remember { mutableStateOf(false) }; var paste by remember { mutableStateOf(false) }; var menu by remember { mutableStateOf<ThemeSet?>(null) }
    SettingsPage("テーマセット", onBack = { vm.back() }, subtitle = "色・背景・アイコンの組み合わせを保存して、いつでも切り替えられます") {
        item { SettingRow("今の見た目を保存", trailing = null) { add = true } }
        item { SettingRow("もらったテーマを読み込む", "「M3E-THEME」で始まる文字を貼り付けます", trailing = null) { paste = true } }
        if (sets.isNotEmpty()) header("保存したテーマ")
        sets.forEach { s -> item(key = s.id) { SettingRow(s.name, "押すと切り替え・共有・削除") { menu = s } } }
    }
    if (add) TextInputDialog("テーマの名前", "", "例: 夜の青", onConfirm = { n -> vm.updatePrefs { it.copy(themeSets = it.themeSets + ThemeSet(name = n.ifBlank { "テーマ ${it.themeSets.size + 1}" }, theme = ThemeShare.export(it))) } }, onDismiss = { add = false })
    if (paste) TextInputDialog("テーマの文字", "", "M3E-THEME …", onConfirm = { t -> if (ThemeShare.apply(ui.prefs, t) == null) vm.toast("テーマを読み込めませんでした") else vm.updatePrefs { it.copy(themeSets = it.themeSets + ThemeSet(name = "もらったテーマ", theme = t)) } }, onDismiss = { paste = false })
    menu?.let { s -> ChoiceDialog(s.name, listOf("使う", "文字をコピーして共有", "消す"), null, { it }, onSelect = { w -> when (w) {
        "使う" -> vm.updatePrefs { ThemeShare.apply(it, s.theme) ?: it }
        "消す" -> vm.updatePrefs { p -> p.copy(themeSets = p.themeSets.filter { it.id != s.id }) }
        else -> { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("theme", "M3E-THEME " + s.theme.removePrefix("M3E-THEME "))); vm.toast("コピーしました") }
    } }, onDismiss = { menu = null }) }
}

/** Why the guide is empty, with a button for what can be repaired. */
@Composable
internal fun GuideDiagnosis(vm: LauncherViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val r by produceState<com.example.m3etvlauncher.data.Guide.Report?>(null) { value = com.example.m3etvlauncher.data.Guide.diagnose(ctx) }
    M3EDialog(onDismissRequest = onDismiss, title = { Text(r?.trouble?.title ?: "確認しています…") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { r?.let { x -> if (x.trouble.text.isNotBlank()) Text(x.trouble.text); x.lines.forEach { Text("・$it") } } } },
        confirmButton = { if (r?.trouble == com.example.m3etvlauncher.data.Guide.Trouble.Permission) TextButton(onClick = { onDismiss(); vm.runShell {
            val ok = com.example.m3etvlauncher.core.Privileges.grantAll(ctx).firstOrNull { it.first == "番組情報" }?.second == true
            if (ok) "許可しました。番組表を開き直してください" else "許可できませんでした。Shizuku を起動してください" } }) { Text("直す") }
            else if (r?.trouble in setOf(com.example.m3etvlauncher.data.Guide.Trouble.NoTuner, com.example.m3etvlauncher.data.Guide.Trouble.AppsOnly) || r?.trouble == com.example.m3etvlauncher.data.Guide.Trouble.NoPrograms) TextButton(onClick = { onDismiss(); App.instance.scope.launch { com.example.m3etvlauncher.core.Actions.key(172) } }) { Text("テレビの番組表を開く") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } })
}
