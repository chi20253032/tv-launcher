package com.example.m3etvlauncher.ui.settings

import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.core.remote.PairLink
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.remote.RemoteServer
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.service.RemoteService
import com.example.m3etvlauncher.shizuku.ShizukuState
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.SwitchRow
import com.example.m3etvlauncher.ui.components.header
import kotlinx.coroutines.delay

/** On the TV: turn the remote on, allow phones, remove them. Phones can pair only while this screen is open. */
@Composable
fun RemoteScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val data by RemoteStore.data.collectAsStateWithLifecycle()
    val asking by RemoteServer.asking.collectAsStateWithLifecycle()
    val connected by RemoteServer.connected.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RemoteStore.get(ctx) }
    DisposableEffect(Unit) { RemoteServer.pairingOpen.value = true; RemoteServer.newQr(); onDispose { RemoteServer.pairingOpen.value = false; RemoteServer.qr.value = null; RemoteServer.asking.value?.answer?.complete(false) } }
    val on = data?.enabled == true
    SettingsPage("スマホリモコン", onBack = { vm.back() }, subtitle = if (on) "スマホに M3E Launcher を入れて開き、この QR コードを読み取ってください。新しいスマホは、この画面を開いている間だけつなげます" else "同じ Wi-Fi のスマホからテレビを操作できます") {
        item { SwitchRow("スマホからの操作を受け付ける", "通信は暗号化されます。許可したスマホだけが操作できます", checked = on, icon = Icons.Rounded.Phonelink) { v ->
            RemoteStore.update(ctx) { it.copy(enabled = v) }; RemoteService.sync(ctx)
        } }
        if (on && shizuku != ShizukuState.Ready) item { SettingRow("Shizuku が使えません", "ボタン操作には Shizuku が必要です。文字入力は M3E キーボードでも使えます", trailing = null) { vm.go(com.example.m3etvlauncher.core.Route.LauncherSettings) } }
        if (on) item { SwitchRow("スマホの通知を画面の隅に出す", "スマホ側で選んだアプリの通知だけが出ます", checked = data?.showNotes == true) { v -> RemoteStore.update(ctx) { it.copy(showNotes = v) } } }
        if (on) item(key = "qr") {
            val token by RemoteServer.qr.collectAsStateWithLifecycle()
            val link by androidx.compose.runtime.produceState<String?>(null, token) { value = null; while (value == null) { val t = token; val h = RemoteServer.address(ctx)
                if (t != null && h != null && RemoteServer.port > 0) value = PairLink.make(h, RemoteServer.port, t, RemoteStore.deviceName(ctx)); kotlinx.coroutines.delay(500) } }
            val img = remember(link) { link?.let { qrBitmap(it, 480) } }
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(androidx.compose.ui.graphics.Color.White, androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).padding(14.dp).size(190.dp).testTag("pair_qr"), contentAlignment = Alignment.Center) {
                    if (img != null) androidx.compose.foundation.Image(img.asImageBitmap(), com.example.m3etvlauncher.core.tr("スマホとつなぐ QR コード"), Modifier.size(190.dp)) else Text("準備中…", color = androidx.compose.ui.graphics.Color.Black)
                }
                Text("1. スマホを同じ Wi-Fi につなぐ\n2. スマホで M3E Launcher を開く\n3.「QR コードを読み取る」を押してここに向ける", Modifier.weight(1f))
            }
        }
        val phones = data?.phones.orEmpty()
        if (phones.isNotEmpty()) header("許可したスマホ")
        phones.forEach { p -> item(key = p.id) {
            var ask by remember { mutableStateOf(false) }
            SettingRow(p.name, (if (p.id in connected) "接続中" else "未接続") + if (p.parent) " ・ 保護者のスマホ" else "", Icons.Rounded.Smartphone, trailing = null) { ask = true }
            if (ask) ChoiceDialog(p.name, listOf(if (p.parent) "保護者のスマホをやめる" else "保護者のスマホにする", "削除（操作できなくなります）"), null, { it }, onSelect = { w ->
                RemoteStore.update(ctx) { d -> d.copy(phones = if (w.startsWith("削除")) d.phones.filter { it.id != p.id } else d.phones.map { if (it.id == p.id) it.copy(parent = !p.parent) else it }) } }, onDismiss = { ask = false })
        } }
    }
    asking?.let { a ->
        M3EDialog(onDismissRequest = { a.answer.complete(false) }, title = { Text("「${a.name}」を許可しますか？") },
            text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("スマホに同じ番号が出ているときだけ許可してください。")
                Text(a.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp).testTag("pair_code"))
            } },
            confirmButton = { TextButton(onClick = { a.answer.complete(true) }) { Text("同じ番号なので許可") } },
            dismissButton = { TextButton(onClick = { a.answer.complete(false) }) { Text("許可しない") } })
    }
}

