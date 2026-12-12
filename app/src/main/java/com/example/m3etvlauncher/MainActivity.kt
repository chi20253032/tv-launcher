package com.example.m3etvlauncher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.ui.home.HomeScreen
import com.example.m3etvlauncher.ui.settings.SettingsScreen
import com.example.m3etvlauncher.ui.theme.LauncherTheme

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private var homePressed by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuManager.init()

        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            var screen by rememberSaveable { mutableStateOf(Screen.Home) }

            // HOME press while already on top → go back to home screen.
            androidx.compose.runtime.LaunchedEffect(homePressed) { screen = Screen.Home }

            LauncherTheme(seed = ui.prefs.themeSeed) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
                    label = "screen",
                ) { s ->
                    when (s) {
                        Screen.Home -> {
                            BackHandler { /* launcher: swallow back */ }
                            HomeScreen(
                                vm = vm,
                                onOpenSettings = { screen = Screen.Settings },
                                onAppInfo = ::openAppInfo,
                                onUninstall = ::uninstall,
                                onOpenSystemSettings = ::openSystemSettings,
                            )
                        }
                        Screen.Settings -> {
                            BackHandler { screen = Screen.Home }
                            SettingsScreen(vm = vm, onBack = { screen = Screen.Home })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed++
    }

    override fun onResume() {
        super.onResume()
        ShizukuManager.refresh()
        vm.refreshHomes()
    }

    private fun openAppInfo(pkg: String) = runCatching {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    @Suppress("DEPRECATION")
    private fun uninstall(pkg: String) = runCatching {
        startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")))
    }

    private fun openSystemSettings() = runCatching {
        startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    enum class Screen { Home, Settings }
}
