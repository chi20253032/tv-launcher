package com.example.m3etvlauncher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.ui.components.ContextMenuDialog
import com.example.m3etvlauncher.ui.components.MenuAction
import com.example.m3etvlauncher.ui.components.animateFocus
import com.example.m3etvlauncher.ui.components.focusScale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    vm: LauncherViewModel,
    onOpenSettings: () -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onOpenSystemSettings: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val firstFocus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.surfaceContainer, colors.surfaceContainerLowest)))
    ) {
        if (ui.loading) {
            LoadingIndicator(Modifier.align(Alignment.Center).size(96.dp))
            return@Box
        }
        LazyColumn(
            contentPadding = PaddingValues(vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item { TopBar(onOpenSettings, onOpenSystemSettings) }

            val rows = buildList {
                if (ui.favorites.isNotEmpty()) add("お気に入り" to ui.favorites)
                if (ui.tvApps.isNotEmpty()) add("TV アプリ" to ui.tvApps)
                if (ui.otherApps.isNotEmpty()) add("その他のアプリ" to ui.otherApps)
            }
            rows.forEachIndexed { rowIndex, (title, apps) ->
                item(key = title) {
                    Column {
                        Text(
                            title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface,
                            modifier = Modifier.padding(start = 56.dp, bottom = 12.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            items(apps, key = { it.packageName }) { app ->
                                val mod = if (rowIndex == 0 && app == apps.first()) Modifier.focusRequester(firstFocus) else Modifier
                                val open = { vm.launch(app.packageName) }
                                val menu = { menuFor = app }
                                if (title == "その他のアプリ") IconCard(app, open, menu, mod)
                                else BannerCard(app, open, menu, mod)
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    }

    menuFor?.let { app ->
        val isFav = ui.prefs.favorites.contains(app.packageName)
        ContextMenuDialog(
            title = app.label,
            onDismiss = { menuFor = null },
            actions = buildList {
                add(MenuAction("開く", Icons.Rounded.PlayArrow) { vm.launch(app.packageName) })
                add(MenuAction(if (isFav) "お気に入りから外す" else "お気に入りに追加",
                    if (isFav) Icons.Rounded.StarBorder else Icons.Rounded.Star) { vm.toggleFavorite(app.packageName) })
                if (isFav) {
                    add(MenuAction("左へ移動", Icons.Rounded.ArrowBack) { vm.moveFavorite(app.packageName, -1) })
                    add(MenuAction("右へ移動", Icons.Rounded.ArrowForward) { vm.moveFavorite(app.packageName, 1) })
                }
                add(MenuAction("非表示", Icons.Rounded.VisibilityOff) { vm.toggleHidden(app.packageName) })
                add(MenuAction("アプリ情報", Icons.Rounded.Info) { onAppInfo(app.packageName) })
                add(MenuAction("アンインストール", Icons.Rounded.Delete) { onUninstall(app.packageName) })
            },
        )
    }
}

@Composable
private fun TopBar(onOpenSettings: () -> Unit, onOpenSystemSettings: () -> Unit) {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1_000) } }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat("M月d日 (E)", Locale.JAPAN).format(now) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(time, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(date, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        TopIcon(Icons.Rounded.Tune, "ランチャー設定", onOpenSettings)
        Spacer(Modifier.width(16.dp))
        TopIcon(Icons.Rounded.Settings, "システム設定", onOpenSystemSettings)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TopIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val p by animateFocus(focused)
    FilledIconButton(
        onClick = onClick,
        interactionSource = source,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.size(56.dp).focusScale(p, 1.15f),
    ) { Icon(icon, desc) }
}
