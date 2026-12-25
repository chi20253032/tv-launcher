package com.example.m3etvlauncher


import kotlinx.coroutines.flow.drop
import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.TvChannelRow
import com.example.m3etvlauncher.data.TvProgram
import com.example.m3etvlauncher.data.Weather
import com.example.m3etvlauncher.shizuku.HomeApp
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUi(
    val loading: Boolean = true,
    val all: List<AppEntry> = emptyList(),
    val favorites: List<AppEntry> = emptyList(),
    val tvApps: List<AppEntry> = emptyList(),
    val otherApps: List<AppEntry> = emptyList(),
    val hiddenApps: List<AppEntry> = emptyList(),
    /** Apps behind the lock; not part of [all]. */
    val lockedApps: List<AppEntry> = emptyList(),
    val prefs: Prefs = Prefs(),
)

typealias NetState = com.example.m3etvlauncher.core.NetState

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val g = app as App
    val prefsRepo = g.prefs

    // ---- navigation ----
    val nav = com.example.m3etvlauncher.core.Navigator()
    val stack get() = nav.stack
    fun go(r: Route) = nav.go(r)
    fun back(): Boolean = nav.back()
    fun home() = nav.home()
    fun replace(r: Route) = nav.replace(r)

    /** Bumped whenever Home should (re)take initial focus. */
    val homeFocusTick get() = nav.homeFocusTick

    // ---- apps & prefs ----
    private val apps = MutableStateFlow<List<AppEntry>?>(null)
    val shizukuState: StateFlow<ShizukuState> = ShizukuManager.state

    val ui: StateFlow<HomeUi> = combine(apps, prefsRepo.prefs) { list, prefs ->
        if (list == null) return@combine HomeUi(loading = true, prefs = prefs)
        val p = prefs.profile
        val everything = list
        @Suppress("NAME_SHADOWING") val list = everything.filter { it.packageName !in p.locked }
        val byPkg = list.associateBy { it.packageName }
        val allowed: (AppEntry) -> Boolean = { !p.kids || it.packageName in p.allowed }
        val visible = list.filter { it.packageName !in p.hidden && allowed(it) }
        HomeUi(
            loading = false,
            all = list,
            favorites = p.favorites.mapNotNull { byPkg[it] }.filter(allowed),
            tvApps = com.example.m3etvlauncher.data.orderBy(visible.filter { it.isTvApp }, p.appOrder) { it.packageName },
            otherApps = com.example.m3etvlauncher.data.orderBy(visible.filter { !it.isTvApp }, p.appOrder) { it.packageName },
            lockedApps = if (p.kids) emptyList() else everything.filter { it.packageName in p.locked },
            hiddenApps = list.filter { it.packageName in p.hidden },
            prefs = prefs,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUi())

    // ---- home content ----
    private val _watchNext = MutableStateFlow<List<TvProgram>>(emptyList())
    val watchNext = _watchNext.asStateFlow()
    private val _channels = MutableStateFlow<List<TvChannelRow>>(emptyList())
    val channels = _channels.asStateFlow()
    /** Weather and network live in their own models. */
    private val weatherModel = com.example.m3etvlauncher.core.WeatherModel(viewModelScope, prefsRepo, g.weather)
    val weather = weatherModel.weather
    private val netModel = com.example.m3etvlauncher.core.NetworkModel(app).also { m -> addCloseable { m.close() } }
    val net = netModel.state

    /** Seed colour taken from the focused app's banner (ThemeSeed.Banner). */
    private val _focusSeed = MutableStateFlow<Color?>(null)
    val focusSeed = _focusSeed.asStateFlow()
    private val _focusedApp = MutableStateFlow<AppEntry?>(null)
    val focusedApp = _focusedApp.asStateFlow()

    // ---- launcher switching ----
    private val switcher = com.example.m3etvlauncher.core.HomeSwitchModel(app, viewModelScope, prefsRepo)
    val homes = switcher.homes
    val homesEnabled = switcher.enabled
    /** Shell-backed actions and their log line live in their own model. */
    private val shellModel = com.example.m3etvlauncher.core.ShellModel(viewModelScope) { refreshHomes() }
    val log = shellModel.log
    val busy = shellModel.busy
    private val _log get() = shellModel.logState

    // ---- kids daily limit ----
    private val kids = com.example.m3etvlauncher.core.KidsLimitModel(app, viewModelScope, prefsRepo) { enforceKidsLimit(it) }
    /** Kids: apps whose own daily limit is used up. */
    val blockedApps = kids.blocked
    /** Recently used apps for the Home row. */
    private val _recentApps = MutableStateFlow<List<AppEntry>>(emptyList())
    val recentApps = _recentApps.asStateFlow()
    /** Apps usually opened around this hour; empty until there is enough to go on. */
    private val _suggested = MutableStateFlow<List<AppEntry>>(emptyList())
    val suggested = _suggested.asStateFlow()
    val kidsUsedMin = kids.usedMin
    /** Kids profiles lock when the daily limit is used up or during bedtime. */
    val kidsLocked: StateFlow<Boolean> = kids.locked

    init {
        reload()
        viewModelScope.launch { g.apps.packageChanges().collect { reload() } }
        viewModelScope.launch {
            // refresh TV rows when Shizuku becomes ready, then periodically
            shizukuState.collectLatest {
                delay(1200)   // after the first screen is up
                while (true) { refreshTvContent(); delay(5 * 60_000L) }
            }
        }
        viewModelScope.launch {
            _focusedApp.collectLatest { a ->
                val bmp = a?.banner ?: a?.icon ?: return@collectLatest
                delay(150)
                val manual = a?.packageName?.let { ui.value.prefs.appSeeds[it] }
                _focusSeed.value = manual?.let { Color(it) } ?: withContext(Dispatchers.Default) {
                    runCatching { Color(com.example.m3etvlauncher.ui.home.appColors(a)[0]) }.getOrNull()
                } ?: _focusSeed.value
            }
        }
    }

    init {
        // Clock icons of the built-in pack show the time: redraw just those each minute.
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                delay(60_000 - System.currentTimeMillis() % 60_000 + 200)
                val p = prefsRepo.current()
                val cfg = com.example.m3etvlauncher.data.AppRepository.IconConfig(p.iconPack, p.themedIcons, p.appIcons, p.iconStyle, p.customSeed, p.tvPackIcons)
                val list = apps.value ?: continue
                if (list.none { g.apps.isClock(it.packageName) }) continue
                apps.value = list.map { a -> g.apps.clockIcon(a.packageName, cfg)?.let { a.copy(icon = it) } ?: a }
            }
        }
        // Calendar icons of the built-in pack show the date: draw them again after midnight.
        viewModelScope.launch {
            while (true) {
                val c = java.util.Calendar.getInstance()
                val next = (c.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 5) }
                delay(next.timeInMillis - c.timeInMillis)
                if (prefsRepo.current().iconPack.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX)) reload()
            }
        }
    }

    init {
        // A different icon pack reloads the app list with its icons.
        viewModelScope.launch {
            prefsRepo.prefs.map { listOf(it.iconPack, it.themedIcons, it.appIcons, it.iconStyle, it.customSeed, it.tvPackIcons) }.distinctUntilChanged().drop(1).collect { reload() }
        }
    }

    fun onAppFocused(a: AppEntry) { _focusedApp.value = a }

    /** Choose an app's color by hand (null = automatic). Re-applies the theme if it is focused. */
    fun setAppSeed(pkg: String, seed: Int?) {
        updatePrefs { p -> p.copy(appSeeds = if (seed == null) p.appSeeds - pkg else p.appSeeds + (pkg to seed)) }
        if (_focusedApp.value?.packageName == pkg) seed?.let { _focusSeed.value = Color(it) }
    }
    fun clearFocusedApp() { _focusedApp.value = null }

    /** Time is up: stop the kids' apps and return to the (locked) home screen. */
    private suspend fun enforceKidsLimit(allowed: Set<String>) {
        val ctx = getApplication<Application>()
        allowed.filter { it != ctx.packageName }.forEach { ShizukuManager.tryExec("am force-stop $it") }
        runCatching {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Update checks live in their own model; the settings screens read it through here. */
    val updates = com.example.m3etvlauncher.core.UpdateModel(getApplication(), viewModelScope) { _log.value = it }
    val update get() = updates.release
    fun checkUpdateNow() = updates.checkNow { launchIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it))) }
    init {
        com.example.m3etvlauncher.core.HomeModes.follow(viewModelScope, prefsRepo)
        viewModelScope.launch { delay(30_000); if (prefsRepo.current().updateCheck) updates.check() }
    }

    fun reload() = viewModelScope.launch {
        val ctx = getApplication<Application>()
        // Cold start: draw the saved list right away; the real one replaces it when ready.
        if (apps.value == null) com.example.m3etvlauncher.data.AppSnapshot.load(ctx)?.let { if (apps.value == null) apps.value = it }
        val pr = prefsRepo.current()
        val cfg = com.example.m3etvlauncher.data.AppRepository.IconConfig(pr.iconPack, pr.themedIcons, pr.appIcons, pr.iconStyle, pr.customSeed, pr.tvPackIcons)
        // Visible first: the apps on the home screen get their fresh icons before the rest of the list is loaded.
        val onScreen = (pr.profile.favorites + pr.phoneDock + _recentApps.value.map { it.packageName }).toSet()
        val shown = apps.value
        if (shown != null && onScreen.isNotEmpty()) {
            val first = g.apps.loadApps(cfg, onScreen).associateBy { it.packageName }
            apps.value = shown.map { first[it.packageName] ?: it } + first.values.filter { f -> shown.none { it.packageName == f.packageName } }
        }
        apps.value = g.apps.loadApps(cfg)
        apps.value?.let { list -> launch(Dispatchers.IO) { kotlinx.coroutines.delay(3000); com.example.m3etvlauncher.data.AppSnapshot.save(ctx, list) } }
        // Colors are worked out after the first screen is up, off the main thread.
        apps.value?.let { list -> launch(Dispatchers.Default) { kotlinx.coroutines.delay(1500); com.example.m3etvlauncher.ui.home.prewarmColors(list) } }
        refreshHomes()
    }

    fun refreshRecents() = viewModelScope.launch {
        val p = ui.value.prefs.profile
        _recentApps.value = recents().filter { it.packageName !in p.hidden && (!p.kids || it.packageName in p.allowed) && it.packageName != getApplication<Application>().packageName }.take(12)
        val byPkg = ui.value.all.associateBy { it.packageName }
        _suggested.value = withContext(Dispatchers.IO) { com.example.m3etvlauncher.core.LaunchStats.suggest(getApplication(), 12) }.mapNotNull { byPkg[it] }
            .filter { it.packageName !in p.hidden && (!p.kids || it.packageName in p.allowed) }.take(8).let { if (it.size < 3) emptyList() else it }
    }

    fun refreshTvContent() = viewModelScope.launch {
        refreshRecents()
        _watchNext.value = runCatching { g.tv.watchNext() }.getOrDefault(emptyList())
        _channels.value = runCatching { g.tv.channels() }.getOrDefault(emptyList())
    }

    fun refreshHomes() = switcher.refresh()

    fun launch(pkg: String) {
        if (kidsLocked.value) return
        if (pkg in kids.blocked.value) { _log.value = "このアプリは今日の利用時間が終わりました"; return }
        val intent = g.apps.launchIntent(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        val ctx = getApplication<Application>()
        val p = ui.value.prefs
        val LA = com.example.m3etvlauncher.ui.components.LaunchAnim
        // Start at once; with the animation on, the app's window grows out of its icon.
        val opts = if (p.launchAnimation && !p.calmMotion) LA.options(pkg) else null
        LA.onLaunched(pkg, opts)
        com.example.m3etvlauncher.core.LaunchStats.record(ctx, pkg)
        runCatching { if (opts != null) (LA.root?.context ?: ctx).startActivity(intent, opts) else ctx.startActivity(intent) }
    }

    fun launchIntent(i: Intent?) { i?.let { runCatching { getApplication<Application>().startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }

    fun toggleFavorite(pkg: String) = viewModelScope.launch { prefsRepo.toggleFavorite(pkg) }
    fun moveFavorite(pkg: String, d: Int) = viewModelScope.launch { prefsRepo.moveFavorite(pkg, d) }
    fun moveApp(visible: List<String>, pkg: String, d: Int) = viewModelScope.launch { prefsRepo.moveApp(visible, pkg, d) }
    fun addToFolder(id: String, pkg: String) = viewModelScope.launch { prefsRepo.addToFolder(id, pkg) }
    fun newFolder(name: String, pkg: String?) = viewModelScope.launch { prefsRepo.createFolder(name, pkg) }
    fun removeFromFolder(id: String, pkg: String) = viewModelScope.launch { prefsRepo.removeFromFolder(id, pkg) }
    fun renameFolder(id: String, name: String) = viewModelScope.launch { prefsRepo.renameFolder(id, name) }
    fun deleteFolder(id: String) = viewModelScope.launch { prefsRepo.deleteFolder(id) }

    private fun editProfile(f: (com.example.m3etvlauncher.data.Profile) -> com.example.m3etvlauncher.data.Profile) =
        updatePrefs { p -> p.copy(profiles = p.profiles.map { if (it.id == p.profile.id) f(it) else it }) }
    /** Phone home layout edits live in their own model. */
    val layout = com.example.m3etvlauncher.core.HomeLayoutModel(viewModelScope, prefsRepo) { ui.value }
    fun editPhoneDock(f: (List<String>) -> List<String>) = layout.editPhoneDock(f)
    fun reorderHome(visible: List<String>, pkg: String, to: Int, dock: List<String>) = layout.reorderHome(visible, pkg, to, dock)
    fun setHomeSlots(tokens: List<String>, dock: List<String>, keepGaps: Boolean = false) = layout.setHomeSlots(tokens, dock, keepGaps)
    fun mergeIntoFolder(target: String, dragged: String, dock: List<String>) = layout.mergeIntoFolder(target, dragged, dock)
    /** Save a backup right away (layout, folders, dock and settings). */
    fun backupNow() = runShell {
        val p = prefsRepo.prefs.first()
        "バックアップ: " + com.example.m3etvlauncher.core.Backup.save(getApplication(), p).message.ifBlank { "保存先が設定されていません（設定 → バックアップ）" }
    }

    /** Run what a remote button is bound to. Returns false when nothing is bound. */
    fun runKeyAction(b: com.example.m3etvlauncher.data.KeyBinding): Boolean {
        when (b.action) {
            com.example.m3etvlauncher.data.KeyAction.None -> return false
            com.example.m3etvlauncher.data.KeyAction.Search -> go(Route.Search)
            com.example.m3etvlauncher.data.KeyAction.Notifications -> go(Route.Notifications)
            com.example.m3etvlauncher.data.KeyAction.QuickSettings -> go(Route.QuickSettings)
            com.example.m3etvlauncher.data.KeyAction.Settings -> if (!ui.value.prefs.profile.kids) go(Route.Settings) else return false
            com.example.m3etvlauncher.data.KeyAction.AllApps -> go(Route.AllApps)
            com.example.m3etvlauncher.data.KeyAction.Inputs -> go(Route.Inputs)
            com.example.m3etvlauncher.data.KeyAction.Home -> home()
            com.example.m3etvlauncher.data.KeyAction.Screensaver -> runShell { com.example.m3etvlauncher.core.Privileges.startScreensaver(getApplication()) }
            com.example.m3etvlauncher.data.KeyAction.App -> if (b.pkg.isNotBlank()) launch(b.pkg) else return false
            com.example.m3etvlauncher.data.KeyAction.NotificationShade -> com.example.m3etvlauncher.core.PhoneActions.expandNotifications(getApplication())
            com.example.m3etvlauncher.data.KeyAction.Guide -> go(Route.Guide)
            com.example.m3etvlauncher.data.KeyAction.Remote -> if (!ui.value.prefs.profile.kids) go(Route.Remote) else return false
            com.example.m3etvlauncher.data.KeyAction.Sleep -> shell("input keyevent 223", "画面オフ")
        }
        return true
    }

    fun toast(t: String) = android.widget.Toast.makeText(getApplication(), com.example.m3etvlauncher.core.tr(t), android.widget.Toast.LENGTH_LONG).show()
    fun setLocked(pkg: String, on: Boolean) = editProfile { it.copy(locked = if (on) it.locked + pkg else it.locked - pkg) }.also { viewModelScope.launch { kotlinx.coroutines.delay(500); refreshRecents() } }
    fun toggleHidden(pkg: String) = viewModelScope.launch { prefsRepo.toggleHidden(pkg) }
    fun updatePrefs(t: (Prefs) -> Prefs) = viewModelScope.launch { prefsRepo.update(t) }

    /** Recently used apps from UsageStats (permission granted via Shizuku appops). */
    suspend fun recents(): List<AppEntry> = withContext(Dispatchers.IO) {
        val usm = getApplication<Application>().getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val stats = runCatching { usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 7 * 86_400_000L, now) }.getOrNull().orEmpty()
        val byPkg = ui.value.all.associateBy { it.packageName }
        stats.filter { it.lastTimeUsed > 0 }.sortedByDescending { it.lastTimeUsed }
            .mapNotNull { byPkg[it.packageName] }.distinctBy { it.packageName }.take(20)
    }

    // ---- shell-backed actions ----
    fun takeOver(targets: Set<String>) = runShell { switcher.takeOver(targets, ui.value.prefs.disabledLaunchers) }

    fun restore() = runShell { switcher.restore(ui.value.prefs.disabledLaunchers) }

    fun shell(cmd: String, label: String = cmd) = shellModel.shell(cmd, label)

    /** Open the device's own launcher as an app; the default home stays ours. */
    fun openStockLauncher(h: HomeApp) = runShell { com.example.m3etvlauncher.core.StockLauncher.open(getApplication(), h.packageName, h.label) }

    fun runShell(block: suspend () -> String) = shellModel.run(block)

    fun clearLog() = shellModel.clear()
}
