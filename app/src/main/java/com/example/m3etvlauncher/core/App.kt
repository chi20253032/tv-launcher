package com.example.m3etvlauncher.core

import android.app.Application
import com.example.m3etvlauncher.data.AppRepository
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.data.TmdbRepository
import com.example.m3etvlauncher.data.TvContentRepository
import com.example.m3etvlauncher.data.WeatherRepository
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Simple service locator: the app is small enough that a DI framework isn't worth it. */
class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs by lazy { PrefsRepository(this) }
    val apps by lazy { AppRepository(this) }
    val tv by lazy { TvContentRepository(this) }
    val weather by lazy { WeatherRepository() }
    val tmdb by lazy { TmdbRepository() }
    val settings by lazy { SystemSettings(prefs) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppColors.disk = getSharedPreferences("app_colors", MODE_PRIVATE)
        ShizukuManager.init()
        startAutoBackup()
        CrashLog.install(this)
        Lang.start(this)
        if (!DeviceKind.isTv(this)) return
        scope.launch { SettingsUndo.onStart(this@App) }
        Automation.start(this)
        scope.launch { FullCompile.onStart(this@App) { prefs.current().fullCompile } }
    }

    /** Saves a backup a few seconds after settings settle, when auto backup is on. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun startAutoBackup() {
        scope.launch {
            kotlinx.coroutines.delay(5_000)   // not during start-up
            prefs.prefs
                .map { it.copy(history = emptyList()) }
                .distinctUntilChanged()
                .drop(1) // the value loaded at start-up is already backed up
                .debounce(3_000)
                .collect { p -> if (p.autoBackup && p.onboardingDone) runCatching { Backup.save(this@App, p) } }
        }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
