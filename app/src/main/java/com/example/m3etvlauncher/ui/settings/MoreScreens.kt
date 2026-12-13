package com.example.m3etvlauncher.ui.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Backup
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header
import com.example.m3etvlauncher.ui.home.AppMenu

/** Contents of one app folder. */
@Composable
fun FolderScreen(vm: LauncherViewModel, id: String) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val folder = ui.prefs.profile.folders.firstOrNull { it.id == id }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    if (folder == null) { androidx.compose.runtime.LaunchedEffect(Unit) { vm.back() }; return }
    val apps = folder.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
    SettingsPage(folder.name, onBack = { vm.back() }, subtitle = "${apps.size} 個のアプリ ・ メニューボタンか長押しで外せます") {
        if (apps.isEmpty()) item { SettingRow("アプリがありません", "ホームでアプリを長押しして「フォルダに追加…」を選びます", trailing = null) {} }
        apps.forEach { a ->
            item(key = a.packageName) {
                SettingRow(a.label, a.packageName, trailing = { Image(a.icon, null, Modifier.size(40.dp)) },
                    onLongClick = { menuFor = a }) { vm.launch(a.packageName) }
            }
        }
        header("フォルダ")
        item { SettingRow("名前を変更", folder.name, Icons.Rounded.Edit) { rename = true } }
        item { SettingRow("フォルダを削除", "中のアプリは消えません", Icons.Rounded.Delete, trailing = null) { delete = true } }
    }
    if (rename) TextInputDialog("フォルダ名", folder.name, onConfirm = { vm.renameFolder(id, it) }, onDismiss = { rename = false })
    if (delete) ConfirmDialog("フォルダを削除", "「${folder.name}」を削除しますか？", "削除", onConfirm = { vm.deleteFolder(id) }, onDismiss = { delete = false })
    menuFor?.let { AppMenu(vm, it, it.packageName in ui.prefs.profile.favorites, ui.prefs.profile.kids, folderId = id) { menuFor = null } }
}

/** Remote button mapping: color keys and number keys. */
val BINDABLE_KEYS = listOf("RED" to "赤ボタン", "GREEN" to "緑ボタン", "YELLOW" to "黄ボタン", "BLUE" to "青ボタン") +
    (1..9).map { "$it" to "数字 $it" }

@Composable
fun ButtonsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val prefs = ui.prefs
    var editing by remember { mutableStateOf<String?>(null) }
    var pickApp by remember { mutableStateOf<String?>(null) }
    fun label(key: String): String {
        val b = prefs.keyBindings[key]
        if (b == null || b.action == KeyAction.None) {
            val n = key.toIntOrNull()
            return if (n != null && prefs.numberKeysOpenFavorites) "お気に入り $n 番目を起動" else "なし"
        }
        return if (b.action == KeyAction.App) "起動: " + (ui.all.firstOrNull { it.packageName == b.pkg }?.label ?: b.pkg) else b.action.label
    }
    SettingsPage("リモコンのボタン", onBack = { vm.back() }, subtitle = "色ボタン・数字ボタンに機能を割り当てます（ホーム表示中に有効）") {
        item { SwitchRow("数字ボタンでお気に入りを起動", "割り当てのない数字は N 番目のお気に入りを開きます", prefs.numberKeysOpenFavorites) { v -> vm.updatePrefs { it.copy(numberKeysOpenFavorites = v) } } }
        header("割り当て")
        BINDABLE_KEYS.forEach { (key, name) ->
            item(key = "k$key") { SettingRow(name, label(key)) { editing = key } }
        }
        item { SettingRow("すべて解除", trailing = null) { vm.updatePrefs { it.copy(keyBindings = emptyMap()) } } }
    }
    editing?.let { key ->
        ChoiceDialog("${BINDABLE_KEYS.first { it.first == key }.second} の割り当て", KeyAction.entries.toList(), prefs.keyBindings[key]?.action ?: KeyAction.None,
            { it.label }, onSelect = { a ->
                if (a == KeyAction.App) pickApp = key
                else vm.updatePrefs { it.copy(keyBindings = it.keyBindings + (key to KeyBinding(a))) }
            }, onDismiss = { editing = null })
    }
    pickApp?.let { key ->
        val apps = ui.all.filter { it.packageName !in prefs.profile.hidden }
        ChoiceDialog("起動するアプリ", apps, null, { it.label },
            onSelect = { app -> vm.updatePrefs { it.copy(keyBindings = it.keyBindings + (key to KeyBinding(KeyAction.App, app.packageName))) } },
            onDismiss = { pickApp = null })
    }
}

/** Renders [text] as a QR code bitmap (black on white). */
fun qrBitmap(text: String, size: Int = 720): Bitmap? = runCatching {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}.getOrNull()

@Composable
fun QrBackupScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Built off the main thread, only while this screen is open.
    val code by androidx.compose.runtime.produceState("", ui.prefs) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Backup.compact(ui.prefs) } }
    val bmp by androidx.compose.runtime.produceState<Bitmap?>(null, code) { value = if (code.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { qrBitmap(code) } }
    var paste by remember { mutableStateOf(false) }
    SettingsPage("QR でバックアップ", onBack = { vm.back() },
        subtitle = "スマホのカメラで読み取り、出てきた文字をメモなどに保存してください。PIN と API キーは含みません。（${code.length} 文字）") {
        item {
            Box(Modifier.background(Color.White).padding(16.dp).testTag("qr")) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), "バックアップの QR コード", Modifier.size(360.dp))
                else if (code.isEmpty()) Text("作成中…", color = Color.Black)
                else Text("設定が多すぎて QR コードにできません。ファイルのバックアップを使ってください。", color = Color.Black)
            }
        }
        item { SettingRow("QR の文字から復元", "スマホのリモコンアプリなどで M3E1: で始まる文字を貼り付けます", Icons.Rounded.Restore) { paste = true } }
        item { SettingRow("ファイルのバックアップ", "設定 → ランチャー → バックアップ", Icons.Rounded.QrCode, trailing = null) { vm.back() } }
    }
    if (paste) TextInputDialog("QR の文字", label = "M3E1:…", onConfirm = { t ->
        val env = Backup.fromCompact(t)
        if (env == null) vm.runShell { "読み取れませんでした。M3E1: から最後まで貼り付けてください。" }
        else vm.runShell { App.instance.prefs.update { cur -> Backup.merge(cur, env) }; "QR から復元しました" }
    }, onDismiss = { paste = false })
}

private typealias App = com.example.m3etvlauncher.core.App
