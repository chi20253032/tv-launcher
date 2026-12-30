package com.example.m3etvlauncher.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteOnce
import com.example.m3etvlauncher.core.remote.RemoteProtocol
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.webLink
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.components.M3EDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.theme.LauncherTheme

/** "テレビで開く" in the phone's share sheet: sends a link or pictures to a paired TV. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::webLink)
        @Suppress("DEPRECATION") val picture = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.takeIf { it.scheme == "content" }
        val tvs = RemoteStore.get(this).tvs
        setContent { LauncherTheme(ThemeSeed.Dynamic) {
            var tv by remember { mutableStateOf(tvs.singleOrNull()) }
            var said by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(tv) { tv?.let { said = "送っています…"; said = send(it, link, picture); if (said == null) finish() } }
            M3EDialog(onDismissRequest = { finish() }, title = { Text("テレビで開く") }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        said != null -> Text(said!!)
                        link == null && picture == null -> Text("送れるのは Web のリンクと写真だけです")
                        tvs.isEmpty() -> Text("登録したテレビがありません。M3E Launcher を開いて、先にテレビとつないでください")
                        else -> tvs.forEach { t -> SettingRow(t.name) { tv = t } }
                    }
                }
            }, confirmButton = { TextButton(onClick = { finish() }) { Text("閉じる") } })
        } }
    }

    /** Null when it worked. */
    private suspend fun send(tv: Peer, link: String?, picture: Uri?): String? {
        val r = when { picture != null -> RemoteOnce.picture(this, tv, picture); link != null -> RemoteOnce.link(this, tv, link); else -> return "送れるのは Web のリンクと写真だけです" }
        val reply = r.getOrElse { return if (it is RemoteProtocol.UnknownPeer) "テレビ側で登録が消えています。もう一度つなぎ直してください" else if (it is IllegalArgumentException) "この写真は開けませんでした" else "テレビにつながりません。同じ Wi-Fi か、テレビのリモコン設定を確認してください" }
        if (!reply.ok) return reply.message.ifBlank { "テレビで開けませんでした" }
        android.widget.Toast.makeText(this, com.example.m3etvlauncher.core.tr("${tv.name} に送りました"), android.widget.Toast.LENGTH_SHORT).show()
        return null
    }
}
