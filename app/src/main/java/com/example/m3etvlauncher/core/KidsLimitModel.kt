package com.example.m3etvlauncher.core

import android.app.Application
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.data.appsOverLimit
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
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
import kotlinx.coroutines.launch

/** Kids profiles: daily time used, apps whose own time is up, and whether the profile is locked. */
class KidsLimitModel(private val app: Application, scope: CoroutineScope, prefs: PrefsRepository, private val enforce: suspend (Set<String>) -> Unit) {
    private val _usedMin = MutableStateFlow(0L)
    val usedMin = _usedMin.asStateFlow()
    private val _blocked = MutableStateFlow<Set<String>>(emptySet())
    val blocked = _blocked.asStateFlow()
    private val hour = MutableStateFlow(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))

    /** Locked when the daily limit is used up or during bedtime. */
    val locked: StateFlow<Boolean> = combine(_usedMin, prefs.prefs, hour) { used, p, h ->
        p.profile.kids && ((p.profile.dailyLimitMin > 0 && used >= p.profile.dailyLimitMin) || p.inBedtime(h))
    }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch { while (true) { hour.value = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); delay(60_000) } }
        scope.launch {
            prefs.prefs.map { it.profile }.distinctUntilChanged().collectLatest { p ->
                if (!p.kids || (p.dailyLimitMin <= 0 && p.appLimits.isEmpty())) { _usedMin.value = 0; _blocked.value = emptySet(); return@collectLatest }
                var enforced = false
                while (true) {
                    val today = Usage.todayMinutes(app)
                    _usedMin.value = p.allowed.sumOf { today[it] ?: 0L }
                    // Per-app limits: stop and block only the apps whose own time is up.
                    val over = appsOverLimit(p.appLimits, today)
                    (over - _blocked.value).forEach { ShizukuManager.tryExec("am force-stop $it") }
                    _blocked.value = over
                    val overTotal = p.dailyLimitMin > 0 && _usedMin.value >= p.dailyLimitMin
                    if (overTotal && !enforced) enforce(p.allowed)
                    enforced = overTotal   // resets after midnight when usage drops back
                    delay(60_000)
                }
            }
        }
    }
}
