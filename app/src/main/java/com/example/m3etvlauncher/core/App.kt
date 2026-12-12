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
        ShizukuManager.init()
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
