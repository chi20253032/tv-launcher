package com.example.m3etvlauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(vm: LauncherViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    val homes by vm.homes.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    var selected by remember(homes) { mutableStateOf(homes.filter { it.known && vm.isEnabled(it.packageName) }.map { it.packageName }.toSet()) }
    var confirm by remember { mutableStateOf(false) }
    val backFocus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize().background(colors.surfaceContainerLowest),
        contentPadding = PaddingValues(horizontal = 56.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, modifier = Modifier.focusRequester(backFocus)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null); Spacer(Modifier.width(8.dp)); Text("戻る")
                }
                Spacer(Modifier.width(16.dp))
                Text("ランチャー設定", style = MaterialTheme.typography.headlineMedium)
            }
        }

        // ---- Shizuku ----
        item {
            Section("Shizuku") {
                val (msg, ok) = when (shizuku) {
                    ShizukuState.NotRunning -> "Shizuku が起動していません。Shizuku アプリでサービスを開始してください。" to false
                    ShizukuState.NoPermission -> "Shizuku の権限が必要です。" to false
                    ShizukuState.Ready -> "接続済み。システム操作が利用できます。" to true
                }
                Text(msg, color = if (ok) colors.primary else colors.error, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (shizuku == ShizukuState.NoPermission) {
                        Button(onClick = { ShizukuManager.requestPermission() }, shapes = ButtonDefaults.shapes()) { Text("権限を許可") }
                    }
                    OutlinedButton(onClick = { ShizukuManager.refresh() }, shapes = ButtonDefaults.shapes()) { Text("再確認") }
                }
            }
        }

        // ---- Default launcher ----
        item {
            Section("標準ランチャーの置き換え") {
                Text(
                    "このアプリをデフォルトのホームにして、チェックしたランチャーを無効化します（pm disable-user）。いつでも「元に戻す」で復元できます。",
                    style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
                )
                if (homes.isEmpty()) Text("他のランチャーは見つかりませんでした。")
                homes.forEach { h ->
                    val enabled = vm.isEnabled(h.packageName)
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { selected = if (h.packageName in selected) selected - h.packageName else selected + h.packageName }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = h.packageName in selected, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(h.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${h.packageName} ・ ${if (enabled) "有効" else "無効"}${if (h.known) " ・ 標準" else ""}",
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { confirm = true },
                        enabled = shizuku == ShizukuState.Ready && !busy,
                        shapes = ButtonDefaults.shapes(),
                    ) { Icon(Icons.Rounded.Home, null); Spacer(Modifier.width(8.dp)); Text("デフォルトにして無効化") }
                    FilledTonalButton(
                        onClick = { vm.restore() },
                        enabled = shizuku == ShizukuState.Ready && !busy,
                        shapes = ButtonDefaults.shapes(),
                    ) { Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(8.dp)); Text("元に戻す") }
                    if (busy) LoadingIndicator(Modifier.size(48.dp))
                }
                log?.let {
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHighest)) {
                        Text(it, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // ---- Theme ----
        item {
            Section("テーマ") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ThemeSeed.entries) { s ->
                        FilterChip(
                            selected = ui.prefs.themeSeed == s,
                            onClick = { vm.setTheme(s) },
                            label = { Text(s.label) },
                        )
                    }
                }
            }
        }

        // ---- Hidden apps ----
        if (ui.hiddenApps.isNotEmpty()) item {
            Section("非表示のアプリ") {
                ui.hiddenApps.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { vm.toggleHidden(app.packageName) }) { Text("表示する") }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text("標準ランチャーを無効化しますか？") },
            text = {
                Text(
                    "対象: ${selected.joinToString().ifEmpty { "なし（デフォルト設定のみ）" }}\n\n" +
                        "Google TV の launcherx を無効にすると、おすすめ表示や一部の設定画面への導線が使えなくなることがあります。" +
                        "問題があればこの画面の「元に戻す」、または adb で `pm enable <パッケージ>` を実行してください。"
                )
            },
            confirmButton = {
                Button(onClick = { confirm = false; vm.takeOver(selected) }, shapes = ButtonDefaults.shapes()) { Text("実行") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("キャンセル") } },
        )
    }

    LaunchedEffect(Unit) { runCatching { backFocus.requestFocus() } }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.widthIn(max = 1100.dp),
    ) {
        Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
