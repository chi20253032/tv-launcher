package com.example.m3etvlauncher.ui.components

import androidx.compose.material3.AlertDialog
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.m3etvlauncher.core.CrashLog

/** After a crash, the next start asks once whether to share the error report (nothing is sent without it). */
@Composable
fun CrashPrompt() {
    val ctx = LocalContext.current
    val underTest = remember { runCatching { Class.forName("androidx.test.runner.AndroidJUnitRunner") }.isSuccess }
    var show by remember { mutableStateOf(!underTest && CrashLog.unseen(ctx) != null) }
    if (!show) return
    fun close() { CrashLog.markSeen(ctx); show = false }
    com.example.m3etvlauncher.ui.components.M3EDialog(
        onDismissRequest = { close() },
        title = { Text("前回エラーで止まりました") },
        text = { Text("エラーの記録を共有しますか？ 共有しない限り、記録は端末の外に出ません。") },
        confirmButton = { TextButton(onClick = {
            val text = CrashLog.report(ctx)
            ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("エラーの記録", text))
            runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "エラーの記録を共有").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            close()
        }) { Text("コピー・共有") } },
        dismissButton = { TextButton(onClick = { close() }) { Text("今はしない") } },
    )
}
