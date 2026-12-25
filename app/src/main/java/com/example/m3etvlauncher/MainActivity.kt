package com.example.m3etvlauncher

import com.example.m3etvlauncher.data.atHour
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.ui.home.HomeScreen
import com.example.m3etvlauncher.ui.screens.AllAppsScreen
import com.example.m3etvlauncher.ui.screens.DetailScreen
import com.example.m3etvlauncher.ui.screens.InputsScreen
import com.example.m3etvlauncher.ui.screens.LiveTvScreen
import com.example.m3etvlauncher.ui.screens.NotificationsScreen
import com.example.m3etvlauncher.ui.screens.OnboardingScreen
import com.example.m3etvlauncher.ui.screens.PowerMenuScreen
import com.example.m3etvlauncher.ui.screens.ProfilesScreen
import com.example.m3etvlauncher.ui.screens.QuickSettingsScreen
import com.example.m3etvlauncher.ui.screens.RecentsScreen
import com.example.m3etvlauncher.ui.screens.SearchScreen
import com.example.m3etvlauncher.ui.screens.WatchlistScreen
import com.example.m3etvlauncher.ui.settings.AccessibilityScreen
import com.example.m3etvlauncher.ui.settings.AppInfoScreen
import com.example.m3etvlauncher.ui.settings.AppsScreen
import com.example.m3etvlauncher.ui.settings.BluetoothScreen
import com.example.m3etvlauncher.ui.settings.DateLanguageScreen
import com.example.m3etvlauncher.ui.settings.DeveloperScreen
import com.example.m3etvlauncher.ui.settings.DeviceInfoScreen
import com.example.m3etvlauncher.ui.settings.DisplayScreen
import com.example.m3etvlauncher.ui.settings.HistoryScreen
import com.example.m3etvlauncher.ui.settings.KeyboardScreen
import com.example.m3etvlauncher.ui.settings.LauncherSettingsScreen
import com.example.m3etvlauncher.ui.settings.NetworkScreen
import com.example.m3etvlauncher.ui.settings.SettingsRootScreen
import com.example.m3etvlauncher.ui.settings.SoundScreen
import com.example.m3etvlauncher.ui.settings.StorageScreen
import com.example.m3etvlauncher.ui.theme.LauncherTheme

class MainActivity : ComponentActivity() {
    val vm: LauncherViewModel by viewModels()
    private var homePressed by mutableIntStateOf(0)
    private var voiceQuery by mutableStateOf("")

    // Adding a widget: bind (may ask the user once per provider), then the widget's own setup screen if it has one.
    private var pendingWidget: Pair<Int, android.appwidget.AppWidgetProviderInfo>? = null
    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (id, info) = pendingWidget ?: return@registerForActivityResult
        if (r.resultCode == RESULT_OK) configureOrSave(id, info) else { com.example.m3etvlauncher.core.Widgets.delete(this, id); pendingWidget = null }
    }
    private val configureWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (id, info) = pendingWidget ?: return@registerForActivityResult
        if (r.resultCode == RESULT_OK) saveWidget(id, info) else com.example.m3etvlauncher.core.Widgets.delete(this, id)
        pendingWidget = null
    }

    private var lockAnswer: ((Boolean) -> Unit)? = null
    private val askLock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> lockAnswer?.invoke(r.resultCode == RESULT_OK); lockAnswer = null }

    private var iconFor: String? = null
    private val pickIconImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pkg = iconFor ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val src = contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
                val side = minOf(src.width, src.height)
                val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                val out = android.graphics.Bitmap.createScaledBitmap(sq, 192, 192, true)
                val dir = java.io.File(filesDir, "custom_icons").apply { mkdirs() }
                java.io.File(dir, "$pkg.png").outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }.isSuccess
            if (ok) vm.updatePrefs { p -> p.copy(appIcons = p.appIcons + (pkg to "file:${System.currentTimeMillis()}")) }
        }
    }
    /** Choose a picture as [pkg]'s icon (cropped to a square, drawn in the icon shape). */
    fun pickIcon(pkg: String): Boolean { iconFor = pkg; return runCatching { pickIconImage.launch("image/*") }.isSuccess }

    fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        val w = com.example.m3etvlauncher.core.Widgets
        val id = w.host(this).allocateAppWidgetId()
        pendingWidget = id to info
        if (w.manager(this).bindAppWidgetIdIfAllowed(id, info.provider)) configureOrSave(id, info)
        else bindWidget.launch(android.content.Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider))
    }

    private fun configureOrSave(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        if (info.configure == null) { saveWidget(id, info); pendingWidget = null; return }
        runCatching {
            configureWidget.launch(android.content.Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setComponent(info.configure).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }.onFailure { saveWidget(id, info); pendingWidget = null }   // not exported: the widget works with its defaults
    }

    private fun saveWidget(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        val rows = com.example.m3etvlauncher.core.Widgets.defaultRows(this, info)
        vm.updatePrefs { it.copy(phoneWidgets = it.phoneWidgets + com.example.m3etvlauncher.data.PhoneWidget(id, rows)) }
    }

    override fun onStart() { super.onStart(); com.example.m3etvlauncher.core.FullCompile.visible.value = true; com.example.m3etvlauncher.service.RemoteService.sync(this); com.example.m3etvlauncher.core.Widgets.start(this); com.example.m3etvlauncher.core.HdmiWatcher.start(this) }
    override fun onStop() { super.onStop(); com.example.m3etvlauncher.core.FullCompile.visible.value = false; com.example.m3etvlauncher.core.Widgets.stop(this); com.example.m3etvlauncher.core.HdmiWatcher.stop(this) }

    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) {
            val apps = vm.ui.value.all.map { it.packageName to it.label }
            when (val c = com.example.m3etvlauncher.core.VoiceCommands.parse(text, apps)) {
                is com.example.m3etvlauncher.core.VoiceCommands.Command.Open -> vm.launch(c.pkg)
                is com.example.m3etvlauncher.core.VoiceCommands.Command.SearchIn -> {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEARCH).setPackage(c.pkg)
                        .putExtra(android.app.SearchManager.QUERY, c.query).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (runCatching { startActivity(i) }.isFailure) { voiceQuery = c.query; vm.go(Route.Search) }
                }
                is com.example.m3etvlauncher.core.VoiceCommands.Command.Search -> { voiceQuery = c.query; vm.go(Route.Search) }
                is com.example.m3etvlauncher.core.VoiceCommands.Command.Volume -> {
                    val am = getSystemService(android.media.AudioManager::class.java)
                    val s = android.media.AudioManager.STREAM_MUSIC
                    if (c.percent != null) am.setStreamVolume(s, (am.getStreamMaxVolume(s) * c.percent + 50) / 100, android.media.AudioManager.FLAG_SHOW_UI)
                    else am.adjustStreamVolume(s, if (c.step > 0) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
                }
                is com.example.m3etvlauncher.core.VoiceCommands.Command.Mute -> getSystemService(android.media.AudioManager::class.java)
                    .adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, if (c.on) android.media.AudioManager.ADJUST_MUTE else android.media.AudioManager.ADJUST_UNMUTE, android.media.AudioManager.FLAG_SHOW_UI)
                is com.example.m3etvlauncher.core.VoiceCommands.Command.Shell -> vm.shell(c.cmd, c.label)
            }
        }
    }

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "話してください")
        // Prefer the system assistant if the user configured one, else speech recognizer.
        runCatching { voice.launch(i) }.onFailure {
            runCatching { startActivity(Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openFrom(intent)
        com.example.m3etvlauncher.core.DeviceLock.confirmCredential = { i, f -> lockAnswer = f; runCatching { askLock.launch(i) }.onFailure { lockAnswer = null; f(false) } }
        // Compose draws its own focus states; the platform's default rectangular highlight must not.
        window.decorView.defaultFocusHighlightEnabled = false
        window.decorView.post {
            findViewById<android.view.ViewGroup>(android.R.id.content)?.getChildAt(0)?.defaultFocusHighlightEnabled = false
        }

        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            val seed by vm.focusSeed.collectAsStateWithLifecycle()
            val route = vm.stack.last()

            LaunchedEffect(homePressed) { if (homePressed > 0) vm.home() }
            LaunchedEffect(ui.loading, ui.prefs.onboardingDone) {
                if (!ui.loading && !ui.prefs.onboardingDone && route == Route.Home) vm.replace(Route.Onboarding)
            }

            val hour by androidx.compose.runtime.produceState(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
                while (true) { kotlinx.coroutines.delay(60_000); value = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
            }
            val mode = ui.prefs.themeMode.let { m -> if (m == com.example.m3etvlauncher.data.ThemeMode.Auto) com.example.m3etvlauncher.data.ThemeMode.Auto.atHour(hour) else m }
            LauncherTheme(seed = ui.prefs.themeSeed, bannerSeed = seed, mode = mode,
                style = ui.prefs.paletteStyle, contrast = ui.prefs.contrastLevel, customSeed = ui.prefs.customSeed, tint = ui.prefs.tintScope) {
              androidx.compose.material3.Surface(color = if (com.example.m3etvlauncher.core.DeviceKind.isPhoneUi(this@MainActivity, ui.prefs.uiMode) && ui.prefs.phoneShowWallpaper && route == Route.Home)
                  androidx.compose.ui.graphics.Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest) {
              val phone = com.example.m3etvlauncher.core.DeviceKind.isPhoneUi(this@MainActivity, ui.prefs.uiMode)
              com.example.m3etvlauncher.ui.components.OptimizingOverlay()
              com.example.m3etvlauncher.ui.components.CrashPrompt()
              if (!ui.loading) com.example.m3etvlauncher.ui.components.WhatsNew(vm, ui.prefs.onboardingDone)
              // Phones show the system wallpaper behind the home screen.
              val showWall = phone && ui.prefs.phoneShowWallpaper && route == Route.Home
              LaunchedEffect(showWall) {
                  if (showWall) { window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER); window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)) }
                  else { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER); window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK)) }
              }
              androidx.compose.runtime.CompositionLocalProvider(
                  com.example.m3etvlauncher.ui.components.LocalCalmMotion provides ui.prefs.calmMotion,
                  com.example.m3etvlauncher.ui.components.LocalMotionLevel provides ui.prefs.motionLevel.also { com.example.m3etvlauncher.ui.components.Motion.level = if (ui.prefs.calmMotion) com.example.m3etvlauncher.data.MotionLevel.Calm else it },
                  com.example.m3etvlauncher.ui.phone.LocalPhoneUi provides phone,
                  com.example.m3etvlauncher.ui.phone.LocalThemedIcons provides ui.prefs.themedIcons,
              ) {
                BackHandler(enabled = route == Route.Home) { vm.back() }   // on Home this is a no-op: a launcher never exits
                val hdmi by com.example.m3etvlauncher.core.HdmiWatcher.prompt.collectAsStateWithLifecycle()
                hdmi?.takeIf { ui.prefs.hdmiPrompt }?.let { h ->
                    val close = { com.example.m3etvlauncher.core.HdmiWatcher.prompt.value = null }
                    com.example.m3etvlauncher.ui.components.M3EDialog(onDismissRequest = close,
                        title = { com.example.m3etvlauncher.ui.components.Text("${ui.prefs.inputNames[h.id] ?: h.label} がつながりました") },
                        text = { com.example.m3etvlauncher.ui.components.Text("この入力に切り替えますか？") },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { close(); vm.go(Route.LiveTv(h.id, true)) }) { com.example.m3etvlauncher.ui.components.Text("切り替える") } },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = close) { com.example.m3etvlauncher.ui.components.Text("今はしない") } })
                }
                // Android's Navigation 3 shows the back stack; the stack itself stays in the ViewModel.
                // M3E shared axis: forward slides in from the right with an expressive spring, back the other way.
                fun axis(dir: Int): androidx.compose.animation.ContentTransform =
                    if (com.example.m3etvlauncher.ui.phone.PhoneMotion.handoff) {
                        com.example.m3etvlauncher.ui.phone.PhoneMotion.handoff = false
                        androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                    }
                    else if (ui.prefs.calmMotion) fadeIn(androidx.compose.animation.core.tween(120)) togetherWith fadeOut(androidx.compose.animation.core.tween(80))
                    else {
                        val spatial = com.example.m3etvlauncher.ui.components.Motion.slowSpatial<androidx.compose.ui.unit.IntOffset>()
                        val fx = com.example.m3etvlauncher.ui.components.Motion.effects<Float>()
                        (androidx.compose.animation.slideInHorizontally(spatial) { it / 5 * dir } + fadeIn(fx) + scaleIn(fx, initialScale = 0.96f)) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(spatial) { -it / 8 * dir } + fadeOut(fx))
                    }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                androidx.navigation3.ui.NavDisplay(
                    backStack = vm.stack,
                    onBack = { vm.back() },
                    transitionSpec = { axis(1) },
                    popTransitionSpec = { axis(-1) },
                    predictivePopTransitionSpec = { axis(-1) },
                    entryProvider = { key -> androidx.navigation3.runtime.NavEntry(key) { r -> run route@{
                    // Kids profile: lock out system areas.
                    val locked = ui.prefs.profile.kids && r !in setOf(Route.Home, Route.Search, Route.Profiles, Route.PowerMenu, Route.AllApps)
                    if (locked) { LaunchedEffect(r) { vm.home() }; return@route }
                    when (r) {
                        Route.Home -> if (phone) com.example.m3etvlauncher.ui.phone.AdaptiveHome(vm) else HomeScreen(vm, ::startVoice)
                        Route.Onboarding -> OnboardingScreen(vm)
                        Route.Search -> SearchScreen(vm, voiceQuery, ::startVoice)
                        is Route.Detail -> DetailScreen(vm, r.type, r.id)
                        Route.Watchlist -> WatchlistScreen(vm)
                        Route.Notifications -> NotificationsScreen(vm)
                        Route.QuickSettings -> QuickSettingsScreen(vm)
                        Route.Inputs -> InputsScreen(vm)
                        is Route.LiveTv -> LiveTvScreen(vm, r.inputId, r.passthrough, r.channelId)
                        Route.Recents -> RecentsScreen(vm)
                        Route.AllApps -> if (phone) com.example.m3etvlauncher.ui.phone.PhoneDrawer(vm) else AllAppsScreen(vm)
                        is Route.AppInfo -> AppInfoScreen(vm, r.pkg)
                        Route.Profiles -> ProfilesScreen(vm)
                        Route.PowerMenu -> PowerMenuScreen(vm)
                        Route.Settings -> SettingsRootScreen(vm)
                        Route.Network -> NetworkScreen(vm)
                        Route.Bluetooth -> BluetoothScreen(vm)
                        Route.Display -> DisplayScreen(vm)
                        Route.Sound -> SoundScreen(vm)
                        Route.Apps -> AppsScreen(vm)
                        Route.Storage -> StorageScreen(vm)
                        Route.DateLanguage -> DateLanguageScreen(vm)
                        Route.Accessibility -> AccessibilityScreen(vm)
                        Route.Developer -> DeveloperScreen(vm)
                        Route.DeviceInfo -> DeviceInfoScreen(vm)
                        Route.LauncherSettings -> LauncherSettingsScreen(vm)
                        Route.History -> HistoryScreen(vm)
                        Route.Keyboard -> KeyboardScreen(vm)
                        Route.HomeLayout -> com.example.m3etvlauncher.ui.settings.HomeLayoutScreen(vm)
                        Route.Usage -> com.example.m3etvlauncher.ui.settings.UsageScreen(vm)
                        Route.ShizukuDiag -> com.example.m3etvlauncher.ui.settings.ShizukuDiagScreen(vm)
                        is Route.Folder -> com.example.m3etvlauncher.ui.settings.FolderScreen(vm, r.id)
                        Route.Buttons -> com.example.m3etvlauncher.ui.settings.ButtonsScreen(vm)
                        Route.QrBackup -> com.example.m3etvlauncher.ui.settings.QrBackupScreen(vm)
                        Route.Guide -> com.example.m3etvlauncher.ui.screens.GuideScreen(vm)
                        Route.Automation -> com.example.m3etvlauncher.ui.settings.AutomationScreen(vm)
                        is Route.RuleEdit -> com.example.m3etvlauncher.ui.settings.RuleEditScreen(vm, r.id)
                        Route.UserWords -> com.example.m3etvlauncher.ui.settings.UserWordsScreen(vm)
                        Route.Remote -> com.example.m3etvlauncher.ui.settings.RemoteScreen(vm)
                        Route.SettingsSearch -> com.example.m3etvlauncher.ui.settings.SettingsSearchScreen(vm)
                    }
                    } } },
                )
                if (!com.example.m3etvlauncher.core.remote.OnScreen.overlay) com.example.m3etvlauncher.ui.components.NoteBubble(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopEnd))
                com.example.m3etvlauncher.ui.components.SentPicture()
                }
              }
              }
            }
        }
    }

    private var longFired: String? = null

    /** Color / number remote buttons, while Home is showing. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.example.m3etvlauncher.ui.components.HeldKeys.isCenter(event.keyCode))
            com.example.m3etvlauncher.ui.components.HeldKeys.centerHeld = event.action == android.view.KeyEvent.ACTION_DOWN
        // Long press of a color / number button runs its "long" binding (e.g. RED_long) instead of the short one.
        if (vm.stack.lastOrNull() == Route.Home) com.example.m3etvlauncher.core.Keys.name(event.keyCode)?.let { k ->
            val long = vm.ui.value.prefs.keyBindings["${k}_long"]
            if (long != null && long.action != com.example.m3etvlauncher.data.KeyAction.None) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 1) { longFired = k; vm.runKeyAction(long); return true }
                if (event.action == android.view.KeyEvent.ACTION_UP && longFired == k) { longFired = null; return true }
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount > 1) return true
            }
        }
        if (event.action == android.view.KeyEvent.ACTION_UP && vm.stack.lastOrNull() == Route.Home) {
            val key = com.example.m3etvlauncher.core.Keys.name(event.keyCode)
            if (key != null) {
                val p = vm.ui.value.prefs
                val b = p.keyBindings[key]
                if (b != null && vm.runKeyAction(b)) return true
                val n = key.toIntOrNull()
                if (n != null && p.numberKeysOpenFavorites) {
                    vm.ui.value.favorites.getOrNull(n - 1)?.let { vm.launch(it.packageName); return true }
                }
            }
        }
        if (event.action == android.view.KeyEvent.ACTION_DOWN && vm.stack.lastOrNull() == Route.Home &&
            com.example.m3etvlauncher.core.Keys.name(event.keyCode) != null) {
            val p = vm.ui.value.prefs
            val key = com.example.m3etvlauncher.core.Keys.name(event.keyCode)!!
            val bound = p.keyBindings[key]?.action?.let { it != com.example.m3etvlauncher.data.KeyAction.None } == true
            if (bound || (key.toIntOrNull() != null && p.numberKeysOpenFavorites)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed++
        openFrom(intent)
        if (intent.action == Intent.ACTION_SEARCH || intent.action == Intent.ACTION_ASSIST) vm.go(Route.Search)
    }

    /** Screens our own tile and reminders open. */
    private fun openFrom(i: Intent?) { if (i?.getStringExtra(EXTRA_OPEN) == "remote") vm.go(Route.Remote) else if (i?.getStringExtra(EXTRA_OPEN) == "guide") vm.go(Route.Guide) }

    companion object { const val EXTRA_OPEN = "open" }

    override fun onResume() {
        super.onResume()
        com.example.m3etvlauncher.ui.components.LaunchAnim.root = window.decorView
        com.example.m3etvlauncher.ui.components.LaunchAnim.onReturn()
        ShizukuManager.refresh()
        vm.refreshHomes()
        vm.refreshTvContent()
        if (vm.stack.lastOrNull() == Route.Home) vm.homeFocusTick.intValue++
        com.example.m3etvlauncher.core.App.instance.let { app ->
            app.scope.launch {
                com.example.m3etvlauncher.core.StockLauncher.restoreDisabled(app)
                com.example.m3etvlauncher.core.Privileges.keepServices(app, app.prefs.current())
            }
        }
    }
}
