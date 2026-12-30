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

private const val EDITION = "8.0"
private val NEWS = listOf(
    "スマホは連携アプリに" to "スマホ・タブレット版はホームをやめて、テレビのリモコンになりました。QR コードを読むだけでつながります",
    "スマホから何でも" to "文字入力、アプリの起動、写真・動画・ファイルの送信、テレビ画面の表示、ゲームパッド、声の操作",
    "リモコンのボタンを覚えさせる" to "余っているボタンに好きな動作を割り当てられます。長押しと 2 回押しも使えます",
    "サイドパネルとマクロ" to "動画の上に音量やタイマーを出せます。いくつもの操作を 1 回で実行できます",
    "番組表の「なぜ空？」" to "番組が出ない理由を調べて、直せるものはその場で直します",
    "調子を確かめる" to "止まっている機能を見つけて、まとめて直します",
    "家族" to "子どもの「あと 30 分」を保護者のスマホで許可できます。「ごはんだよ」も大きく出せます",
    "見た目" to "天気と季節で変わる空の背景、時計のデザイン、思い出の写真、テーマの保存、超軽量モード",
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
