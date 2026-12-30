package com.example.m3etvlauncher.ui.home

import androidx.compose.ui.focus.focusRestorer
import androidx.compose.material.icons.rounded.Palette
import kotlinx.coroutines.launch
import com.example.m3etvlauncher.ui.components.requestWhenReady
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.BackgroundMode
import com.example.m3etvlauncher.data.HomeRow
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.data.TmdbItem
import com.example.m3etvlauncher.service.NotificationService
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
fun HomeScreen(vm: LauncherViewModel, onVoice: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val watchNext by vm.watchNext.collectAsStateWithLifecycle()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val recent by vm.recentApps.collectAsStateWithLifecycle()
    val focused by vm.focusedApp.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var homeHasFocus by remember { mutableStateOf(false) }
    var folderFocused by remember { mutableStateOf(false) }
    // What the panel above the rows shows: a programme or title, else the focused app.
    var media by remember { mutableStateOf<Hero?>(null) }
    fun onApp(a: AppEntry) { media = null; vm.onAppFocused(a) }
    val suggested by vm.suggested.collectAsStateWithLifecycle()
    val playing by com.example.m3etvlauncher.core.NowPlaying.track.collectAsStateWithLifecycle()
    // Becomes true once a card has had focus; before that, focus on the top bar is Compose's default, not the user's choice.
    var cardFocusedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(focused, folderFocused) { if (focused != null || folderFocused) cardFocusedOnce = true }
    val firstFocus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    val prefs = ui.prefs
    val firstPkg = prefs.rows.filter { it.visible }.firstNotNullOfOrNull { rs ->
        when (rs.row) {
            HomeRow.Favorites -> ui.favorites.firstOrNull()?.let { "f" + it.packageName }
            HomeRow.Recent -> recent.firstOrNull()?.let { "r" + it.packageName }
            HomeRow.Suggested -> suggested.firstOrNull()?.let { "s" + it.packageName }
            HomeRow.Folders -> if (prefs.profile.kids) null else prefs.profile.folders.firstOrNull { !it.asRow }?.let { "fd" + it.id }
            HomeRow.TvApps -> ui.tvApps.firstOrNull()?.let { "tv" + it.packageName }
            HomeRow.OtherApps -> ui.otherApps.firstOrNull()?.let { "o" + it.packageName }
            else -> null
        }
    }
    val kidsLocked by vm.kidsLocked.collectAsStateWithLifecycle()
    val tvCtx = androidx.compose.ui.platform.LocalContext.current
    var tvWidgetPicker by remember { mutableStateOf(false) }
    var tvWidgetMenu by remember { mutableStateOf<com.example.m3etvlauncher.data.PhoneWidget?>(null) }
    tvWidgetMenu?.let { w ->
        fun size(r: Int) { vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { if (it.id == w.id) it.copy(rows = r.coerceIn(1, 4)) else it }) }; tvWidgetMenu = null }
        com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = { tvWidgetMenu = null },
            title = { Text("ウィジェット") },
            text = { androidx.compose.foundation.layout.Column {
                androidx.compose.material3.TextButton(onClick = { size(w.rows + 1) }) { Text("大きくする") }
                androidx.compose.material3.TextButton(onClick = { size(w.rows - 1) }) { Text("小さくする") }
            } },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.filter { it.id != w.id }) }; tvWidgetMenu = null }) { Text("外す") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { tvWidgetMenu = null }) { Text("閉じる") } })
    }
    if (tvWidgetPicker) {
        val list = remember { com.example.m3etvlauncher.core.Widgets.providers(tvCtx) }
        com.example.m3etvlauncher.ui.components.ChoiceDialog("ウィジェットを追加", list, null,
            { "${com.example.m3etvlauncher.core.Widgets.appLabel(tvCtx, it)}：${it.loadLabel(tvCtx.packageManager)}" },
            onSelect = { (tvCtx as? com.example.m3etvlauncher.MainActivity)?.addWidget(it) }, onDismiss = { tvWidgetPicker = false })
    }
    val trending by produceState<List<TmdbItem>>(emptyList(), prefs.effectiveTmdbKey) {
        if (prefs.effectiveTmdbKey.isNotBlank()) value = runCatching { App.instance.tmdb.trending(prefs.effectiveTmdbKey) }.getOrDefault(emptyList())
    }

    Box(Modifier.fillMaxSize().background(colors.surfaceContainerLowest)) {
        // Backdrop: blurred banner of the focused app (API 31+ blur), plus scrim.
        val bg = if (prefs.ultraLight) BackgroundMode.None else prefs.backgroundMode
        when (bg) {
            BackgroundMode.Generated -> GeneratedBackdrop(focused, prefs.backdropStyle, prefs.backdropMotion && !prefs.calmMotion,
                colors.surfaceContainerLowest, Modifier.fillMaxSize(), dark = prefs.effectiveThemeMode != com.example.m3etvlauncher.data.ThemeMode.Light,
                palette = prefs.paletteStyle, manual = focused?.let { prefs.appSeeds[it.packageName] })
            else -> Unit
        }
        // Resting on an app for a moment fades its banner in over the generated backdrop, like a preview.
        if (bg == BackgroundMode.Generated && prefs.backdropStyle != com.example.m3etvlauncher.data.BackdropStyle.Sky && !prefs.noBlur) {
            val resting by produceState<AppEntry?>(null, focused) { value = null; kotlinx.coroutines.delay(1500); value = focused }
            Crossfade(resting?.banner, label = "preview") { b ->
                if (b != null) Image(b, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.22f).let { if (Build.VERSION.SDK_INT >= 31) it.blur(40.dp) else it }.testTag("banner_preview"))
            }
        }
        when (bg) {
            BackgroundMode.Banner -> if (!prefs.noBlur) Crossfade(focused?.banner, label = "backdrop") { b ->
                if (b != null) Image(
                    b, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.35f).let { if (Build.VERSION.SDK_INT >= 31) it.blur(60.dp) else it },
                )
            }
            BackgroundMode.Image -> if (prefs.backgroundUrl.isNotBlank())
                AsyncImage(prefs.backgroundUrl, null, Modifier.fillMaxSize().alpha(0.6f), contentScale = ContentScale.Crop)
            BackgroundMode.None, BackgroundMode.Generated -> Unit
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, colors.surfaceContainerLowest.copy(alpha = 0.9f)))))

        if (ui.loading) {
            LoadingIndicator(Modifier.align(Alignment.Center).size(96.dp))
            return@Box
        }
        if (kidsLocked) {
            KidsLockedScreen(vm)
            return@Box
        }

        // The top bar stays fixed above the rows (inside the TV safe area) instead of scrolling away,
        // which cut the clock off at the top edge on dense screens.
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        // The list keeps its place when a row appears above it, which would hide the card: show it if we are at the top.
        LaunchedEffect(playing != null) {
            if (playing == null) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            if (listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
        }
        // Rows that arrive together would push the ones above out of sight. At the top, the list stays at the top;
        // asked for before the new rows are measured, so nothing jumps.
        val above = listOf(playing != null, watchNext.isEmpty(), ui.favorites.isEmpty(), suggested.isEmpty(), recent.isEmpty(), channels.size, ui.tvApps.isEmpty(), prefs.rows)
        var arranged by remember { mutableStateOf(above) }
        androidx.compose.runtime.SideEffect { if (arranged != above) { arranged = above; if (listState.firstVisibleItemIndex == 0) listState.requestScrollToItem(0) } }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // Back on Home: scroll to the top and focus the first card, instead of doing nothing.
        androidx.activity.compose.BackHandler(enabled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            scope.launch { listState.animateScrollToItem(0); firstFocus.requestWhenReady() }
        }
        // On low screens the rows need the space more.
        val showHero = prefs.heroPanel && !prefs.ultraLight && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 500
        val hero = media ?: focused?.let { Hero(it.label, "", it.banner, icon = it.icon) }
        if (showHero && !prefs.noBlur) HeroImage(hero?.image, Modifier.align(Alignment.TopEnd))
        androidx.compose.runtime.CompositionLocalProvider(LocalCardScale provides prefs.cardSize.scale) {
        Column(Modifier.fillMaxSize().onFocusChanged { homeHasFocus = it.hasFocus }) {
        Box(Modifier.padding(top = 27.dp, bottom = 8.dp)) { TopBar(vm, onVoice) }
        if (showHero) HeroPanel(hero)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.weight(1f).testTag("home_list"),
        ) {

            prefs.rows.filter { it.visible && !(prefs.ultraLight && it.row in setOf(HomeRow.WatchNext, HomeRow.Channels, HomeRow.Trending)) }.forEach { rs ->
                // Every row may have a card size of its own.
                fun row(title: String, key: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = sizedRow(title, key, rs.size?.scale, content)
                when (rs.row) {
                    HomeRow.NowPlaying -> playing?.let { t -> row("再生中", "now") { item(key = "now") {
                        com.example.m3etvlauncher.ui.components.NowPlayingCard(t, Modifier.width(480.dp), onOpen = { if (!com.example.m3etvlauncher.core.NowPlaying.open(tvCtx)) vm.launch(t.pkg) },
                            onFocused = { media = Hero(t.title, t.artist, t.art?.let { b -> runCatching { b.asImageBitmap() }.getOrNull() }) }) { com.example.m3etvlauncher.core.NowPlaying.send(it) }
                    } } }
                    HomeRow.WatchNext -> if (!prefs.profile.kids && watchNext.isNotEmpty()) row("続きを見る", "wn") {
                        itemsIndexed(watchNext, key = { i, _ -> "wn$i" }) { _, p ->
                            MediaCard(p.title, p.poster, onClick = { vm.launchIntent(App.instance.tv.intentFor(p)) },
                                subtitle = p.description, previewVideo = p.previewVideo.takeIf { prefs.previewVideos && !prefs.noVideo },
                                onFocused = { media = Hero(p.title, p.description, p.poster) })
                        }
                    }
                    HomeRow.Favorites -> if (ui.favorites.isNotEmpty()) row("お気に入り", "fav") {
                        items(ui.favorites, key = { "f" + it.packageName }) { app ->
                            val mod = if (firstPkg == "f" + app.packageName) Modifier.focusRequester(firstFocus) else Modifier
                            BannerCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                        }
                    }
                    HomeRow.Folders -> {
                      // Folders marked "as row" become their own named rows of apps.
                      if (!prefs.profile.kids) prefs.profile.folders.filter { it.asRow }.forEach { f ->
                        val members = f.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
                        if (members.isNotEmpty()) row(f.name, "custom_" + f.id) {
                          val scale = (f.cardSize ?: rs.size ?: prefs.cardSize).scale
                          items(members, key = { "c" + f.id + it.packageName }) { app ->
                            androidx.compose.runtime.CompositionLocalProvider(LocalCardScale provides scale) {
                                if (app.banner != null) BannerCard(app, { vm.launch(app.packageName) }, { menuFor = app }) { onApp(app) }
                                else IconCard(app, { vm.launch(app.packageName) }, { menuFor = app }) { onApp(app) }
                            }
                            }
                        }
                      }
                      if (!prefs.profile.kids && prefs.profile.folders.any { !it.asRow }) row("フォルダ", "folders") {
                        items(prefs.profile.folders.filter { !it.asRow }, key = { "fd" + it.id }) { f ->
                            val members = f.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
                            val mod = if (firstPkg == "fd" + f.id) Modifier.focusRequester(firstFocus) else Modifier
                            FolderCard(f.name, members, mod, onFocused = { folderFocused = true; media = Hero(f.name, members.joinToString("、") { it.label }, null, "アプリ ${members.size} 個") }) { vm.go(Route.Folder(f.id)) }
                        }
                      }
                    }
                    HomeRow.Suggested -> if (suggested.isNotEmpty()) row(suggestedTitle(), "suggested") {
                        items(suggested, key = { "s" + it.packageName }) { app ->
                            val mod = if (firstPkg == "s" + app.packageName) Modifier.focusRequester(firstFocus) else Modifier
                            if (app.banner != null) BannerCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                            else IconCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                        }
                    }
                    HomeRow.Recent -> if (recent.isNotEmpty()) row("最近使ったアプリ", "recent") {
                        items(recent, key = { "r" + it.packageName }) { app ->
                            val mod = if (firstPkg == "r" + app.packageName) Modifier.focusRequester(firstFocus) else Modifier
                            if (app.banner != null) BannerCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                            else IconCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                        }
                    }
                    HomeRow.Trending -> if (!prefs.profile.kids && trending.isNotEmpty()) row("話題の作品", "trend") {
                        items(trending, key = { "t${it.mediaType}${it.id}" }) { t ->
                            MediaCard(t.displayTitle, t.poster, width = 160.dp, height = 240.dp, subtitle = t.year,
                                onClick = { vm.go(Route.Detail(t.mediaType ?: "movie", t.id)) },
                                onFocused = { media = Hero(t.displayTitle, t.overview, t.backdrop ?: t.poster, listOf(t.year, if (t.vote > 0) "★ %.1f".format(t.vote) else "").filter { it.isNotBlank() }.joinToString("  ")) })
                        }
                    }
                    HomeRow.Channels -> if (!prefs.profile.kids) channels.forEach { ch ->
                        row(ch.name.ifBlank { ch.packageName }, "ch${ch.id}") {
                            itemsIndexed(ch.programs, key = { i, _ -> "c${ch.id}_$i" }) { _, p ->
                                MediaCard(p.title, p.poster, onClick = { vm.launchIntent(App.instance.tv.intentFor(p)) },
                                    subtitle = p.description, previewVideo = p.previewVideo.takeIf { prefs.previewVideos && !prefs.noVideo },
                                onFocused = { media = Hero(p.title, p.description, p.poster) })
                            }
                        }
                    }
                    HomeRow.TvApps -> if (ui.tvApps.isNotEmpty()) row("TV アプリ", "tv") {
                        items(ui.tvApps, key = { "tv" + it.packageName }) { app ->
                            val mod = if (firstPkg == "tv" + app.packageName) Modifier.focusRequester(firstFocus) else Modifier
                            BannerCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                        }
                    }
                    HomeRow.Widgets -> if (!prefs.profile.kids) row("ウィジェット", "widgets") {
                        val ws = prefs.phoneWidgets.filter { com.example.m3etvlauncher.core.Widgets.info(tvCtx, it.id) != null }
                        items(ws, key = { "w" + it.id }) { w ->
                            // Long press: bigger, smaller or remove. Width follows the size.
                            androidx.compose.material3.Card(Modifier.width((220 + 100 * w.rows).dp), shape = MaterialTheme.shapes.extraLarge) {
                                com.example.m3etvlauncher.ui.components.WidgetView(w, onLongPress = { tvWidgetMenu = w })
                            }
                        }
                        item(key = "w_add") {
                            androidx.compose.material3.FilledTonalButton(onClick = { tvWidgetPicker = true }, modifier = Modifier.testTag("tv_widget_add")) { Text("ウィジェットを追加") }
                        }
                    }
                    HomeRow.Custom -> prefs.profile.customRows.forEach { cr ->
                        val list = cr.apps.mapNotNull { pk -> ui.all.firstOrNull { it.packageName == pk } }
                            .filter { !prefs.profile.kids || it.packageName in prefs.profile.allowed }
                        if (list.isNotEmpty()) row(cr.name, "c" + cr.id) {
                            items(list, key = { "c${cr.id}_" + it.packageName }) { app ->
                                IconCard(app, { vm.launch(app.packageName) }, { menuFor = app }) { onApp(app) }
                            }
                        }
                    }
                    HomeRow.OtherApps -> if (ui.otherApps.isNotEmpty()) row("その他のアプリ", "other") {
                        items(ui.otherApps, key = { "o" + it.packageName }) { app ->
                            val mod = if (firstPkg == "o" + app.packageName) Modifier.focusRequester(firstFocus) else Modifier
                            IconCard(app, { vm.launch(app.packageName) }, { menuFor = app }, mod) { onApp(app) }
                        }
                    }
                }
            }
        }
        }
        }
        val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(firstPkg, vm.homeFocusTick.intValue, windowFocused, menuFor) {
            if (!windowFocused || menuFor != null) return@LaunchedEffect
            delay(150)
            if (homeHasFocus && cardFocusedOnce) return@LaunchedEffect   // Compose restored the previous focus; keep it
            vm.clearFocusedApp(); folderFocused = false
            repeat(20) {
                delay(100)
                if (vm.focusedApp.value != null || folderFocused) return@LaunchedEffect
                firstFocus.requestWhenReady(attempts = 3)
            }
        }
    }

    menuFor?.let { app -> AppMenu(vm, app, ui.prefs.profile.favorites.contains(app.packageName), ui.prefs.profile.kids) { menuFor = null } }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sizedRow(
    title: String,
    key: String,
    scale: Float?,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) = item(key = "row_$key") {
    androidx.compose.runtime.CompositionLocalProvider(LocalCardScale provides (scale ?: LocalCardScale.current)) {
    // Each row rises into place with a spatial spring the first time it appears (as the list loads or scrolls).
    val calm = com.example.m3etvlauncher.ui.components.LocalCalmMotion.current
    val appear = remember { androidx.compose.animation.core.Animatable(if (calm) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { appear.animateTo(1f, com.example.m3etvlauncher.ui.components.Motion.slowSpatial()) }
    Column(Modifier.graphicsLayer { translationY = (1f - appear.value) * 48.dp.toPx(); alpha = appear.value.coerceIn(0f, 1f) }) {
        Text(
            title, style = MaterialTheme.typography.titleLarge,
            // Row titles lean toward the accent, so they follow the focused app's color.
            color = androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary, 0.35f),
            modifier = Modifier.padding(start = 56.dp, bottom = 8.dp),
        )
        LazyRow(
            // Moving up or down into a row comes back to the card last focused in it.
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            content = content,
        )
    }
    }
}

@Composable
fun AppMenu(vm: LauncherViewModel, app: AppEntry, isFav: Boolean, kids: Boolean, folderId: String? = null, onDismiss: () -> Unit) {
    var folderPick by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var colorPick by remember { mutableStateOf(false) }
    var iconPick by remember { mutableStateOf(false) }
    var rowPick by remember { mutableStateOf(false) }
    var newRow by remember { mutableStateOf(false) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    fun editRows(f: (List<com.example.m3etvlauncher.data.AppFolder>) -> List<com.example.m3etvlauncher.data.AppFolder>) {
        val id = ui.prefs.profile.id
        vm.updatePrefs { p -> p.copy(profiles = p.profiles.map { if (it.id == id) it.copy(customRows = f(it.customRows)) else it }) }
    }
    if (rowPick) {
        val rows = ui.prefs.profile.customRows
        com.example.m3etvlauncher.ui.components.ChoiceDialog("自分の行に追加", rows.map { it.id } + "", null,
            { id -> rows.firstOrNull { it.id == id }?.name ?: "＋ 新しい行" },
            onSelect = { id -> if (id.isEmpty()) newRow = true else { editRows { l -> l.map { if (it.id == id && app.packageName !in it.apps) it.copy(apps = it.apps + app.packageName) else it } }; onDismiss() } },
            onDismiss = { rowPick = false })
        if (!newRow) return
    }
    if (newRow) {
        com.example.m3etvlauncher.ui.components.TextInputDialog("新しい行", label = "行の名前",
            onConfirm = { name -> editRows { it + com.example.m3etvlauncher.data.AppFolder(name = name.ifBlank { "自分の行" }, apps = listOf(app.packageName)) }; onDismiss() },
            onDismiss = onDismiss)
        return
    }
    if (iconPick) {
        val actx = androidx.compose.ui.platform.LocalContext.current
        val opts = listOf("" to "全体の設定に合わせる", "original" to "元のアイコン", "photo" to "写真・画像から選ぶ…") + com.example.m3etvlauncher.core.IconShapes.entries()
        com.example.m3etvlauncher.ui.components.ChoiceDialog("${app.label} のアイコン", opts, opts.firstOrNull { it.first == (ui.prefs.appIcons[app.packageName] ?: "") }, { it.second },
            onSelect = { (id, _) ->
                if (id == "photo") { if ((actx as? com.example.m3etvlauncher.MainActivity)?.pickIcon(app.packageName) != true) vm.runShell { "画像を選ぶアプリがありません" } }
                else vm.updatePrefs { p -> p.copy(appIcons = if (id.isEmpty()) p.appIcons - app.packageName else p.appIcons + (app.packageName to id)) }
                onDismiss()
            },
            onDismiss = onDismiss)
        return
    }
    if (colorPick) {
        val found = remember(app.packageName) { appSeedCandidates(app) }
        val opts = listOf<Pair<String, Int?>>("自動" to null) + found.mapIndexed { i, c -> "アプリの色 ${i + 1}" to c } +
            com.example.m3etvlauncher.ui.components.PRESET_COLORS.map { (n, c) -> n to c }
        com.example.m3etvlauncher.ui.components.ColorPickerDialog("${app.label} の色", opts, ui.prefs.appSeeds[app.packageName],
            dark = ui.prefs.effectiveThemeMode != com.example.m3etvlauncher.data.ThemeMode.Light,
            onSelect = { vm.setAppSeed(app.packageName, it) }, onDismiss = onDismiss)
        return
    }
    if (folderPick) {
        val folders = ui.prefs.profile.folders
        com.example.m3etvlauncher.ui.components.ChoiceDialog("フォルダに追加", folders.map { it.id } + "", null,
            { id -> folders.firstOrNull { it.id == id }?.name ?: "＋ 新しいフォルダ" },
            onSelect = { id -> if (id.isEmpty()) newFolder = true else { vm.addToFolder(id, app.packageName); onDismiss() } },
            onDismiss = { folderPick = false })
        return
    }
    if (newFolder) {
        com.example.m3etvlauncher.ui.components.TextInputDialog("新しいフォルダ", label = "フォルダ名",
            onConfirm = { vm.newFolder(it, app.packageName); onDismiss() }, onDismiss = onDismiss)
        return
    }
    // Row the app sits in, for left/right moves of non-favorites.
    val rowList = (if (app.isTvApp) ui.tvApps else ui.otherApps).map { it.packageName }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val shortcuts = remember(app.packageName) { com.example.m3etvlauncher.core.Shortcuts.forApp(ctx, app.packageName) }
    ContextMenuDialog(
        title = app.label,
        onDismiss = onDismiss,
        actions = buildList {
            add(MenuAction("開く", Icons.Rounded.PlayArrow) { vm.launch(app.packageName) })
            shortcuts.forEach { sc -> add(MenuAction((sc.shortLabel ?: sc.longLabel ?: sc.id).toString(), Icons.AutoMirrored.Rounded.ArrowForward) { com.example.m3etvlauncher.core.Shortcuts.start(ctx, sc) }) }
            add(MenuAction(if (isFav) "お気に入りから外す" else "お気に入りに追加",
                if (isFav) Icons.Rounded.StarBorder else Icons.Rounded.Star) { vm.toggleFavorite(app.packageName) })
            if (isFav) {
                add(MenuAction("左へ移動", Icons.AutoMirrored.Rounded.ArrowBack) { vm.moveFavorite(app.packageName, -1) })
                add(MenuAction("右へ移動", Icons.AutoMirrored.Rounded.ArrowForward) { vm.moveFavorite(app.packageName, 1) })
            }
            if (!isFav && folderId == null && app.packageName in rowList) {
                add(MenuAction("前へ移動", Icons.AutoMirrored.Rounded.ArrowBack) { vm.moveApp(rowList, app.packageName, -1) })
                add(MenuAction("後ろへ移動", Icons.AutoMirrored.Rounded.ArrowForward) { vm.moveApp(rowList, app.packageName, 1) })
            }
            if (!kids) {
                if (folderId != null) add(MenuAction("フォルダから外す", Icons.Rounded.Delete) { vm.removeFromFolder(folderId, app.packageName) })
                else add(MenuAction("フォルダに追加…", Icons.Rounded.Apps, keepOpen = true) { folderPick = true })
                add(MenuAction("このアプリの色…", Icons.Rounded.Palette, keepOpen = true) { colorPick = true })
                add(MenuAction("アイコンを変更…", Icons.Rounded.Apps, keepOpen = true) { iconPick = true })
                add(MenuAction("自分の行に追加…", Icons.Rounded.Apps, keepOpen = true) { rowPick = true })
                if (ui.prefs.profile.customRows.any { app.packageName in it.apps })
                    add(MenuAction("自分の行から外す", Icons.Rounded.Delete) { editRows { l -> l.map { it.copy(apps = it.apps - app.packageName) }.filter { it.apps.isNotEmpty() } } })
                add(MenuAction("非表示", Icons.Rounded.VisibilityOff) { vm.toggleHidden(app.packageName) })
                add(MenuAction("強制停止", Icons.Rounded.StopCircle) { vm.shell("am force-stop ${app.packageName}", "強制停止") })
                add(MenuAction("キャッシュ削除", Icons.Rounded.CleaningServices) { vm.shell("pm clear --cache-only ${app.packageName} 2>/dev/null || pm trim-caches 999G", "キャッシュ削除") })
                add(MenuAction("凍結（無効化）", Icons.Rounded.Block) { vm.shell("pm disable-user --user 0 ${app.packageName}", "凍結") })
                add(MenuAction("アプリ情報", Icons.Rounded.Info) { vm.go(Route.AppInfo(app.packageName)) })
                add(MenuAction("アンインストール", Icons.Rounded.Delete) { vm.go(Route.AppInfo(app.packageName)) })
            }
        }.filter { a -> a.label == "開く" || ui.prefs.menuHidden.none { h -> h in a.label } },
    )
}

/** Long-press menu entries the user can turn off (matched by part of the label). */
val MENU_ITEMS = listOf("お気に入り", "移動", "ドック", "フォルダ", "このアプリの色", "アイコンを変更", "自分の行", "非表示", "強制停止", "キャッシュ削除", "凍結", "アプリ情報", "アンインストール")

@Composable
private fun TopBar(vm: LauncherViewModel, onVoice: () -> Unit) {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1_000) } }
    val weather by vm.weather.collectAsStateWithLifecycle()
    LaunchedEffect(weather) { weather?.let { Sky.weather = it.code } }
    val net by vm.net.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val notifs by NotificationService.items.collectAsStateWithLifecycle()
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat(com.example.m3etvlauncher.core.tr("M月d日 (E)"), com.example.m3etvlauncher.core.Lang.locale).format(now) }
    val kids = ui.prefs.profile.kids
    // Many TVs report a smaller width in dp than the 960dp emulator (e.g. 1080p at 480dpi = 640dp).
    // Size the buttons from the real width so every one of them, Settings and Power included, fits.
    val iconCount = if (kids) 4 else 10
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 56.dp)) {
    val minClock = 150.dp
    val gap = if (maxWidth < 760.dp) 8.dp else 12.dp
    val slot = ((maxWidth - minClock - gap * (iconCount - 1)) / iconCount).coerceIn(30.dp, 52.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The clock column takes only the space the buttons leave; the buttons never get pushed off screen.
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(time, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                weather?.let {
                    Text(
                        "   ${it.emoji} ${it.tempC.toInt()}°  ${com.example.m3etvlauncher.core.tr(ui.prefs.weatherCity)} ${it.max.toInt()}°/${it.min.toInt()}°",
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Icon(
                    when { !net.connected -> Icons.Rounded.WifiOff; net.ethernet -> Icons.Rounded.SettingsEthernet; else -> Icons.Rounded.Wifi },
                    null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp),
                )
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalTopIconSize provides slot) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            TopIcon(Icons.Rounded.Search, "検索") { vm.go(Route.Search) }
            TopIcon(Icons.Rounded.Mic, "音声") { onVoice() }
            if (!kids) {
                TopIcon(Icons.Rounded.Bookmark, "ウォッチリスト") { vm.go(Route.Watchlist) }
                TopIcon(Icons.Rounded.Input, "入力切替") { vm.go(Route.Inputs) }
                TopIcon(Icons.Rounded.Apps, "最近使ったアプリ") { vm.go(Route.Recents) }
                TopIcon(Icons.Rounded.Notifications, "通知", badge = notifs.size) { vm.go(Route.Notifications) }
                TopIcon(Icons.Rounded.Tune, "クイック設定") { vm.go(Route.QuickSettings) }
            }
            TopIcon(Icons.Rounded.Person, ui.prefs.profile.name) { vm.go(Route.Profiles) }
            if (!kids) TopIcon(Icons.Rounded.Settings, "設定") { vm.go(Route.Settings) }
            TopIcon(Icons.Rounded.PowerSettingsNew, "電源") { vm.go(Route.PowerMenu) }
        }
        }
    }
    }
}

private val LocalTopIconSize = androidx.compose.runtime.compositionLocalOf { 52.dp }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TopIcon(icon: ImageVector, desc: String, badge: Int = 0, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val p by animateFocus(focused)
    // Fixed-width slot: the focus label may be wider than the button but must not shift the row.
    val size = LocalTopIconSize.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 0.dp) {
    Box(Modifier.width(size).height(size)) {
        FilledTonalIconButton(
            onClick = onClick,
            interactionSource = source,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(size).focusScale(p, 1.15f, androidx.compose.foundation.shape.CircleShape),
        ) {
            BadgedBox(badge = { if (badge > 0) Badge { Text("$badge") } }) { Icon(icon, desc, Modifier.size(size * 0.46f)) }
        }
        if (focused) Text(
            desc, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.TopCenter).wrapContentWidth(unbounded = true).offset(y = size + 8.dp),
        )
    }
    }
}

@Composable
private fun KidsLockedScreen(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    Column(
        Modifier.fillMaxSize().padding(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Text("🌙", style = MaterialTheme.typography.displayLarge)
        Text("今日はここまで", style = MaterialTheme.typography.displaySmall)
        Text("${ui.prefs.profile.name} の今日の利用時間（${ui.prefs.profile.limitToday()} 分）が終わりました。",
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.material3.Button(onClick = { vm.go(Route.Profiles) }, modifier = Modifier.focusRequester(focus)) {
            Text("プロフィールを切り替える（PIN）")
        }
        // A parent's phone gets the request and answers it there.
        val phones by com.example.m3etvlauncher.core.remote.RemoteStore.data.collectAsStateWithLifecycle()
        val ctx = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(Unit) { com.example.m3etvlauncher.core.remote.RemoteStore.get(ctx) }
        if (ui.prefs.profile.dailyLimitMin > 0 && phones?.enabled == true && phones?.phones.orEmpty().any { it.parent }) {
            val now by com.example.m3etvlauncher.core.remote.TvNow.now.collectAsStateWithLifecycle()
            androidx.compose.material3.Button(enabled = now.ask == null, onClick = { com.example.m3etvlauncher.core.remote.TvNow.ask(ui.prefs.profile.name, 30) }) { Text(if (now.ask == null) "おうちの人に「あと 30 分」とお願いする" else "おうちの人のスマホに送りました") }
        }
        if (ui.prefs.profile.dailyLimitMin > 0) {
            var ask by remember { mutableStateOf(false) }
            var wrong by remember { mutableStateOf(false) }
            androidx.compose.material3.FilledTonalButton(onClick = { ask = true }) { Text("ごほうび：あと 15 分（大人の PIN）") }
            if (wrong) Text(if (ui.prefs.pin.isBlank()) "先に設定で大人の PIN を決めてください" else "PIN が違います", color = MaterialTheme.colorScheme.error)
            if (ask) com.example.m3etvlauncher.ui.components.TextInputDialog("大人の PIN", label = "PIN", password = true, number = true,
                onConfirm = { pin ->
                    ask = false
                    if (ui.prefs.pin.isNotBlank() && pin == ui.prefs.pin) {
                        wrong = false
                        val id = ui.prefs.profile.id
                        vm.updatePrefs { p -> p.copy(profiles = p.profiles.map { if (it.id == id) it.withBonus(15) else it }) }
                    } else wrong = true
                }, onDismiss = { ask = false })
        }
    }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
}
