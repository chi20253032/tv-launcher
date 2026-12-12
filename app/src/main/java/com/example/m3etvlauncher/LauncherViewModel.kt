package com.example.m3etvlauncher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.AppRepository
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.shizuku.HomeApp
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUi(
    val loading: Boolean = true,
    val favorites: List<AppEntry> = emptyList(),
    val tvApps: List<AppEntry> = emptyList(),
    val otherApps: List<AppEntry> = emptyList(),
    val hiddenApps: List<AppEntry> = emptyList(),
    val prefs: Prefs = Prefs(),
)

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val appsRepo = AppRepository(app)
    private val prefsRepo = PrefsRepository(app)

    private val apps = MutableStateFlow<List<AppEntry>?>(null)
    val shizukuState = ShizukuManager.state

    private val _homes = MutableStateFlow<List<HomeApp>>(emptyList())
    val homes: StateFlow<List<HomeApp>> = _homes.asStateFlow()

    private val _log = MutableStateFlow<String?>(null)
    val log: StateFlow<String?> = _log.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val ui: StateFlow<HomeUi> = combine(apps, prefsRepo.prefs) { list, prefs ->
        if (list == null) return@combine HomeUi(loading = true, prefs = prefs)
        val byPkg = list.associateBy { it.packageName }
        val visible = list.filter { it.packageName !in prefs.hidden }
        HomeUi(
            loading = false,
            favorites = prefs.favorites.mapNotNull { byPkg[it] },
            tvApps = visible.filter { it.isTvApp },
            otherApps = visible.filter { !it.isTvApp },
            hiddenApps = list.filter { it.packageName in prefs.hidden },
            prefs = prefs,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUi())

    init {
        reload()
        viewModelScope.launch { appsRepo.packageChanges().collect { reload() } }
    }

    fun reload() = viewModelScope.launch {
        apps.value = appsRepo.loadApps()
        refreshHomes()
    }

    fun refreshHomes() { _homes.value = LauncherSwitcher.findOtherHomes(getApplication()) }

    fun isEnabled(pkg: String) = LauncherSwitcher.isEnabled(getApplication(), pkg)

    fun launch(pkg: String) {
        val ctx = getApplication<Application>()
        appsRepo.launchIntent(pkg)?.let {
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(it) }
        }
    }

    fun toggleFavorite(pkg: String) = viewModelScope.launch { prefsRepo.toggleFavorite(pkg) }
    fun moveFavorite(pkg: String, d: Int) = viewModelScope.launch { prefsRepo.moveFavorite(pkg, d) }
    fun toggleHidden(pkg: String) = viewModelScope.launch { prefsRepo.toggleHidden(pkg) }
    fun setTheme(seed: ThemeSeed) = viewModelScope.launch { prefsRepo.setTheme(seed) }

    /** Makes us the default HOME and disables the selected stock launchers. */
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
        prefsRepo.setDisabledLaunchers(disabled)
        sb.toString()
    }

    /** Re-enables everything we disabled. */
    fun restore() = runShell {
        val sb = StringBuilder()
        val all = ui.value.prefs.disabledLaunchers + _homes.value.filter { !isEnabled(it.packageName) }.map { it.packageName }
        val remaining = all.toMutableSet()
        for (pkg in all) {
            val r = LauncherSwitcher.enable(pkg)
            sb.appendLine("$pkg を有効化: ${if (r.ok) "OK" else "失敗 ${r.err}"}")
            if (r.ok) remaining -= pkg
        }
        prefsRepo.setDisabledLaunchers(remaining)
        sb.toString()
    }

    private fun runShell(block: suspend () -> String) = viewModelScope.launch {
        _busy.value = true
        _log.value = runCatching { block() }.getOrElse { "エラー: ${it.message}" }
        refreshHomes()
        _busy.value = false
    }

    fun clearLog() { _log.value = null }
}
