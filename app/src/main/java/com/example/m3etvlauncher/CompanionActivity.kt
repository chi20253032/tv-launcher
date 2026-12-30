package com.example.m3etvlauncher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.DeviceKind
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.ThemeMode
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.service.CompanionService
import com.example.m3etvlauncher.ui.companion.Companion
import com.example.m3etvlauncher.ui.companion.CompanionModel
import com.example.m3etvlauncher.ui.components.CrashPrompt
import com.example.m3etvlauncher.ui.theme.LauncherTheme

/** What opens from the app icon on a phone or tablet. */
class CompanionActivity : ComponentActivity() {
    val model: CompanionModel by viewModels()
    private var link by mutableStateOf<PairLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A TV started this way shows its home.
        if (DeviceKind.isTv(this)) { startActivity(Intent(this, MainActivity::class.java)); finish(); return }
        enableEdgeToEdge()
        if (savedInstanceState == null) link = intent.dataString?.let { PairLink.parse(it) }
        setContent {
            val p by produceState<Prefs?>(null) { App.instance.prefs.prefs.collect { value = it } }
            // Follows the phone: colours from its wallpaper, light or dark as it is set.
            LauncherTheme(ThemeSeed.Dynamic, mode = if (androidx.compose.foundation.isSystemInDarkTheme()) ThemeMode.Dark else ThemeMode.Light, style = p?.paletteStyle ?: Prefs().paletteStyle) {
                CrashPrompt()
                Companion(model, link) { link = null }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); intent.dataString?.let { PairLink.parse(it) }?.let { link = it } }
    override fun onStart() { super.onStart(); if (!isFinishing) { model.start(); CompanionService.sync(this) } }
    override fun onStop() { super.onStop(); if (!isFinishing || !DeviceKind.isTv(this)) model.stop() }
}
