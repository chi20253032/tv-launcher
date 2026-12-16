package com.example.m3etvlauncher.core

import android.app.Application
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.shizuku.HomeApp
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Other launchers on the device: finding them, turning them off and back on. */
class HomeSwitchModel(private val app: Application, private val scope: CoroutineScope, private val prefs: PrefsRepository) {
    private val _homes = MutableStateFlow<List<HomeApp>>(emptyList())
    val homes = _homes.asStateFlow()
    private val _enabled = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val enabled = _enabled.asStateFlow()

    fun refresh() = scope.launch(Dispatchers.Default) {
        val list = LauncherSwitcher.findOtherHomes(app)
        _homes.value = list
        _enabled.value = list.associate { it.packageName to LauncherSwitcher.isEnabled(app, it.packageName) }
    }

    suspend fun takeOver(targets: Set<String>, alreadyDisabled: Set<String>): String {
        val sb = StringBuilder()
        val r = LauncherSwitcher.setAsDefaultHome(app)
        sb.appendLine("デフォルトのホームに設定: ${if (r.ok) "OK" else "失敗 ${r.err}"}")
        val disabled = alreadyDisabled.toMutableSet()
        for (pkg in targets) {
            val d = LauncherSwitcher.disable(pkg)
            sb.appendLine("$pkg を無効化: ${if (d.ok) "OK" else "失敗 ${d.err.ifBlank { d.out }}"}")
            if (d.ok) disabled += pkg
        }
        prefs.update { it.copy(disabledLaunchers = disabled) }
        return sb.toString()
    }

    suspend fun restore(disabled: Set<String>): String {
        val sb = StringBuilder()
        val all = disabled + _enabled.value.filterValues { !it }.keys
        val remaining = all.toMutableSet()
        for (pkg in all) {
            val r = LauncherSwitcher.enable(pkg)
            sb.appendLine("$pkg を有効化: ${if (r.ok) "OK" else "失敗 ${r.err}"}")
            if (r.ok) remaining -= pkg
        }
        prefs.update { it.copy(disabledLaunchers = remaining) }
        return sb.toString()
    }
}
