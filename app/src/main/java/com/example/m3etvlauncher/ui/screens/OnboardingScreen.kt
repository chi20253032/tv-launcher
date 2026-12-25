package com.example.m3etvlauncher.ui.screens

import com.example.m3etvlauncher.ui.components.requestWhenReady
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.toShape
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Privileges
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    var step by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    fun finish() { vm.updatePrefs { it.copy(onboardingDone = true) }; vm.replace(Route.Home) }

    // Backups left by a previous install (Shizuku location or Downloads); looked up once Shizuku is ready.
    var backups by remember { mutableStateOf<List<com.example.m3etvlauncher.core.Backup.Found>?>(null) }
    LaunchedEffect(step, shizuku) {
        if (step == 2) backups = com.example.m3etvlauncher.core.Backup.find(ctx)
    }
    val latest = backups?.firstOrNull()
    // Result messages belong to the step that produced them; they must never push the next step's
    // buttons off screen (the long permission list used to hide the "replace launcher" step).
    var logStep by remember { mutableIntStateOf(-1) }
    var granted by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }
    LaunchedEffect(step) { if (logStep != step) vm.clearLog() }

    data class Step(val title: String, val body: String, val primary: String, val action: () -> Unit)
    val steps = listOf(
        Step("ようこそ", "M3E Launcher は Material 3 Expressive で作られた Android TV 用のホームです。\nいくつかの準備をしましょう。", "はじめる") { step++ },
        Step(
            "Shizuku に接続",
            when (shizuku) {
                ShizukuState.NotRunning -> "Shizuku アプリを入れて、ワイヤレスデバッグか adb でサービスを開始してください。開始したら「再確認」を押します。"
                ShizukuState.NoPermission -> "「許可」を押して、Shizuku の権限を与えてください。"
                ShizukuState.Ready -> "接続できました。"
            },
            when (shizuku) { ShizukuState.NotRunning -> "再確認"; ShizukuState.NoPermission -> "許可"; ShizukuState.Ready -> "次へ" },
        ) {
            when (shizuku) { ShizukuState.NotRunning -> ShizukuManager.refresh(); ShizukuState.NoPermission -> ShizukuManager.requestPermission(); ShizukuState.Ready -> step++ }
        },
        Step(
            "前の設定を復元",
            when {
                backups == null -> "バックアップを探しています…"
                latest != null -> "前のバックアップが見つかりました。\n${latest.source.label}: ${latest.summary}\n\nお気に入り・プロフィール・テーマなどを元に戻せます。"
                else -> "バックアップは見つかりませんでした。" +
                    (if (shizuku != ShizukuState.Ready) "\nShizuku に接続すると、アンインストール前の設定を探せます。" else "") +
                    "\n設定の「バックアップ」で自動バックアップをオンにすると、次回から復元できます。"
            },
            if (latest != null && !restored) "復元する" else "次へ",
        ) {
            val f = latest
            if (f != null && !restored) {
                logStep = step
                vm.runShell {
                    com.example.m3etvlauncher.core.App.instance.prefs.update { com.example.m3etvlauncher.core.Backup.merge(it, f.envelope).copy(onboardingDone = false) }
                    restored = true
                    "復元しました"
                }
            } else step++
        },
        Step("権限をまとめて付与", "通知・使用状況・Bluetooth・マイク・写真・番組情報の権限を Shizuku で付与します。", if (granted) "次へ" else "付与する") {
            if (granted) step++ else {
                logStep = step
                vm.runShell {
                    val r = Privileges.grantAll(ctx)
                    granted = true
                    val failed = r.filterNot { it.second }.map { it.first }
                    "${r.size - failed.size} / ${r.size} 件の権限を付与しました" +
                        if (failed.isEmpty()) "" else "（付与できなかった: ${failed.joinToString("・")}。Shizuku がなくても基本機能は使えます）"
                }
            }
        },
        Step("標準ランチャーを置き換え", "このアプリをデフォルトのホームにして、標準ランチャーを無効化します。\nいつでも設定の「元に戻す」で戻せます。", "置き換える") {
            vm.takeOver(vm.homes.value.filter { it.known && vm.homesEnabled.value[it.packageName] == true }.map { it.packageName }.toSet()); step++
        },
        Step("準備完了", "ホームの右上から、検索・通知・クイック設定・設定を開けます。\nアプリを長押し（またはメニューキー）で操作メニューが出ます。", "ホームへ") { finish() },
    )
    val s = steps[step.coerceIn(steps.indices)]

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.Center) {
        AnimatedContent(step, label = "step") { _ ->
            Column(Modifier.widthIn(max = 820.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(48.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer))
                Text("${step + 1} / ${steps.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(s.title, style = MaterialTheme.typography.displaySmall)
                Text(s.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                log?.takeIf { logStep == step }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = s.action, enabled = !busy, shapes = ButtonDefaults.shapes(), modifier = Modifier.focusRequester(focus)) { Text(s.primary) }
                    if (step in 1..4) OutlinedButton(onClick = { step++ }, shapes = ButtonDefaults.shapes()) { Text("スキップ") }
                    if (busy) LoadingIndicator(Modifier.size(48.dp))
                }
            }
        }
    }
    LaunchedEffect(step) { focus.requestWhenReady() }
}
