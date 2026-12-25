package com.example.m3etvlauncher.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.material.icons.rounded.Home
import com.example.m3etvlauncher.ui.components.requestWhenReady
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.CountryProviders
import com.example.m3etvlauncher.data.TmdbItem
import com.example.m3etvlauncher.data.TmdbRepository
import com.example.m3etvlauncher.data.WatchItem
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.home.IconCard
import com.example.m3etvlauncher.ui.home.MediaCard
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(vm: LauncherViewModel, initialQuery: String, onVoice: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var q by remember(initialQuery) { mutableStateOf(initialQuery) }
    val focus = remember { FocusRequester() }
    val apps = remember(q, ui.all) {
        if (q.isBlank()) emptyList() else ui.all.filter { it.label.contains(q, ignoreCase = true) }
            .filter { !ui.prefs.profile.kids || it.packageName in ui.prefs.profile.allowed }
    }
    var media by remember { mutableStateOf<List<TmdbItem>>(emptyList()) }
    /** Recent searches, newest first (kept in prefs, max 10). */
    fun saveHistory(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        vm.updatePrefs { p -> p.copy(searchHistory = (listOf(t) + p.searchHistory.filter { it != t }).take(10)) }
    }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(q, ui.prefs.effectiveTmdbKey) {
        media = emptyList()
        if (q.length < 2 || ui.prefs.effectiveTmdbKey.isBlank() || ui.prefs.profile.kids) return@LaunchedEffect
        delay(400); loading = true
        media = runCatching { App.instance.tmdb.search(ui.prefs.effectiveTmdbKey, q) }.getOrDefault(emptyList())
        loading = false
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 56.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("アプリ・映画・番組を検索") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { saveHistory(q) }),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.width(720.dp).focusRequester(focus),
            )
            Spacer(Modifier.width(16.dp))
            FilledTonalButton(onClick = onVoice, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Mic, null); Text("  音声で検索") }
            if (loading) LoadingIndicator(Modifier.padding(start = 16.dp).size(48.dp))
        }
        LazyColumn(contentPadding = PaddingValues(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (q.isBlank() && ui.prefs.searchHistory.isNotEmpty()) item {
                Text("最近の検索", style = MaterialTheme.typography.titleLarge)
                LazyRow(contentPadding = PaddingValues(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ui.prefs.searchHistory, key = { "h$it" }) { h ->
                        FilledTonalButton(onClick = { q = h }, shapes = ButtonDefaults.shapes()) { Text(h) }
                    }
                    item(key = "clear") {
                        androidx.compose.material3.TextButton(onClick = { vm.updatePrefs { it.copy(searchHistory = emptyList()) } }) { Text("履歴を消去") }
                    }
                }
            }
            val answer = com.example.m3etvlauncher.core.Units.convert(q) ?: com.example.m3etvlauncher.core.Calc.eval(q)?.let { "$q = $it" }
            if (answer != null) item(key = "answer") {
                androidx.compose.material3.Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(answer, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp).testTag("tv_answer"))
                }
            }
            if (apps.isNotEmpty()) item {
                Text("アプリ", style = MaterialTheme.typography.titleLarge)
                LazyRow(contentPadding = PaddingValues(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(apps, key = { it.packageName }) { a -> IconCard(a, { saveHistory(q); vm.launch(a.packageName) }, { vm.go(Route.AppInfo(a.packageName)) }) }
                }
            }
            if (media.isNotEmpty()) item {
                Text("映画・番組", style = MaterialTheme.typography.titleLarge)
                LazyRow(contentPadding = PaddingValues(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(media, key = { "m${it.mediaType}${it.id}" }) { t ->
                        MediaCard(t.displayTitle, t.poster, width = 160.dp, height = 240.dp, subtitle = t.year,
                            onClick = { saveHistory(q); vm.go(Route.Detail(t.mediaType ?: "movie", t.id)) })
                    }
                }
            }
            if (q.isNotBlank() && apps.isEmpty() && media.isEmpty() && !loading) item {
                Text(
                    if (ui.prefs.effectiveTmdbKey.isBlank()) "アプリが見つかりません。映画・番組の検索は TMDB の API キーを設定すると使えます。"
                    else "見つかりませんでした", color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailScreen(vm: LauncherViewModel, type: String, id: Int) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val key = ui.prefs.effectiveTmdbKey
    var error by remember { mutableStateOf<String?>(null) }
    val item by produceState<TmdbItem?>(null, id) {
        value = runCatching { App.instance.tmdb.details(key, type, id) }.onFailure { error = it.message ?: "読み込めませんでした" }.getOrNull()
    }
    val providers by produceState(CountryProviders(), id) { value = runCatching { App.instance.tmdb.providers(key, type, id) }.getOrDefault(CountryProviders()) }
    val inList = ui.prefs.watchlist.any { it.id == id && it.type == type }
    val focus = remember { FocusRequester() }
    val installed = remember(ui.all) { ui.all.map { it.packageName }.toSet() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        val t = item
        if (t == null) {
            if (error == null) LoadingIndicator(Modifier.align(Alignment.Center).size(96.dp))
            else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("作品情報を読み込めませんでした", style = MaterialTheme.typography.headlineSmall)
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { vm.back() }, modifier = Modifier.focusRequester(focus)) { Text("戻る") }
                LaunchedEffect(Unit) { focus.requestWhenReady() }
            }
            return@Box
        }
        t.backdrop?.let { AsyncImage(it, null, Modifier.fillMaxSize().alpha(0.5f), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.surfaceContainerLowest, Color.Transparent))))
        Row(Modifier.padding(64.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            AsyncImage(t.poster, null, Modifier.width(240.dp).height(360.dp).clip(MaterialTheme.shapes.extraLarge), contentScale = ContentScale.Crop)
            androidx.compose.material3.Card(Modifier.widthIn(max = 800.dp).testTag("detail_card"), shape = MaterialTheme.shapes.extraLarge,
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(t.displayTitle, style = MaterialTheme.typography.displaySmall)
                Text(
                    listOfNotNull(t.year.ifBlank { null }, t.runtime?.let { "${it}分" }, "★ %.1f".format(t.vote), t.genres.joinToString(" / ") { it.name }.ifBlank { null })
                        .joinToString("  ・  "),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (t.genres.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    t.genres.take(4).forEach { g ->
                        androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(g.name, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
                Text(t.overview.ifBlank { "あらすじはありません。" }, style = MaterialTheme.typography.bodyLarge, maxLines = 8)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val watchable = providers.flatrate.mapNotNull { p -> TmdbRepository.PROVIDER_PACKAGES[p.name]?.takeIf { it in installed }?.let { p.name to it } }
                    watchable.forEachIndexed { i, (name, pkg) ->
                        Button(onClick = { vm.launchSearchIn(pkg, t.displayTitle) }, shapes = ButtonDefaults.shapes(),
                            modifier = if (i == 0) Modifier.focusRequester(focus) else Modifier) {
                            Icon(Icons.Rounded.PlayArrow, null); Text(" $name で見る")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            vm.updatePrefs { p ->
                                p.copy(watchlist = if (inList) p.watchlist.filter { !(it.id == id && it.type == type) } else p.watchlist + WatchItem(id, type, t.displayTitle, t.poster))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = if (watchable.isEmpty()) Modifier.focusRequester(focus) else Modifier,
                    ) {
                        Icon(if (inList) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null)
                        Text(if (inList) " ウォッチリストから外す" else " ウォッチリストに追加")
                    }
                }
                val all = (providers.flatrate.map { it.name + "（見放題）" } + providers.rent.map { it.name + "（レンタル）" } + providers.buy.map { it.name + "（購入）" }).distinct()
                if (all.isNotEmpty()) Text("配信: " + all.joinToString("、"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("データ提供: TMDB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            }
        }
        LaunchedEffect(t) { delay(100); focus.requestWhenReady() }
    }
}

@Composable
fun WatchlistScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val list = ui.prefs.watchlist
    SettingsPage("ウォッチリスト", onBack = { vm.back() },
        subtitle = if (list.isEmpty()) "まだありません。作品の詳細画面から追加できます。" else "${list.size} 作品") {
        if (list.isEmpty()) item { com.example.m3etvlauncher.ui.components.SettingRow("作品を検索する", trailing = null) { vm.go(Route.Search) } }
        list.chunked(4).forEachIndexed { i, row ->
            item(key = "w$i") {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                    row.forEach { w -> MediaCard(w.title, w.poster, width = 160.dp, height = 240.dp, onClick = { vm.go(Route.Detail(w.type, w.id)) }) }
                }
            }
        }
    }
}

/** Opens a streaming app's search for a title (falls back to just launching it). */
fun LauncherViewModel.launchSearchIn(pkg: String, title: String) {
    val search = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra("query", title)
    val ctx = App.instance
    if (search.resolveActivity(ctx.packageManager) != null) launchIntent(search) else launch(pkg)
}

@Composable
fun AllAppsScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var menu by remember { mutableStateOf<com.example.m3etvlauncher.data.AppEntry?>(null) }
    var query by remember { mutableStateOf("") }
    var sortDialog by remember { mutableStateOf(false) }
    val sort = ui.prefs.allAppsSort
    val recentOrder by produceState(emptyList<String>(), sort) {
        if (sort == com.example.m3etvlauncher.data.AppSort.Recent) value = vm.recents().map { it.packageName }
    }
    val base = ui.tvApps + ui.otherApps
    val list = remember(base, query, sort, recentOrder) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) base else base.filter { q in it.label.lowercase() || q in it.packageName.lowercase() }
        when (sort) {
            com.example.m3etvlauncher.data.AppSort.Name -> filtered.sortedBy { it.label.lowercase() }
            com.example.m3etvlauncher.data.AppSort.Recent -> com.example.m3etvlauncher.data.orderBy(filtered.sortedBy { it.label.lowercase() }, recentOrder) { it.packageName }
            com.example.m3etvlauncher.data.AppSort.Installed -> filtered.sortedByDescending {
                runCatching { ctx.packageManager.getPackageInfo(it.packageName, 0).firstInstallTime }.getOrDefault(0L)
            }
        }
    }
    val homes by vm.homes.collectAsStateWithLifecycle()
    SettingsPage("すべてのアプリ", onBack = { vm.back() }, subtitle = "${list.size} 個 ・ ${sort.label}") {
        item(key = "sort") { com.example.m3etvlauncher.ui.components.SettingRow("並べ替え", sort.label) { sortDialog = true } }
        item(key = "search") {
            androidx.compose.material3.OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text("アプリを絞り込む") },
                // Sort comes first so the field (and the TV keyboard) does not take first focus; Back on it must still leave the screen (the IME, when shown, gets Back first).
                modifier = Modifier.fillMaxWidth().testTag("apps_filter").onPreviewKeyEvent { e ->
                    if (e.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_BACK) false
                    else { if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) { if (query.isNotBlank()) query = "" else vm.back() }; true }
                },
            )
        }
        if (!ui.prefs.profile.kids && query.isBlank()) homes.forEach { h ->
            item(key = "home_${h.packageName}") {
                com.example.m3etvlauncher.ui.components.SettingRow("元のランチャー：${h.label}", "標準のランチャーは変えずに開きます",
                    androidx.compose.material.icons.Icons.Rounded.Home) { vm.openStockLauncher(h) }
            }
        }
        if (list.isEmpty()) item(key = "none") { com.example.m3etvlauncher.ui.components.SettingRow("「$query」に一致するアプリはありません", trailing = null) { query = "" } }
        list.chunked(5).forEachIndexed { i, row ->
            item(key = "row$i" + row.first().packageName) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { a -> IconCard(a, { vm.launch(a.packageName) }, { menu = a }) }
                }
            }
        }
    }
    if (sortDialog) com.example.m3etvlauncher.ui.components.ChoiceDialog("並べ替え", com.example.m3etvlauncher.data.AppSort.entries, sort, { it.label },
        { v -> vm.updatePrefs { it.copy(allAppsSort = v) } }, { sortDialog = false })
    menu?.let { a -> com.example.m3etvlauncher.ui.home.AppMenu(vm, a, a.packageName in ui.prefs.profile.favorites, ui.prefs.profile.kids) { menu = null } }
}

