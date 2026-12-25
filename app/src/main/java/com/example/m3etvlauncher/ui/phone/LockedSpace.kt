package com.example.m3etvlauncher.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.FilterChip
import com.example.m3etvlauncher.ui.components.Icon
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.core.DeviceLock
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.ui.components.M3EDialog

/** Drawer controls: order by letter or by kind, and the locked apps. */
@Composable
internal fun DrawerBar(vm: LauncherViewModel, byKind: Boolean, locked: List<AppEntry>) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(!byKind, { vm.updatePrefs { it.copy(drawerByKind = false) } }, { Text("五十音・ABC 順") })
        FilterChip(byKind, { vm.updatePrefs { it.copy(drawerByKind = true) } }, { Text("カテゴリ") }, Modifier.testTag("by_kind"))
        if (locked.isNotEmpty()) FilterChip(false, { (ctx as? MainActivity)?.let { a -> DeviceLock.ask(a, "ロックしたアプリを開く") { if (it) open = true } } }, { Text("ロック中") },
            Modifier.testTag("locked_space"), leadingIcon = { Icon(Icons.Rounded.Lock, null) })
    }
    if (!open) return
    // Closes itself when the launcher leaves the screen, so it is never found open.
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) { onStopOrDispose { open = false } }
    var free by remember { mutableStateOf<AppEntry?>(null) }
    M3EDialog(onDismissRequest = { open = false }, title = { Text("ロックしたアプリ") }, text = {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Adaptive(80.dp)) {
            items(locked.size) { i -> val a = locked[i]; PhoneAppIcon(a, { open = false; vm.launch(a.packageName) }, { free = a }) }
        }
    }, confirmButton = { TextButton(onClick = { open = false }) { Text("閉じる") } })
    free?.let { a ->
        M3EDialog(onDismissRequest = { free = null }, title = { Text(a.label) }, text = { Text("ロックを外して、ふつうの一覧に戻しますか？") },
            confirmButton = { TextButton(onClick = { free = null; vm.setLocked(a.packageName, false) }) { Text("戻す") } }, dismissButton = { TextButton(onClick = { free = null }) { Text("やめる") } })
    }
}

/** The kind an app says it is; apps that say nothing are sorted by well-known words in their name. */
internal fun kindOf(category: Int, pkg: String): String = when (category) {
    android.content.pm.ApplicationInfo.CATEGORY_GAME -> "ゲーム"
    android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> "音楽"
    android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> "動画"
    android.content.pm.ApplicationInfo.CATEGORY_IMAGE -> "写真"
    android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "連絡・SNS"
    android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "ニュース"
    android.content.pm.ApplicationInfo.CATEGORY_MAPS -> "地図・移動"
    android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "仕事・道具"
    else -> {
        val p = pkg.lowercase()
        fun any(vararg w: String) = w.any { it in p }
        when {
            any("game", "nintendo", "playstation", "steam") -> "ゲーム"
            any("music", "spotify", "radiko", "podcast", "audio") -> "音楽"
            any("youtube", "netflix", "video", "abema", "tver", "hulu", "primevideo", "disney", "nicovideo", "twitch") -> "動画"
            any("camera", "photo", "gallery") -> "写真"
            any("line.android", "messaging", "twitter", "instagram", "facebook", "discord", "slack", "whatsapp", "telegram", "contacts", "dialer", "gmail", "mail", "tiktok", "musically") -> "連絡・SNS"
            any("news") -> "ニュース"
            any("maps", "transit", "norikae", "taxi", "navi") -> "地図・移動"
            any("shop", "amazon", "mercari", "rakuten", "paypay", "wallet", "bank", "pay") -> "買い物・お金"
            any("calendar", "clock", "calculator", "docs", "drive", "settings", "files", "browser", "chrome", "notes", "keep", "vending") -> "仕事・道具"
            else -> "その他"
        }
    }
}
internal val KINDS = listOf("連絡・SNS", "動画", "音楽", "ゲーム", "写真", "買い物・お金", "地図・移動", "ニュース", "仕事・道具", "その他")
