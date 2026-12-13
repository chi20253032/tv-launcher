package com.example.m3etvlauncher.ui.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.service.NotificationService
import com.example.m3etvlauncher.ui.home.AppMenu
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** True when the phone/tablet UI is shown. */
val LocalPhoneUi = androidx.compose.runtime.compositionLocalOf { false }

/** One app icon with its label, for touch. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneAppIcon(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, showLabel: Boolean = true) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp)
            .semantics { contentDescription = app.label }
            .testTag("phone_app_${app.packageName}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(app.icon, null, Modifier.size(52.dp))
        if (showLabel) Text(
            app.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** Phone home: clock & weather, pages of apps, a dock of favorites; swipe up for all apps. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneHome(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val notifs by NotificationService.items.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val now by produceState(Date()) { while (true) { value = Date(); delay(1_000) } }
    val p = ui.prefs
    val dock = (ui.favorites.ifEmpty { (ui.tvApps + ui.otherApps) }).take(5)
    val pageApps = (ui.otherApps + ui.tvApps).filter { a -> dock.none { it.packageName == a.packageName } }
    val pages = pageApps.chunked(20).ifEmpty { listOf(emptyList()) }
    val pager = rememberPagerState { pages.size }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest).systemBarsPadding()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -120f) vm.go(Route.AllApps) }) { _, dy -> total += dy }
            }
            .testTag("phone_home"),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), style = MaterialTheme.typography.displayMedium)
                    Text(SimpleDateFormat("M月d日 (E)", Locale.JAPAN).format(now) + (weather?.let { "  ${it.emoji} ${it.tempC.toInt()}° ${p.weatherCity}" } ?: ""),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!p.profile.kids) {
                    FilledTonalIconButton(onClick = { vm.go(Route.Notifications) }) {
                        androidx.compose.material3.BadgedBox(badge = { if (notifs.isNotEmpty()) androidx.compose.material3.Badge { Text("${notifs.size}") } }) {
                            Icon(Icons.Rounded.Notifications, "通知")
                        }
                    }
                    FilledTonalIconButton(onClick = { vm.go(Route.Settings) }) { Icon(Icons.Rounded.Settings, "設定") }
                }
            }
            Surface(
                onClick = { vm.go(Route.Search) }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).height(52.dp).semantics { contentDescription = "検索" },
            ) {
                Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(12.dp))
                    Text("アプリや作品を検索", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().testTag("phone_pages")) { page ->
                LazyVerticalGrid(
                    GridCells.Fixed(4), contentPadding = PaddingValues(horizontal = 12.dp), userScrollEnabled = false,
                    verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize(),
                ) {
                    items(pages[page], key = { it.packageName }) { a ->
                        Box(contentAlignment = Alignment.Center) { PhoneAppIcon(a, { vm.launch(a.packageName) }, { menuFor = a }) }
                    }
                }
            }
            if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i ->
                    Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                }
            }
            Surface(
                shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("phone_dock"),
            ) {
                Row(Modifier.padding(vertical = 8.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    dock.forEach { a -> PhoneAppIcon(a, { vm.launch(a.packageName) }, { menuFor = a }, showLabel = false) }
                    FilledTonalIconButton(onClick = { vm.go(Route.AllApps) }, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.Apps, "すべてのアプリ") }
                }
            }
        }
    }
    menuFor?.let { a -> AppMenu(vm, a, a.packageName in p.profile.favorites, p.profile.kids) { menuFor = null } }
}

/** Phone app drawer: search box and a grid of every app. */
@Composable
fun PhoneDrawer(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val apps = remember(ui.tvApps, ui.otherApps, q) {
        val t = q.trim().lowercase()
        (ui.tvApps + ui.otherApps).filter { t.isEmpty() || t in it.label.lowercase() || t in it.packageName.lowercase() }.sortedBy { it.label.lowercase() }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest).systemBarsPadding().testTag("phone_drawer")) {
        OutlinedTextField(q, { q = it }, singleLine = true, label = { Text("アプリを検索") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("apps_filter"))
        if (apps.isEmpty()) Text("「$q」に一致するアプリはありません", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyVerticalGrid(GridCells.Adaptive(84.dp), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(apps, key = { it.packageName }) { a ->
                Box(contentAlignment = Alignment.Center) { PhoneAppIcon(a, { vm.launch(a.packageName) }, { menuFor = a }) }
            }
        }
    }
    menuFor?.let { a -> AppMenu(vm, a, a.packageName in ui.prefs.profile.favorites, ui.prefs.profile.kids) { menuFor = null } }
}
