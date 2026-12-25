package com.example.m3etvlauncher.ui.phone

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.imePadding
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
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.animation.core.spring
import com.example.m3etvlauncher.ui.components.launchBounds
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.m3etvlauncher.data.layoutNow
import com.example.m3etvlauncher.data.withLayout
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
fun PhoneAppIcon(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, showLabel: Boolean = true,
                 labelColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified, labelShadow: Boolean = false) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp))
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp)
            .semantics { contentDescription = app.label }
            .testTag("phone_app_${app.packageName}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Badge: how many notifications the app has (from the launcher's notification listener).
        val notifs by NotificationService.items.collectAsStateWithLifecycle()
        val count = notifs.count { it.packageName == app.packageName }
        com.example.m3etvlauncher.ui.components.LaunchMotionIcon(app.packageName, interaction, 52.dp, enabled = true) {
        androidx.compose.material3.BadgedBox(modifier = Modifier.launchBounds(app.packageName), badge = {
            if (count > 0) androidx.compose.material3.Badge(Modifier.testTag("badge_${app.packageName}")) { Text(if (count > 99) "99+" else "$count") }
        }) {
            val mono = app.mono
            if (LocalThemedIcons.current && mono != null) Box(
                Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center,
            ) { Image(mono, null, Modifier.size(52.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer)) }
            else Image(app.icon, null, Modifier.size(52.dp))
        }
        }
        if (showLabel) Text(
            app.label, style = MaterialTheme.typography.labelMedium.merge(if (labelShadow) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f), blurRadius = 6f)) else androidx.compose.ui.text.TextStyle()),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, color = if (labelColor == androidx.compose.ui.graphics.Color.Unspecified) MaterialTheme.colorScheme.onSurface else labelColor, modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** A folder on the phone home: up to four mini icons in a rounded square. */
@Composable
fun PhoneFolderIcon(name: String, apps: List<AppEntry>, labelColor: androidx.compose.ui.graphics.Color, labelShadow: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp)
            .semantics { contentDescription = name }.testTag("phone_folder_$name"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)).padding(5.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                apps.take(4).chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { r.forEach { Image(it.icon, null, Modifier.size(20.dp)) } } }
            }
        }
        Text(name, style = MaterialTheme.typography.labelMedium.merge(if (labelShadow) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f), blurRadius = 6f)) else androidx.compose.ui.text.TextStyle()),
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = labelColor, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Themed icons: draw the monochrome layer tinted with the theme (Android 13+ apps that ship one). */
val LocalThemedIcons = androidx.compose.runtime.compositionLocalOf { false }

/** Phone home: wallpaper, clock & weather, pages of chosen apps, a dock; swipe up for all apps, down for notifications. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneHome(vm: LauncherViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val notifs by NotificationService.items.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var homeMenu by remember { mutableStateOf(false) }
    var widgetPicker by remember { mutableStateOf(false) }
    var layouts by remember { mutableStateOf(false) }
    var widgetMenu by remember { mutableStateOf<com.example.m3etvlauncher.data.PhoneWidget?>(null) }
    val now by produceState(Date()) { while (true) { value = Date(); delay(1_000) } }
    val p = ui.prefs
    // Home shows the apps the user chose (favorites); with none chosen yet, every app.
    val chosen = ui.favorites
    val everyApp = ui.otherApps + ui.tvApps
    val dock = if (p.phoneDock.isNotEmpty()) p.phoneDock.mapNotNull { pkg -> everyApp.firstOrNull { it.packageName == pkg } }
               else (chosen.ifEmpty { everyApp }).take(5)
    var editing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pull = remember { androidx.compose.animation.core.Animatable(0f) }
    val pullDown = remember { androidx.compose.animation.core.Animatable(0f) }
    val screenH = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var openFolder by remember { mutableStateOf<com.example.m3etvlauncher.data.AppFolder?>(null) }
    var dragPkg by remember { mutableStateOf<String?>(null) }
    var dragOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragFrom by remember { mutableStateOf(-1) }
    var hover by remember { mutableStateOf(-1) }
    // Home slots: favorites in order, with "_gap" tokens for empty places (free placement). null = empty slot.
    val slots: List<AppEntry?> = (if (p.profile.favorites.isEmpty()) everyApp.map { it.packageName } else p.profile.favorites)
        .mapNotNull { t -> if (t.startsWith(GAP)) GapSlot else everyApp.firstOrNull { it.packageName == t }?.takeIf { a -> dock.none { it.packageName == a.packageName } } }
        .map { if (it === GapSlot) null else it as AppEntry }
    val pageApps = slots.filterNotNull()
    /** Slots up to the end of the page after the last app: how far "add a page" fills. */
    var pageEnd by remember { mutableStateOf(0) }
    val wallpaper = p.phoneShowWallpaper
    val onWall = if (wallpaper) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface
    val shadow = if (wallpaper) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), blurRadius = 8f)) else androidx.compose.ui.text.TextStyle()

    Box(
        Modifier.fillMaxSize()
            // Over the wallpaper the window is transparent: clear every frame so old layouts never linger.
            .drawBehind { drawRect(androidx.compose.ui.graphics.Color.Transparent, blendMode = androidx.compose.ui.graphics.BlendMode.Clear) }
            .background(if (wallpaper) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f), androidx.compose.ui.graphics.Color.Transparent,
                androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f)))
                else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceContainerLowest))
            .systemBarsPadding()
            .pointerInput(p.phoneGestures) { detectMultiTouch { g -> vm.runKeyAction(p.gesture(g)) } }
            .pointerInput(p.phoneGestures, p.phoneSwipeDownNotifications) {
                var total = 0f
                val follow = p.gesture("swipe_up").action == com.example.m3etvlauncher.data.KeyAction.AllApps && !editing
                val followDown = p.gesture("swipe_down").action == com.example.m3etvlauncher.data.KeyAction.Notifications && !editing
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragCancel = { scope.launch { pull.animateTo(0f, spring(stiffness = 600f)) } }, onDragEnd = {
                    if (follow && total < 0f) scope.launch {
                        // Past a third of the screen (or a flick), the drawer springs open; otherwise it drops back.
                        if (pull.value > screenH * 0.25f) {
                            pull.animateTo(screenH, com.example.m3etvlauncher.ui.components.Motion.spatial())
                            PhoneMotion.handoff = true; vm.go(Route.AllApps); pull.snapTo(0f)
                        } else pull.animateTo(0f, com.example.m3etvlauncher.ui.components.Motion.bounce())
                    }
                    else if (followDown && total > 0f) scope.launch {
                        if (pullDown.value > screenH * 0.25f) {
                            pullDown.animateTo(screenH, com.example.m3etvlauncher.ui.components.Motion.spatial())
                            PhoneMotion.handoff = true; vm.go(Route.Notifications); pullDown.snapTo(0f)
                        } else pullDown.animateTo(0f, com.example.m3etvlauncher.ui.components.Motion.bounce())
                    }
                    else if (total < -120f) vm.runKeyAction(p.gesture("swipe_up"))
                    else if (total > 120f) vm.runKeyAction(p.gesture("swipe_down"))
                }) { _, dy -> total += dy; if (follow && total < 0f) scope.launch { pull.snapTo((-total).coerceAtMost(screenH)) }
                    if (followDown && total > 0f) scope.launch { pullDown.snapTo(total.coerceAtMost(screenH)) } }
            }
            .pointerInput(p.phoneGestures, p.phoneDoubleTapSleep, p.profile.kids) {
                detectTapGestures(onDoubleTap = { vm.runKeyAction(p.gesture("double_tap")) },
                    onLongPress = { if (!p.profile.kids) homeMenu = true })
            }
            .testTag("phone_home"),
    ) {
        // A phone on its side: clock, search and buttons share one line, and the dock stands on the right.
        val conf = androidx.compose.ui.platform.LocalConfiguration.current
        val land = conf.screenWidthDp > conf.screenHeightDp && conf.screenHeightDp < 480
        val searchPill: @Composable (Modifier) -> Unit = { m ->
            Surface(
                onClick = { vm.go(Route.Search) }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (wallpaper) 0.85f else 1f),
                modifier = m.height(if (land) 44.dp else 52.dp).semantics { contentDescription = com.example.m3etvlauncher.core.tr("検索") },
            ) {
                Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(12.dp))
                    Text("アプリや作品を検索", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val dockIcons: @Composable () -> Unit = {
            dock.forEach { a -> PhoneAppIcon(a, {
                if (editing) vm.editPhoneDock { d -> (d.ifEmpty { dock.map { it.packageName } }) - a.packageName } else vm.launch(a.packageName)
            }, { menuFor = a }, showLabel = false) }
            FilledTonalIconButton(onClick = { vm.go(Route.AllApps) }, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.Apps, "すべてのアプリ") }
        }
        val dockColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (wallpaper) 0.7f else 1f)
        Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = if (land) 4.dp else 12.dp), verticalAlignment = if (land) Alignment.CenterVertically else Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), style = (if (land) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displayMedium).merge(shadow), color = onWall)
                    Text(SimpleDateFormat(com.example.m3etvlauncher.core.tr("M月d日 (E)"), com.example.m3etvlauncher.core.Lang.locale).format(now) + (weather?.let { "  ${it.emoji} ${it.tempC.toInt()}° ${com.example.m3etvlauncher.core.tr(p.weatherCity)}" } ?: ""),
                        style = MaterialTheme.typography.titleMedium.merge(shadow), color = onWall.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (land) searchPill(Modifier.weight(1.4f).padding(end = 8.dp))
                if (!p.profile.kids) {
                    FilledTonalIconButton(onClick = { vm.go(Route.Notifications) }) {
                        androidx.compose.material3.BadgedBox(badge = { if (notifs.isNotEmpty()) androidx.compose.material3.Badge { Text("${notifs.size}") } }) {
                            Icon(Icons.Rounded.Notifications, "通知")
                        }
                    }
                    FilledTonalIconButton(onClick = { vm.go(Route.Settings) }) { Icon(Icons.Rounded.Settings, "設定") }
                }
            }
            if (editing) androidx.compose.material3.Button(onClick = { editing = false }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).testTag("edit_done")) {
                Text("完了（ドラッグで移動・重ねてフォルダ・端へで隣のページ・下へでドック）", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!land) searchPill(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
            val playing by com.example.m3etvlauncher.core.NowPlaying.track.collectAsStateWithLifecycle()
            if (!land && !editing && p.phoneNowPlaying) playing?.let { t ->
                com.example.m3etvlauncher.ui.components.NowPlayingCard(t, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    onOpen = { if (!com.example.m3etvlauncher.core.NowPlaying.open(ctx)) vm.launch(t.pkg) }) { com.example.m3etvlauncher.core.NowPlaying.send(it) }
            }
            // The grid fits the space: columns from the width (or the setting), rows from the height; nothing is cut off.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cols = if (p.phoneColumns > 0 && !land) p.phoneColumns else (maxWidth / 92.dp).toInt().coerceIn(4, 8)
                val rows = (maxHeight / 100.dp).toInt().coerceAtLeast(1)
                val widgets = p.phoneWidgets.filter { com.example.m3etvlauncher.core.Widgets.info(ctx, it.id) != null }
                val folders = if (p.profile.kids) emptyList() else p.profile.folders
                val grid = remember(cols, rows, widgets, folders.size) { com.example.m3etvlauncher.core.PhoneGrid(cols, rows, widgets, folders.size) }
                val pageCount = grid.pages(slots.size)
                androidx.compose.runtime.SideEffect { pageEnd = grid.start(pageCount + 1) }
                val pager = rememberPagerState { pageCount }
                val gridW = maxWidth
                Column(Modifier.fillMaxSize()) {
                    HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().testTag("phone_pages")) { page ->
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val cellWDp = (gridW - 16.dp) / cols
                        val cellW = with(density) { cellWDp.toPx() }
                        val cellH = with(density) { 100.dp.toPx() }
                        fun at(cell: Int) = Modifier.offset(cellWDp * (cell % cols), 100.dp * (cell / cols)).size(cellWDp, 100.dp)
                        Box(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                            grid.placed.filter { it.page == page }.forEach { pl -> androidx.compose.runtime.key(pl.group.first().id) {
                                WidgetBox(vm, grid, pl, editing, cellW, cellH, Modifier.offset(cellWDp * pl.col, 100.dp * pl.row).size(cellWDp * pl.w, 100.dp * pl.h)) { widgetMenu = it }
                            } }
                            if (page == grid.folderPage) folders.zip(grid.folderCells).forEach { (f, cell) ->
                                val members = f.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
                                Box(at(cell), contentAlignment = Alignment.Center) {
                                    Box(Modifier.launchBounds("folder_" + f.id)) { PhoneFolderIcon(f.name, members, onWall, wallpaper) { openFolder = f } }
                                }
                            }
                            val pageStart = grid.start(page)
                            val cells = grid.appCells(page)
                            cells.forEachIndexed { i, cell ->
                                val a = slots.getOrNull(pageStart + i)
                                val c = cell % cols; val r = cell / cols
                                if (a == null) {
                                    // While editing, every empty place shows, so apps can be dropped anywhere.
                                    if (editing) Box(at(cell).padding(horizontal = 18.dp, vertical = 22.dp).border(1.dp, onWall.copy(alpha = 0.18f), RoundedCornerShape(18.dp)))
                                } else androidx.compose.runtime.key(a.packageName) {
                                    val dragging = dragPkg == a.packageName
                                    // While another app is dragged over this row of slots, slide aside to make room.
                                    val gi = pageStart + i
                                    val shift = when {
                                        dragPkg == null || dragging || hover < 0 || dragFrom < 0 || slots.getOrNull(hover) == null -> 0
                                        dragFrom < hover && gi in (dragFrom + 1)..hover -> -1
                                        dragFrom > hover && gi in hover until dragFrom -> 1
                                        else -> 0
                                    }
                                    val to = cells.getOrNull(i + shift) ?: cell
                                    val aside by androidx.compose.animation.core.animateIntOffsetAsState(
                                        androidx.compose.ui.unit.IntOffset(((to % cols - c) * cellW).toInt(), ((to / cols - r) * cellH).toInt()),
                                        com.example.m3etvlauncher.ui.components.Motion.spatial(), label = "aside")
                                    Box(at(cell).offset { aside }
                                        .then(if (dragging) Modifier.zIndex(10f).offset { androidx.compose.ui.unit.IntOffset(dragOff.x.toInt(), dragOff.y.toInt()) } else Modifier)
                                        .then(if (editing) Modifier.graphicsLayer {
                                                // Lifted while dragging: bigger, with a shadow; the rest sway slightly.
                                                rotationZ = if (dragging) 0f else if ((r + c) % 2 == 0) 1.5f else -1.5f
                                                val s = if (dragging) 1.15f else 1f; scaleX = s; scaleY = s
                                                shadowElevation = if (dragging) 24f else 0f
                                            }
                                            .pointerInput(a.packageName, slots, grid) {
                                                fun near() = (dragOff.x / cellW).let { kotlin.math.abs(it - kotlin.math.round(it)) < 0.28f } && (dragOff.y / cellH).let { kotlin.math.abs(it - kotlin.math.round(it)) < 0.28f }
                                                fun over() = grid.slotAt(page, (c + kotlin.math.round(dragOff.x / cellW).toInt()).coerceIn(0, cols - 1), (r + kotlin.math.round(dragOff.y / cellH).toInt()).coerceAtLeast(0))
                                                detectDragGestures(onDragStart = { dragPkg = a.packageName; dragOff = androidx.compose.ui.geometry.Offset.Zero; dragFrom = gi; hover = -1 },
                                                    onDragCancel = { dragPkg = null; hover = -1 },
                                                    onDragEnd = {
                                                        val x = c + dragOff.x / cellW
                                                        val side = if (x < -0.45f) -1 else if (x > cols - 0.55f) 1 else 0
                                                        val tokens = slots.map { it?.packageName ?: GAP }.toMutableList()
                                                        fun save() = vm.setHomeSlots(tokens, dock.map { it.packageName })
                                                        fun place(slot: Int) { while (tokens.size <= slot) tokens += GAP; tokens[slot] = a.packageName; tokens[gi] = GAP; save() }
                                                        val to2 = over(); val target = to2?.let { slots.getOrNull(it) }
                                                        when {
                                                            // Over the left or right edge: the first empty place of the page there.
                                                            side != 0 -> if (page + side in 0 until com.example.m3etvlauncher.core.PhoneGrid.MAX_PAGES) {
                                                                val s0 = grid.start(page + side)
                                                                grid.appCells(page + side).indices.map { s0 + it }.firstOrNull { slots.getOrNull(it) == null }?.let { slot ->
                                                                    place(slot); scope.launch { delay(120); pager.animateScrollToPage(page + side) }
                                                                }
                                                            }
                                                            r + kotlin.math.round(dragOff.y / cellH).toInt() >= rows -> vm.editPhoneDock { d -> val cur = d.ifEmpty { dock.map { it.packageName } }; if (a.packageName in cur) cur else (cur + a.packageName).takeLast(5) }
                                                            to2 == null || to2 == gi -> Unit
                                                            near() && target != null -> vm.mergeIntoFolder(target.packageName, a.packageName, dock.map { it.packageName })
                                                            // Empty place: move there and leave an empty place behind (free placement).
                                                            target == null -> place(to2)
                                                            // Onto an app's side: insert there, the rest shift along.
                                                            else -> { tokens.removeAt(gi); tokens.add(to2.coerceAtMost(tokens.size), a.packageName); save() }
                                                        }
                                                        dragPkg = null; hover = -1
                                                    }) { ch, d ->
                                                        ch.consume(); dragOff += d
                                                        // Over the middle of an app = folder (no shuffling); between apps = make room.
                                                        hover = if (near()) -1 else over() ?: -1
                                                    }
                                            } else Modifier)
                                        .testTag("cell_${a.packageName}"), contentAlignment = Alignment.Center) {
                                        PhoneAppIcon(a, { if (!editing) vm.launch(a.packageName) }, { if (editing) Unit else menuFor = a }, labelColor = onWall, labelShadow = wallpaper)
                                    }
                                }
                            }
                            if (chosen.isEmpty() && page == 0) Text("アプリを長押しして「お気に入りに追加」すると、ここに並べるアプリを選べます",
                                style = MaterialTheme.typography.bodySmall.merge(shadow), color = onWall.copy(alpha = 0.8f), modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                        }
                    }
                    if (pageCount > 1) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
                        repeat(pageCount) { i ->
                            Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                                .background(if (i == pager.currentPage) onWall else onWall.copy(alpha = 0.4f)))
                        }
                    }
                }
            }
            if (!land) Surface(shape = RoundedCornerShape(32.dp), color = dockColor, modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("phone_dock")) {
                Row(Modifier.padding(vertical = 8.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) { dockIcons() }
            }
        }
        if (land) Surface(shape = RoundedCornerShape(32.dp), color = dockColor, modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp, horizontal = 4.dp).testTag("phone_dock")) {
            Column(Modifier.fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) { dockIcons() }
        }
        }
    }
    // The notification list comes down from the top with the finger.
    if (pullDown.value > 0f) Box(Modifier.fillMaxSize().graphicsLayer { translationY = pullDown.value - screenH; alpha = (pullDown.value / (screenH * 0.3f)).coerceIn(0f, 1f) }.testTag("notif_peek")) {
        com.example.m3etvlauncher.ui.screens.NotificationsScreen(vm)
    }
    // The drawer rides up under the finger while swiping.
    if (pull.value > 0f) Box(Modifier.fillMaxSize().graphicsLayer { translationY = screenH - pull.value; alpha = (pull.value / (screenH * 0.3f)).coerceIn(0f, 1f) }.testTag("drawer_peek")) {
        PhoneDrawer(vm, closable = false)
    }
    openFolder?.let { f ->
        val members = f.apps.mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } }
        FolderPopup(vm, f, members, com.example.m3etvlauncher.ui.components.LaunchAnim.bounds["folder_" + f.id]) { openFolder = null }
    }
    menuFor?.let { a -> AppMenu(vm, a, a.packageName in p.profile.favorites, p.profile.kids) { menuFor = null } }
    if (homeMenu) com.example.m3etvlauncher.ui.components.ContextMenuDialog(
        title = "ホーム", onDismiss = { homeMenu = false },
        actions = listOf(
            com.example.m3etvlauncher.ui.components.MenuAction("ホームを編集", Icons.Rounded.Apps) { editing = true },
            com.example.m3etvlauncher.ui.components.MenuAction("ウィジェットを追加…", Icons.Rounded.Apps) { widgetPicker = true },
            com.example.m3etvlauncher.ui.components.MenuAction("配置をバックアップ", Icons.Rounded.Settings) { vm.backupNow() },
            com.example.m3etvlauncher.ui.components.MenuAction("配置を保存・切り替え…", Icons.Rounded.Apps) { layouts = true },
            com.example.m3etvlauncher.ui.components.MenuAction("ページを追加", Icons.Rounded.Apps) {
                val tokens = slots.map { it?.packageName ?: GAP }.toMutableList()
                while (tokens.size < pageEnd) tokens += GAP
                vm.setHomeSlots(tokens, dock.map { it.packageName }, keepGaps = true)
            },
            com.example.m3etvlauncher.ui.components.MenuAction("空のページを削除", Icons.Rounded.Apps) {
                vm.setHomeSlots(slots.map { it?.packageName ?: GAP }, dock.map { it.packageName })
            },
            com.example.m3etvlauncher.ui.components.MenuAction("壁紙を変更", Icons.Rounded.Settings) {
                runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SET_WALLPAPER), "壁紙").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            com.example.m3etvlauncher.ui.components.MenuAction("ホームの設定", Icons.Rounded.Settings) { vm.go(Route.LauncherSettings) },
        ),
    )
    if (layouts) LayoutsDialog(vm, p) { layouts = false }
    if (widgetPicker) {
        val list = remember { com.example.m3etvlauncher.core.Widgets.providers(ctx) }
        com.example.m3etvlauncher.ui.components.ChoiceDialog("ウィジェットを追加", list, null,
            { "${com.example.m3etvlauncher.core.Widgets.appLabel(ctx, it)}：${it.loadLabel(ctx.packageManager)}" },
            onSelect = { (ctx as? com.example.m3etvlauncher.MainActivity)?.addWidget(it) }, onDismiss = { widgetPicker = false })
    }
    widgetMenu?.let { w ->
        val label = com.example.m3etvlauncher.core.Widgets.info(ctx, w.id)?.loadLabel(ctx.packageManager) ?: "ウィジェット"
        fun setRows(r: Int) = vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { if (it.id == w.id) it.copy(rows = r.coerceIn(1, 5)) else it }) }
        fun toPage(d: Int) = vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map {
            if (it.id == w.id) it.copy(page = (it.page + d).coerceIn(0, com.example.m3etvlauncher.core.PhoneGrid.MAX_PAGES - 1), col = -1, row = -1, stacked = false) else it }) }
        com.example.m3etvlauncher.ui.components.ContextMenuDialog(
            title = label, onDismiss = { widgetMenu = null },
            actions = listOf(
                com.example.m3etvlauncher.ui.components.MenuAction("大きくする（${w.rows} 段 → ${(w.rows + 1).coerceAtMost(5)} 段）", Icons.Rounded.Apps) { setRows(w.rows + 1) },
                com.example.m3etvlauncher.ui.components.MenuAction("小さくする（${w.rows} 段 → ${(w.rows - 1).coerceAtLeast(1)} 段）", Icons.Rounded.Apps) { setRows(w.rows - 1) },
                if (w.stacked) com.example.m3etvlauncher.ui.components.MenuAction("スタックから出す", Icons.Rounded.Apps) {
                    vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { if (it.id == w.id) it.copy(stacked = false) else it }) }
                } else com.example.m3etvlauncher.ui.components.MenuAction("上のウィジェットと重ねる（スタック）", Icons.Rounded.Apps) {
                    vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { if (it.id == w.id) it.copy(stacked = true) else it }) }
                },
                com.example.m3etvlauncher.ui.components.MenuAction("前のページへ", Icons.Rounded.Apps) { toPage(-1) },
                com.example.m3etvlauncher.ui.components.MenuAction("次のページへ", Icons.Rounded.Apps) { toPage(1) },
                com.example.m3etvlauncher.ui.components.MenuAction("動かす・大きさを変える", Icons.Rounded.Apps) { editing = true },
                com.example.m3etvlauncher.ui.components.MenuAction("外す", Icons.Rounded.Apps) {
                    com.example.m3etvlauncher.core.Widgets.delete(ctx, w.id)
                    vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.filter { it.id != w.id }) }
                },
            ),
        )
    }
}

/** A widget or a stack in its place on the home. While editing: drag it to move, drag the corner to resize. */
@Composable
private fun WidgetBox(vm: LauncherViewModel, grid: com.example.m3etvlauncher.core.PhoneGrid, pl: com.example.m3etvlauncher.core.PhoneGrid.Placed,
                      editing: Boolean, cellW: Float, cellH: Float, modifier: Modifier, onMenu: (com.example.m3etvlauncher.data.PhoneWidget) -> Unit) {
    val lead = pl.group.first()
    var move by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var grow by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    fun save(f: (com.example.m3etvlauncher.data.PhoneWidget) -> com.example.m3etvlauncher.data.PhoneWidget) =
        vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { if (it.id == lead.id) f(it) else it }) }
    Box(modifier.zIndex(if (editing) 5f else 0f).graphicsLayer {
        translationX = move.x; translationY = move.y
        if (move != androidx.compose.ui.geometry.Offset.Zero) { scaleX = 1.03f; scaleY = 1.03f }
    }) {
        if (pl.group.size == 1) WidgetView(lead, Modifier.fillMaxSize()) { onMenu(lead) }
        else {
            // A stack: swipe sideways between its widgets; the dots show which one is up.
            val sp = rememberPagerState { pl.group.size }
            HorizontalPager(sp, Modifier.fillMaxSize().testTag("widget_stack")) { i -> WidgetView(pl.group[i], Modifier.fillMaxSize()) { onMenu(pl.group[i]) } }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pl.group.size) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(
                    if (i == sp.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))) }
            }
        }
        if (editing) {
            // Covers the widget, so dragging moves it instead of using it.
            Box(Modifier.fillMaxSize().padding(4.dp).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)).testTag("widget_move_${lead.id}")
                .pointerInput(grid, pl) {
                    detectDragGestures(onDragCancel = { move = androidx.compose.ui.geometry.Offset.Zero }, onDragEnd = {
                        val spot = grid.widgetSpot(lead.id, pl.page, pl.col + kotlin.math.round(move.x / cellW).toInt(), pl.row + kotlin.math.round(move.y / cellH).toInt())
                        move = androidx.compose.ui.geometry.Offset.Zero
                        if (spot != null) save { it.copy(page = pl.page, col = spot.first, row = spot.second) }
                    }) { ch, d -> ch.consume(); move += d }
                })
            Box(Modifier.align(Alignment.BottomEnd).size(40.dp).padding(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).testTag("widget_handle_${lead.id}")
                .semantics { contentDescription = com.example.m3etvlauncher.core.tr("大きさを変える") }
                .pointerInput(grid, pl) {
                    detectDragGestures(onDragCancel = { grow = androidx.compose.ui.geometry.Offset.Zero }, onDragEnd = {
                        val w = (pl.w + kotlin.math.round(grow.x / cellW).toInt()).coerceIn(1, grid.cols - pl.col)
                        val h = (pl.h + kotlin.math.round(grow.y / cellH).toInt()).coerceIn(1, grid.rows - pl.row)
                        grow = androidx.compose.ui.geometry.Offset.Zero
                        vm.updatePrefs { pr -> pr.copy(phoneWidgets = pr.phoneWidgets.map { x ->
                            if (x.id == lead.id) x.copy(rows = h, span = w, page = pl.page, col = pl.col, row = pl.row)
                            // The tallest widget sets a stack's height, so the others follow.
                            else if (pl.group.any { it.id == x.id }) x.copy(rows = h) else x }) }
                    }) { ch, d -> ch.consume(); grow += d }
                })
        }
    }
}

/** A hosted app widget. Long press (the host view eats touches, so we watch them first) opens its menu. */
@Composable
internal fun WidgetView(w: com.example.m3etvlauncher.data.PhoneWidget, modifier: Modifier = Modifier.fillMaxWidth().height((100 * w.rows).dp), onLongPress: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val info = com.example.m3etvlauncher.core.Widgets.info(ctx, w.id) ?: return
    val longPress = androidx.compose.runtime.rememberUpdatedState(onLongPress)
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { c ->
            val hostView = com.example.m3etvlauncher.core.Widgets.host(c).createView(c, w.id, info)
            val detector = android.view.GestureDetector(c, object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(e: android.view.MotionEvent) { longPress.value() }
            })
            // Watch touches before the widget's own views get them, without taking them away.
            object : android.widget.FrameLayout(c) {
                override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean { detector.onTouchEvent(ev); return false }
                override fun onSizeChanged(w2: Int, h2: Int, ow: Int, oh: Int) {
                    super.onSizeChanged(w2, h2, ow, oh)
                    val d = resources.displayMetrics.density
                    val wDp = (w2 / d).toInt(); val hDp = (h2 / d).toInt()
                    @Suppress("DEPRECATION")
                    if (wDp > 0 && hDp > 0) runCatching { hostView.updateAppWidgetSize(null, wDp, hDp, wDp, hDp) }
                }
            }.apply { addView(hostView, android.widget.FrameLayout.LayoutParams(-1, -1)) }
        },
        modifier = modifier.padding(4.dp).testTag("widget_${w.id}"),
    )
}

/** Phone app drawer: search box, apps grouped under their first letter. */
@Composable
fun PhoneDrawer(vm: LauncherViewModel, closable: Boolean = true) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val apps = remember(ui.tvApps, ui.otherApps, q) {
        val t = q.trim().lowercase()
        (ui.tvApps + ui.otherApps).filter { t.isEmpty() || t in it.label.lowercase() || t in it.packageName.lowercase() }.sortedBy { it.label.lowercase() }
    }
    // Work profile: apps of other user profiles (LauncherApps), shown in a second tab.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val work = remember { workApps(ctx) }
    var tab by remember { mutableStateOf(0) }
    val byKind = ui.prefs.drawerByKind
    val groups = remember(apps, byKind) {
        if (!byKind) apps.groupBy { drawerSection(it.label) }
        else apps.groupBy { a -> kindOf(runCatching { ctx.packageManager.getApplicationInfo(a.packageName, 0).category }.getOrDefault(-1), a.packageName) }.toSortedMap(compareBy { KINDS.indexOf(it) })
    }
    // Pull down from the top of the list: the drawer follows the finger and closes past a quarter of the screen.
    var drop by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val dScope = androidx.compose.runtime.rememberCoroutineScope()
    val dH = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    fun release(vy: Float) = dScope.launch {
        if (drop > dH * 0.25f || vy > 2500f) {
            androidx.compose.animation.core.animate(drop, dH, animationSpec = com.example.m3etvlauncher.ui.components.Motion.spatial()) { v, _ -> drop = v }
            PhoneMotion.handoff = true; vm.back()
        } else androidx.compose.animation.core.animate(drop, 0f, animationSpec = com.example.m3etvlauncher.ui.components.Motion.bounce()) { v, _ -> drop = v }
    }
    val pullClose = remember(closable) { object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (!closable || drop <= 0f || available.y >= 0f) return androidx.compose.ui.geometry.Offset.Zero
            val c = maxOf(available.y, -drop); drop += c; return androidx.compose.ui.geometry.Offset(0f, c)
        }
        override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (!closable || available.y <= 0f || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
            drop += available.y; return androidx.compose.ui.geometry.Offset(0f, available.y)
        }
        override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
            if (drop <= 0f) return androidx.compose.ui.unit.Velocity.Zero
            release(available.y); return available
        }
    } }
    Column(Modifier.fillMaxSize().graphicsLayer { translationY = drop; alpha = 1f - (drop / dH).coerceIn(0f, 0.6f) }
        .nestedScroll(pullClose)
        .pointerInput(closable) { if (closable) detectVerticalDragGestures(onDragEnd = { if (drop > 0f) release(0f) }) { ch, dy -> if (dy > 0f || drop > 0f) { ch.consume(); drop = (drop + dy).coerceAtLeast(0f) } } }
        .background(MaterialTheme.colorScheme.surfaceContainerLowest).systemBarsPadding().imePadding().testTag("phone_drawer")) {
        OutlinedTextField(q, { q = it }, singleLine = true, label = { Text("アプリを検索") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("apps_filter"),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { apps.firstOrNull()?.let { vm.launch(it.packageName) } }))
        if (work.isNotEmpty()) androidx.compose.material3.PrimaryTabRow(selectedTabIndex = tab) {
            androidx.compose.material3.Tab(tab == 0, { tab = 0 }, text = { Text("個人") })
            androidx.compose.material3.Tab(tab == 1, { tab = 1 }, text = { Text("仕事") }, modifier = Modifier.testTag("work_tab"))
        }
        if (tab == 1 && work.isNotEmpty()) {
            val t = q.trim().lowercase()
            LazyVerticalGrid(GridCells.Adaptive(84.dp), contentPadding = PaddingValues(12.dp), modifier = Modifier.weight(1f)) {
                items(work.filter { t.isEmpty() || t in it.label.lowercase() }, key = { "w" + it.component.flattenToString() }) { w ->
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { w.launch(ctx) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(w.icon, w.label, Modifier.size(52.dp))
                        Text(w.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            return@Column
        }
        if (q.isBlank()) DrawerBar(vm, byKind, ui.lockedApps)
        UniversalResults(vm, q)
        if (q.isBlank()) {
            val ctx2 = androidx.compose.ui.platform.LocalContext.current
            val sugg = remember(ui.all) { com.example.m3etvlauncher.core.LaunchStats.suggest(ctx2, 4).mapNotNull { pkg -> ui.all.firstOrNull { it.packageName == pkg } } }
            if (sugg.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("suggestions")) {
                Text("おすすめ", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    sugg.forEach { a -> PhoneAppIcon(a, { vm.launch(a.packageName) }, { menuFor = a }) }
                }
            }
        }
        if (apps.isEmpty()) Text("「$q」に一致するアプリはありません", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // Index of each section header in the grid, for the letter rail.
        val headerIndex = remember(groups, q) {
            var i = 0; val m = linkedMapOf<String, Int>()
            groups.forEach { (letter, list) -> if (q.isBlank()) { m[letter] = i; i++ }; i += list.size }
            m
        }
        Row(Modifier.weight(1f)) {
        LazyVerticalGrid(GridCells.Adaptive(84.dp), state = gridState, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            groups.forEach { (letter, list) ->
                if (q.isBlank()) item(key = "h_$letter", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text(letter, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                }
                items(list, key = { it.packageName }) { a ->
                    Box(contentAlignment = Alignment.Center) { PhoneAppIcon(a, { vm.launch(a.packageName) }, { menuFor = a }) }
                }
            }
        }
        // Letter rail: tap or drag along it to jump to a section.
        if (q.isBlank() && !byKind && headerIndex.size > 1) {
            val letters = headerIndex.keys.toList()
            var railH by remember { mutableStateOf(1) }
            fun jump(y: Float) {
                val k = letters[((y / railH) * letters.size).toInt().coerceIn(0, letters.lastIndex)]
                scope.launch { gridState.scrollToItem(headerIndex.getValue(k)) }
            }
            Column(
                Modifier.width(28.dp).fillMaxHeight().padding(vertical = 8.dp).testTag("letter_rail")
                    .onSizeChanged { railH = it.height.coerceAtLeast(1) }
                    .pointerInput(letters) { detectTapGestures { jump(it.y) } }
                    .pointerInput(letters) { detectVerticalDragGestures { ch, _ -> jump(ch.position.y) } },
                verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally,
            ) { letters.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) } }
        }
        }
    }
    menuFor?.let { a -> AppMenu(vm, a, a.packageName in ui.prefs.profile.favorites, ui.prefs.profile.kids) { menuFor = null } }
}

/** Section letter for the drawer: A–Z, あかさたな rows for kana, # for the rest. */
fun drawerSection(label: String): String {
    // NFD splits voiced kana (が → か + ゛) so they file under their row.
    val c = java.text.Normalizer.normalize(label.trim(), java.text.Normalizer.Form.NFD).firstOrNull() ?: return "#"
    if (c.uppercaseChar() in 'A'..'Z') return c.uppercaseChar().toString()
    val kana = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
    val h = if (c in '\u30A1'..'\u30F6') (c - 0x60) else c   // katakana → hiragana
    val i = kana.indexOf(h)
    if (i >= 0) return "あかさたなはまやらわ"[when { i < 35 -> i / 5; i < 38 -> 7; i < 43 -> 8; else -> 9 }].toString()
    return "#"
}


/** An app of a work (or other) profile. */
class WorkApp(val label: String, val icon: androidx.compose.ui.graphics.ImageBitmap, val component: android.content.ComponentName, val user: android.os.UserHandle) {
    fun launch(ctx: android.content.Context) = runCatching {
        ctx.getSystemService(android.content.pm.LauncherApps::class.java).startMainActivity(component, user, null, null)
    }
}

/** Apps of every profile except this one (work profile); empty when there is none. */
fun workApps(ctx: android.content.Context): List<WorkApp> = runCatching {
    val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
    val me = android.os.Process.myUserHandle()
    la.profiles.filter { it != me }.flatMap { u ->
        la.getActivityList(null, u).map { a ->
            WorkApp(a.label.toString(), a.getBadgedIcon(0).toBitmap(144, 144).asImageBitmap(), a.componentName, u)
        }
    }.sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())

/** Two-finger gestures: pinch in/out and two-finger swipe up/down. Calls back with a gesture key. */
suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectMultiTouch(onGesture: (String) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var startDist = 0f; var startY = 0f; var lastDist = 0f; var lastY = 0f; var multi = false
        while (true) {
            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val down = ev.changes.filter { it.pressed }
            if (down.size >= 2) {
                val a = down[0].position; val b = down[1].position
                val dist = (a - b).getDistance(); val y = (a.y + b.y) / 2
                if (!multi) { multi = true; startDist = dist; startY = y }
                lastDist = dist; lastY = y
                ev.changes.forEach { it.consume() }   // keep one-finger swipes from firing too
            }
            if (down.isEmpty()) break
        }
        if (multi && startDist > 0f) {
            val ratio = lastDist / startDist; val dy = lastY - startY
            when {
                ratio < 0.7f -> onGesture("pinch_in")
                ratio > 1.4f -> onGesture("pinch_out")
                dy > 150f -> onGesture("two_down")
                dy < -150f -> onGesture("two_up")
            }
        }
    }
}

/** Hand-off between the home swipe and the drawer route, so the drawer doesn't animate in twice. */
object PhoneMotion { @Volatile var handoff = false }

/** Token for an empty place on the phone home. */
const val GAP = "_gap"
private object GapSlot


/** Tablets and unfolded foldables: home and the app list side by side. */
@Composable
fun AdaptiveHome(vm: LauncherViewModel) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // A phone on its side is wide too, but too low for two panes.
        if (maxWidth >= 840.dp && maxHeight >= 480.dp) {
            // Drag the divider to give home or the app list more room.
            var split by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0.5f) }
            val total = constraints.maxWidth.toFloat()
            Row(Modifier.fillMaxSize().testTag("two_pane")) {
                Box(Modifier.weight(split).fillMaxHeight()) { PhoneHome(vm) }
                Box(Modifier.fillMaxHeight().width(24.dp).testTag("pane_divider")
                    .pointerInput(total) { detectHorizontalDragGestures { _, dx -> split = (split + dx / total).coerceIn(0.3f, 0.7f) } },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.width(4.dp).height(48.dp).background(MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape))
                }
                Box(Modifier.weight(1f - split).fillMaxHeight()) { PhoneDrawer(vm, closable = false) }
            }
        } else PhoneHome(vm)
    }
}

/** Saved home layouts: use one, save the current one, or remove one. */
@Composable
private fun LayoutsDialog(vm: LauncherViewModel, p: com.example.m3etvlauncher.data.Prefs, onDismiss: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<com.example.m3etvlauncher.data.PhoneLayout?>(null) }
    val l = picked
    when {
        naming -> com.example.m3etvlauncher.ui.components.TextInputDialog("今の配置を保存", "配置 ${p.phoneLayouts.size + 1}", "名前",
            onConfirm = { n -> vm.updatePrefs { it.copy(phoneLayouts = it.phoneLayouts + it.layoutNow(n.ifBlank { "配置" })) } }, onDismiss = onDismiss)
        l != null -> com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = onDismiss, title = { Text(l.name) },
            text = { Text("この配置に切り替えますか？ 今の配置は、保存していなければ失われます。") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.updatePrefs { it.withLayout(l) }; onDismiss() }) { Text("切り替える") } },
            dismissButton = { Row {
                androidx.compose.material3.TextButton(onClick = { vm.updatePrefs { pr -> pr.copy(phoneLayouts = pr.phoneLayouts.map { if (it.id == l.id) pr.layoutNow(l.name, l.id) else it }) }; onDismiss() }) { Text("今の配置で上書き") }
                androidx.compose.material3.TextButton(onClick = { vm.updatePrefs { pr -> pr.copy(phoneLayouts = pr.phoneLayouts.filter { it.id != l.id }) }; onDismiss() }) { Text("削除") }
            } })
        else -> com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = onDismiss, title = { Text("ホームの配置") }, text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.phoneLayouts.forEach { x -> com.example.m3etvlauncher.ui.components.SettingRow(x.name, "アプリ ${x.favorites.count { !it.startsWith(GAP) }} ・ ウィジェット ${x.widgets.size}") { picked = x } }
                com.example.m3etvlauncher.ui.components.SettingRow("＋ 今の配置を保存", trailing = null) { naming = true }
            }
        }, confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("閉じる") } })
    }
}
