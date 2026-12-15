package com.example.m3etvlauncher

import com.example.m3etvlauncher.data.scheduledFor

import kotlinx.coroutines.flow.drop
import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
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
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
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
    val prefs: Prefs = Prefs(),
)

data class NetState(val connected: Boolean = false, val wifi: Boolean = false, val ethernet: Boolean = false)

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val g = app as App
    val prefsRepo = g.prefs

    // ---- navigation ----
    val stack = mutableStateListOf<Route>(Route.Home)
    fun go(r: Route) { if (stack.lastOrNull() != r) stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); homeFocusTick.intValue++ }
    fun replace(r: Route) { stack.clear(); stack.add(r); if (r == Route.Home) homeFocusTick.intValue++ }

    /** Bumped whenever Home should (re)take initial focus. */
    val homeFocusTick = androidx.compose.runtime.mutableIntStateOf(0)

    // ---- apps & prefs ----
    private val apps = MutableStateFlow<List<AppEntry>?>(null)
    val shizukuState: StateFlow<ShizukuState> = ShizukuManager.state

    val ui: StateFlow<HomeUi> = combine(apps, prefsRepo.prefs) { list, prefs ->
        if (list == null) return@combine HomeUi(loading = true, prefs = prefs)
        val p = prefs.profile
        val byPkg = list.associateBy { it.packageName }
        val allowed: (AppEntry) -> Boolean = { !p.kids || it.packageName in p.allowed }
        val visible = list.filter { it.packageName !in p.hidden && allowed(it) }
        HomeUi(
            loading = false,
            all = list,
            favorites = p.favorites.mapNotNull { byPkg[it] }.filter(allowed),
            tvApps = com.example.m3etvlauncher.data.orderBy(visible.filter { it.isTvApp }, p.appOrder) { it.packageName },
            otherApps = com.example.m3etvlauncher.data.orderBy(visible.filter { !it.isTvApp }, p.appOrder) { it.packageName },
            hiddenApps = list.filter { it.packageName in p.hidden },
            prefs = prefs,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUi())

    // ---- home content ----
    private val _watchNext = MutableStateFlow<List<TvProgram>>(emptyList())
    val watchNext = _watchNext.asStateFlow()
    private val _channels = MutableStateFlow<List<TvChannelRow>>(emptyList())
    val channels = _channels.asStateFlow()
    private val _weather = MutableStateFlow<Weather?>(null)
    val weather = _weather.asStateFlow()
    private val _net = MutableStateFlow(NetState())
    val net = _net.asStateFlow()

    /** Seed colour taken from the focused app's banner (ThemeSeed.Banner). */
    private val _focusSeed = MutableStateFlow<Color?>(null)
    val focusSeed = _focusSeed.asStateFlow()
    private val _focusedApp = MutableStateFlow<AppEntry?>(null)
    val focusedApp = _focusedApp.asStateFlow()

    // ---- launcher switching ----
    private val _homes = MutableStateFlow<List<HomeApp>>(emptyList())
    val homes = _homes.asStateFlow()
    private val _homesEnabled = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val homesEnabled = _homesEnabled.asStateFlow()
    private val _log = MutableStateFlow<String?>(null)
    val log = _log.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    // ---- kids daily limit ----
    private val _kidsUsedMin = MutableStateFlow(0L)
    /** Kids: apps whose own daily limit is used up. */
    private val _blockedApps = MutableStateFlow<Set<String>>(emptySet())
    val blockedApps = _blockedApps.asStateFlow()
    /** Recently used apps for the Home row. */
    private val _recentApps = MutableStateFlow<List<AppEntry>>(emptyList())
    val recentApps = _recentApps.asStateFlow()
    val kidsUsedMin = _kidsUsedMin.asStateFlow()
    private val _hour = MutableStateFlow(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
    /** Kids profiles lock when the daily limit is used up or during bedtime. */
    val kidsLocked: StateFlow<Boolean> = combine(_kidsUsedMin, prefsRepo.prefs, _hour) { used, p, hour ->
        p.profile.kids && ((p.profile.dailyLimitMin > 0 && used >= p.profile.dailyLimitMin) || p.inBedtime(hour))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        reload()
        viewModelScope.launch { g.apps.packageChanges().collect { reload() } }
        viewModelScope.launch {
            while (true) { _hour.value = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); delay(60_000) }
        }
        viewModelScope.launch {
            prefsRepo.prefs.map { Triple(it.weatherLat, it.weatherLon, it.slowRefresh) }.distinctUntilChanged().collectLatest { (lat, lon, slow) ->
                delay(1500)   // after the first screen is up
                while (true) {
                    _weather.value = runCatching { g.weather.current(lat, lon) }.getOrNull() ?: _weather.value
                    delay((if (slow) 120 else 30) * 60_000L)
                }
            }
        }
        viewModelScope.launch {
            // refresh TV rows when Shizuku becomes ready, then periodically
            shizukuState.collectLatest {
                delay(1200)   // after the first screen is up
                while (true) { refreshTvContent(); delay(5 * 60_000L) }
            }
        }
        watchNetwork()
        viewModelScope.launch {
            prefsRepo.prefs.map { it.profile }.distinctUntilChanged().collectLatest { p ->
                if (!p.kids || (p.dailyLimitMin <= 0 && p.appLimits.isEmpty())) { _kidsUsedMin.value = 0; _blockedApps.value = emptySet(); return@collectLatest }
                var enforced = false
                while (true) {
                    val today = com.example.m3etvlauncher.core.Usage.todayMinutes(getApplication())
                    _kidsUsedMin.value = p.allowed.sumOf { today[it] ?: 0L }
                    // Per-app limits: stop and block only the apps whose own time is up.
                    val over = com.example.m3etvlauncher.data.appsOverLimit(p.appLimits, today)
                    (over - _blockedApps.value).forEach { ShizukuManager.tryExec("am force-stop $it") }
                    _blockedApps.value = over
                    val overTotal = p.dailyLimitMin > 0 && _kidsUsedMin.value >= p.dailyLimitMin
                    if (overTotal && !enforced) enforceKidsLimit(p.allowed)
                    enforced = overTotal   // resets after midnight when usage drops back
                    delay(60_000)
                }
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
        // A different icon pack reloads the app list with its icons.
        viewModelScope.launch {
            prefsRepo.prefs.map { it.iconPack to it.themedIcons }.distinctUntilChanged().drop(1).collect { reload() }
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

    private val _update = MutableStateFlow<com.example.m3etvlauncher.core.UpdateCheck.Release?>(null)
    val update = _update.asStateFlow()
    /** Asks GitHub for the latest release; opens it when one is already known to be newer. */
    fun checkUpdateNow() = viewModelScope.launch {
        _update.value?.let { r -> launchIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.url))); return@launch }
        val r = com.example.m3etvlauncher.core.UpdateCheck.latest()
        val mine = runCatching { getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0).versionName }.getOrNull() ?: "0"
        _update.value = r?.takeIf { com.example.m3etvlauncher.core.UpdateCheck.isNewer(it.version, mine) }
        _log.value = if (r == null) "更新を確認できませんでした" else if (_update.value != null) "新しいバージョン ${r.version} があります" else "最新です（$mine）"
    }
    init {
        // Home modes: follow each profile's schedule, once per change of hour, so a manual switch holds until the next one.
        viewModelScope.launch {
            var lastHour = -1
            while (true) {
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                if (hour != lastHour) {
                    lastHour = hour
                    val pr = prefsRepo.current()
                    val target = pr.profiles.filter { !it.kids }.scheduledFor(hour)
                    if (target != null && target.id != pr.currentProfileId && !pr.profile.kids)
                        prefsRepo.update { it.copy(currentProfileId = target.id) }
                }
                delay(60_000)
            }
        }
        viewModelScope.launch {
            delay(30_000)
            if (prefsRepo.current().updateCheck) {
                val r = com.example.m3etvlauncher.core.UpdateCheck.latest()
                val mine = runCatching { getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0).versionName }.getOrNull() ?: "0"
                _update.value = r?.takeIf { com.example.m3etvlauncher.core.UpdateCheck.isNewer(it.version, mine) }
            }
        }
    }

    fun reload() = viewModelScope.launch {
        val ctx = getApplication<Application>()
        // Cold start: draw the saved list right away; the real one replaces it when ready.
        if (apps.value == null) com.example.m3etvlauncher.data.AppSnapshot.load(ctx)?.let { if (apps.value == null) apps.value = it }
        apps.value = prefsRepo.current().let { g.apps.loadApps(it.iconPack, it.themedIcons) }
        apps.value?.let { list -> launch(Dispatchers.IO) { kotlinx.coroutines.delay(3000); com.example.m3etvlauncher.data.AppSnapshot.save(ctx, list) } }
        // Colors are worked out after the first screen is up, off the main thread.
        apps.value?.let { list -> launch(Dispatchers.Default) { kotlinx.coroutines.delay(1500); com.example.m3etvlauncher.ui.home.prewarmColors(list) } }
        refreshHomes()
    }

    fun refreshRecents() = viewModelScope.launch {
        val p = ui.value.prefs.profile
        _recentApps.value = recents().filter { it.packageName !in p.hidden && (!p.kids || it.packageName in p.allowed) && it.packageName != getApplication<Application>().packageName }.take(12)
    }

    fun refreshTvContent() = viewModelScope.launch {
        refreshRecents()
        _watchNext.value = runCatching { g.tv.watchNext() }.getOrDefault(emptyList())
        _channels.value = runCatching { g.tv.channels() }.getOrDefault(emptyList())
    }

    private fun watchNetwork() {
        val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
        fun update() {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            _net.value = NetState(
                connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
                ethernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true,
            )
        }
        update()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update()
            override fun onLost(network: Network) = update()
            override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) = update()
        }
        if (runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess) {
            addCloseable { runCatching { cm.unregisterNetworkCallback(cb) } }
        }
    }

    fun refreshHomes() = viewModelScope.launch(Dispatchers.Default) {
        val list = LauncherSwitcher.findOtherHomes(getApplication())
        _homes.value = list
        _homesEnabled.value = list.associate { it.packageName to LauncherSwitcher.isEnabled(getApplication(), it.packageName) }
    }

    fun launch(pkg: String) {
        if (kidsLocked.value) return
        if (pkg in _blockedApps.value) { _log.value = "このアプリは今日の利用時間が終わりました"; return }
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
    /** Phone dock contents (keeps at most five). */
    fun editPhoneDock(f: (List<String>) -> List<String>) = updatePrefs { p -> p.copy(phoneDock = f(p.phoneDock).distinct().take(5)) }
    /** Drag on the phone home: move [pkg] to [to] among [visible]; the dock is frozen so it doesn't shift. */
    fun reorderHome(visible: List<String>, pkg: String, to: Int, dock: List<String>) = updatePrefs { p ->
        val l = visible.toMutableList(); l.remove(pkg); l.add(to.coerceIn(0, l.size), pkg)
        val fav = l + p.profile.favorites.filter { it !in l }
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(favorites = fav) else it })
    }
    /** Phone home layout: apps and empty places ("_gap") in order. Trailing empty places are dropped unless [keepGaps]. */
    fun setHomeSlots(tokens: List<String>, dock: List<String>, keepGaps: Boolean = false) = updatePrefs { p ->
        var t = tokens
        if (!keepGaps) t = t.dropLastWhile { it.startsWith(com.example.m3etvlauncher.ui.phone.GAP) }
        val fav = t + p.profile.favorites.filter { it !in t && !it.startsWith(com.example.m3etvlauncher.ui.phone.GAP) }
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(favorites = fav) else it })
    }
    /** Drop one app onto another: they become a new folder (or join the folder the target is already in). */
    fun mergeIntoFolder(target: String, dragged: String, dock: List<String>) = updatePrefs { p ->
        val prof = p.profile
        val folders = prof.folders + com.example.m3etvlauncher.data.AppFolder(name = "フォルダ", apps = listOf(target, dragged))
        val visible = ui.value.let { u -> (u.favorites.ifEmpty { u.otherApps + u.tvApps }).map { it.packageName } }
        val fav = (prof.favorites.ifEmpty { visible }) - target - dragged
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == prof.id) it.copy(folders = folders, favorites = fav) else it })
    }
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
            com.example.m3etvlauncher.data.KeyAction.Sleep -> shell("input keyevent 223", "画面オフ")
        }
        return true
    }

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
    fun takeOver(targets: Set<String>) = runShell {
        val sb = StringBuilder()
        val r = LauncherSwitcher.setAsDefaultHome(getApplication())
        sb.appendLine("デフォルトのホームに設定: ${if (r.ok) "OK" else "失敗 ${r.err}"}")
        val disabled = ui.value.prefs.disabledLaunchers.toMutableSet()
        for (pkg in targets) {
            val d = LauncherSwitcher.disable(pkg)
            sb.appendLine("$pkg を無効化: ${if (d.ok) "OK" else "失敗 ${d.err.ifBlank { d.out }}"}")
            if (d.ok) disabled += pkg
        }
        prefsRepo.update { it.copy(disabledLaunchers = disabled) }
        sb.toString()
    }

    fun restore() = runShell {
        val sb = StringBuilder()
        val all = ui.value.prefs.disabledLaunchers + _homesEnabled.value.filterValues { !it }.keys
        val remaining = all.toMutableSet()
        for (pkg in all) {
            val r = LauncherSwitcher.enable(pkg)
            sb.appendLine("$pkg を有効化: ${if (r.ok) "OK" else "失敗 ${r.err}"}")
            if (r.ok) remaining -= pkg
        }
        prefsRepo.update { it.copy(disabledLaunchers = remaining) }
        sb.toString()
    }

    fun shell(cmd: String, label: String = cmd) = runShell {
        val r = ShizukuManager.exec(cmd)
        "$label: ${if (r.ok) "OK" else "失敗 ${r.err.ifBlank { r.out }}"}"
    }

    /** Open the device's own launcher as an app; the default home stays ours. */
    fun openStockLauncher(h: HomeApp) = runShell { com.example.m3etvlauncher.core.StockLauncher.open(getApplication(), h.packageName, h.label) }

    fun runShell(block: suspend () -> String) = viewModelScope.launch {
        _busy.value = true
        _log.value = runCatching { block() }.getOrElse { "エラー: ${it.message}" }
        refreshHomes()
        _busy.value = false
    }

    fun clearLog() { _log.value = null }
}
