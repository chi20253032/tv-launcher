package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.LauncherViewModel

private const val EDITION = "7.0"
private val NEWS = listOf(
    "再生中カード" to "曲や動画を、ホームから止める・送る・戻すができます。スマホのリモコンにも出ます",
    "スマホからテレビへ" to "共有メニューからリンクや写真をテレビに出せます。通知の表示とタッチパッドも追加しました",
    "自動化" to "時刻・アプリ・HDMI をきっかけに、音量や画面を自動で変えられます",
    "番組表" to "放送中と次の番組が時間順に並びます。始まる前に知らせることもできます",
    "スマホのホーム" to "アプリのロック、配置の保存、カテゴリ別の一覧を追加しました",
    "キーボード" to "絵文字、コピー履歴、単語の登録、片手用の配置を追加しました",
    "英語表示と読み上げ" to "設定から表示を英語にできます。読み上げでも使いやすくしました",
)

/** Shown once after updating to a big release; new installs skip it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WhatsNew(vm: LauncherViewModel, setUp: Boolean) {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("whats_new", android.content.Context.MODE_PRIVATE) }
    val underTest = remember { runCatching { Class.forName("androidx.test.runner.AndroidJUnitRunner") }.isSuccess }
    var show by remember { mutableStateOf(!underTest && sp.getString("seen", null) != EDITION) }
    if (!show) return
    fun close() { sp.edit().putString("seen", EDITION).apply(); show = false }
    if (!setUp) { androidx.compose.runtime.LaunchedEffect(Unit) { close() }; return }
    M3EDialog(
        onDismissRequest = { close() },
        icon = { Box(Modifier.size(56.dp).clip(MaterialShapes.SoftBurst.toShape()).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text(EDITION, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
        } },
        title = { Text("M3E Launcher $EDITION") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NEWS.forEach { (t, d) -> Row { Column {
                Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(d, style = MaterialTheme.typography.bodyMedium)
            } } }
        } },
        confirmButton = { TextButton(onClick = { close() }) { Text("はじめる") } },
    )
}
