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
import androidx.compose.material3.Text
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
import com.example.m3etvlauncher.data.ThemeSeed

private const val EDITION = "6.0"
private val NEWS = listOf(
    "漢字変換" to "M3E キーボードで漢字に変換できます。スマホではフリック入力も使えます",
    "スマホのホーム" to "ウィジェットを好きな場所と大きさで置けます。横画面にも対応しました",
    "テレビのホーム" to "選んだ作品やアプリが上に大きく出ます。時間帯に合うアプリの行も増えました",
    "スマホリモコン" to "同じ Wi-Fi のスマホからテレビを操作し、文字を打てます（設定からオン）",
    "記念のテーマとアイコン" to "オーロラの色と、バースト・ハート・ゴーストの形を追加しました",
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
        dismissButton = { TextButton(onClick = { vm.updatePrefs { it.copy(themeSeed = ThemeSeed.Aurora) }; close() }) { Text("記念テーマにする") } },
    )
}
