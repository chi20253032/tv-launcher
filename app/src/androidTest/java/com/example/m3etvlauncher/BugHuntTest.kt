package com.example.m3etvlauncher

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performSemanticsAction
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.AppFolder
import com.example.m3etvlauncher.data.CardSize
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.Profile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/**
 * Tests that go looking for bugs instead of confirming known fixes.
 * Each test explores many screens and collects every problem it sees, then fails with the full list.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class BugHuntTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val vm get() = rule.activity.vm
    private val shotDir: File by lazy { File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() } }
    private val found = mutableListOf<String>()

    private val routes = listOf(
        Route.Settings, Route.LauncherSettings, Route.QuickSettings, Route.Profiles, Route.PowerMenu,
        Route.Notifications, Route.Inputs, Route.Network, Route.Bluetooth, Route.Display, Route.Sound, Route.Apps, Route.Storage,
        Route.DateLanguage, Route.Accessibility, Route.Developer, Route.DeviceInfo, Route.Keyboard, Route.HomeLayout,
        Route.Usage, Route.ShizukuDiag, Route.Watchlist, Route.AllApps, Route.Recents, Route.History, Route.Buttons,
        Route.QrBackup, Route.Search,
    )

    /** Screens where OK could cut the test off (ADB, Wi-Fi, power, time, uninstall, replacing launchers). */
    private fun dangerous(r: Route) = r is Route.AppInfo || r in setOf(Route.Developer, Route.Network, Route.QuickSettings, Route.PowerMenu,
        Route.DateLanguage, Route.LauncherSettings, Route.Bluetooth, Route.Keyboard, Route.Profiles, Route.Storage, Route.History)

    private fun sh(cmd: String): String {
        val pfd = instr.uiAutomation.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
    }

    private fun screen(name: String) {
        instr.uiAutomation.takeScreenshot()?.let { bmp ->
            val w = 960; val h = bmp.height * w / bmp.width
            File(shotDir, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(bmp, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
    }

    private fun settle(ms: Long = 800) {
        runCatching { rule.waitForIdle() }
        repeat((ms / 100).toInt().coerceAtLeast(1)) { rule.mainClock.advanceTimeBy(100); Thread.sleep(100) }
        runCatching { rule.waitForIdle() }
    }

    private fun resumed(): String = sh("dumpsys activity activities").lines()
        .firstOrNull { "mResumedActivity" in it || "topResumedActivity" in it }.orEmpty()
    private fun inLauncher() = resumed().contains("com.example.m3etvlauncher/")
    private fun focused(): Boolean = runCatching { rule.onNode(isFocused(), useUnmergedTree = true).assertExists() }.isSuccess

    private fun focusedTop(): Float? = runCatching { rule.onNode(isFocused(), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow.top }.getOrNull()

    private fun backToLauncher() {
        if (!inLauncher()) { sh("input keyevent KEYCODE_HOME"); Thread.sleep(1500) }
        sh("am start -W -n ${ctx.packageName}/.MainActivity"); settle(1000)
    }

    private fun home() {
        backToLauncher()
        instr.setInTouchMode(false)
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(1500)
    }

    private val dev by lazy {
        InputDevice.getDeviceIds().toList().mapNotNull { d -> InputDevice.getDevice(d) }
            .firstOrNull { !it.isVirtual && it.supportsSource(InputDevice.SOURCE_DPAD) }?.id ?: 0
    }

    private fun key(code: Int, wait: Long = 250) {
        val t = SystemClock.uptimeMillis()
        for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
            instr.uiAutomation.injectInputEvent(KeyEvent(t, SystemClock.uptimeMillis(), a, code, 0, 0, dev, 0, 0, InputDevice.SOURCE_DPAD), true)
        settle(wait)
    }

    private fun longPress() {
        val t = SystemClock.uptimeMillis()
        fun send(a: Int, r: Int, f: Int = 0) = instr.uiAutomation.injectInputEvent(
            KeyEvent(t, SystemClock.uptimeMillis(), a, KeyEvent.KEYCODE_DPAD_CENTER, r, 0, dev, 0, f, InputDevice.SOURCE_DPAD), true)
        send(KeyEvent.ACTION_DOWN, 0)
        for (r in 1..18) { Thread.sleep(50); send(KeyEvent.ACTION_DOWN, r, if (r == 1) KeyEvent.FLAG_LONG_PRESS else 0) }
        settle(700)   // the test clock must pass Compose's long-press timeout (sleep alone does not advance it)
        send(KeyEvent.ACTION_UP, 0)
        settle(1200)
    }

    private fun report(test: String) {
        val text = found.distinct()
        Log.i("BugHunt", "$test: ${text.size} problems\n" + text.joinToString("\n"))
        File(shotDir, "bughunt_$test.txt").writeText(text.joinToString("\n"))
        assertTrue("$test found ${text.size} problems:\n" + text.joinToString("\n"), text.isEmpty())
    }

    @Before fun setUp() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true) } }
        sh("logcat -b crash -c")
    }

    @After fun tearDown() {
        val crash = sh("logcat -d -b crash")
        if ("Process: ${ctx.packageName}" in crash) Log.e("BugHunt", "crash log:\n$crash")
        sh("settings put system font_scale 1.0")
    }

    /** Random remote input on every screen; any lost focus, crash or unexpected exit is recorded. */
    @Test fun randomRemoteWalkOnEveryScreen() {
        val rnd = Random(20261213)
        val keys = listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        // CI splits the walk over several emulators: -e walkParts N -e walkPart i.
        val args = InstrumentationRegistry.getArguments()
        val parts = args.getString("walkParts")?.toIntOrNull() ?: 1
        val part = args.getString("walkPart")?.toIntOrNull() ?: 0
        for (r in (listOf<Route>(Route.Home) + routes).filterIndexed { i, _ -> i % parts == part }) {
            home()
            if (r != Route.Home) rule.runOnUiThread { vm.go(r) }
            settle(1500)
            if (!focused()) found += "$r: no focus when opened"
            if (r == Route.Home) {
                val top = focusedTop()
                if (top != null && top < ctx.resources.displayMetrics.heightPixels * 0.18f) { found += "Home: first focus is on the top bar (y=$top), not on the first card"; screen("bh_home_first_focus") }
            }
            for (i in 0 until 40) {
                // Mostly moves, sometimes OK (opens things), sometimes Back.
                var k = when (rnd.nextInt(10)) { 0 -> KeyEvent.KEYCODE_DPAD_CENTER; 1 -> KeyEvent.KEYCODE_BACK; else -> keys[rnd.nextInt(4)] }
                if (k == KeyEvent.KEYCODE_DPAD_CENTER && (dangerous(vm.stack.last()) || !rule.activity.hasWindowFocus())) k = keys[rnd.nextInt(4)]
                key(k)
                if (!inLauncher()) { backToLauncher(); continue }   // OK launched an app or system screen: fine
                if (vm.stack.isEmpty()) { found += "$r: navigation stack empty after key #$i"; break }
                if (!rule.activity.hasWindowFocus()) continue      // a dialog has focus
                if (!focused()) {
                    settle(800)
                    if (!focused()) { found += "$r: focus lost after key #$i (${KeyEvent.keyCodeToString(k)}) on ${vm.stack.last()}"; screen("bh_focus_${r.javaClass.simpleName}_$i"); break }
                }
            }
        }
        report("randomRemoteWalk")
    }

    /** Long-pressing OK on an app (which opens its menu) must never press anything when released. */
    @Test fun longPressNeverClicksOnRelease() {
        for (r in listOf<Route>(Route.Home, Route.AllApps)) {
            home()
            if (r != Route.Home) { rule.runOnUiThread { vm.go(r) }; settle(1500) }
            // Focus the first app icon directly; the test is about apps, not other rows.
            val icon = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("icon") { n ->
                n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("icon_") == true })
            if (icon.fetchSemanticsNodes().isEmpty()) { found += "$r: no app icon"; continue }
            icon[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
            settle(1500)
            val before = vm.stack.toList()
            longPress()
            if (!inLauncher()) { found += "$r: long press + release launched something: ${resumed()}"; backToLauncher(); continue }
            if (vm.stack.toList() != before) found += "$r: long press + release navigated $before -> ${vm.stack.toList()}"
            val menuOpen = rule.onAllNodes(androidx.compose.ui.test.hasText("開く")).fetchSemanticsNodes().isNotEmpty()
            if (!menuOpen) found += "$r: long press on an app did not leave its menu open"
            screen("bh_long_${r.javaClass.simpleName}")
            key(KeyEvent.KEYCODE_BACK, 600)
        }
        report("longPress")
    }

    /** Recreating the activity (config change) on every screen keeps it working. */
    @Test fun recreateOnEveryScreen() {
        for (r in listOf<Route>(Route.Home) + routes) {
            home()
            if (r != Route.Home) rule.runOnUiThread { vm.go(r) }
            settle(1000)
            runCatching { rule.activityRule.scenario.recreate() }.onFailure { found += "$r: recreate threw ${it.message}" }
            runCatching { rule.waitUntil(10_000) { rule.activity.hasWindowFocus() } }
            instr.setInTouchMode(false)
            settle(1500)
            if (vm.stack.last() != r) found += "$r: after recreate the screen became ${vm.stack.last()}"
            if (!focused()) { key(KeyEvent.KEYCODE_DPAD_DOWN); if (!focused()) found += "$r: no focus after recreate" }
        }
        report("recreate")
    }

    /** Extreme data: missing apps, empty folders, long names, big text and cards. */
    @Test fun extremeDataDoesNotBreakScreens() {
        val saved = runBlocking { App.instance.prefs.current() }
        try {
            val long = "とても長い名前".repeat(12)
            runBlocking {
                App.instance.prefs.update {
                    it.copy(
                        cardSize = CardSize.Large, weatherCity = long, searchHistory = (1..50).map { n -> "検索 $n $long" },
                        profiles = listOf(Profile(id = "default", name = long,
                            favorites = (1..200).map { n -> "com.missing.app$n" } + vm.ui.value.all.take(3).map { a -> a.packageName },
                            folders = listOf(AppFolder(name = long, apps = (1..30).map { n -> "com.missing.f$n" }), AppFolder(name = "空", apps = emptyList())),
                            appOrder = (1..300).map { n -> "com.order$n" })),
                        currentProfileId = "default",
                    )
                }
            }
            sh("settings put system font_scale 1.3")
            Thread.sleep(1000)
            rule.activityRule.scenario.recreate()
            rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
            for (r in listOf<Route>(Route.Home) + routes) {
                home()
                if (r != Route.Home) rule.runOnUiThread { vm.go(r) }
                settle(1500)
                if (!inLauncher()) { found += "$r: left the launcher with extreme data"; backToLauncher(); continue }
                if (r == Route.Home) {
                    screen("bh_extreme_home")
                    val width = ctx.resources.displayMetrics.widthPixels
                    for (label in listOf("設定", "電源")) {
                        val b = runCatching { rule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInWindow }.getOrNull()
                        if (b == null || b.right > width || b.width < 20f) found += "Home: $label button not visible with extreme data ($b)"
                    }
                }
                if (!focused()) { key(KeyEvent.KEYCODE_DPAD_DOWN); if (!focused()) found += "$r: no focus with extreme data" }
            }
        } finally {
            runBlocking { App.instance.prefs.update { saved } }
        }
        report("extremeData")
    }

    /** Very fast key presses on Home and a settings list. */
    @Test fun rapidKeysKeepFocus() {
        val keys = listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT)
        for (r in listOf<Route>(Route.Home, Route.Settings, Route.AllApps)) {
            home()
            if (r != Route.Home) rule.runOnUiThread { vm.go(r) }
            settle(1200)
            for (i in 0 until 200) {
                val t = SystemClock.uptimeMillis()
                val k = keys[(i / 7) % 4]
                for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                    instr.uiAutomation.injectInputEvent(KeyEvent(t, t, a, k, 0, 0, dev, 0, 0, InputDevice.SOURCE_DPAD), false)
                Thread.sleep(10)
            }
            settle(2000)
            if (!inLauncher()) { found += "$r: left launcher during rapid keys"; backToLauncher(); continue }
            if (!focused()) found += "$r: focus lost after 200 rapid keys"
            if (vm.stack.last() != r) found += "$r: rapid keys changed the screen to ${vm.stack.last()}"
        }
        report("rapidKeys")
    }

    /** Going back and forth between screens must not keep growing memory. */
    @Test fun navigationDoesNotLeakMemory() {
        fun pssKb(): Int {
            Runtime.getRuntime().gc(); Thread.sleep(500)
            return Regex("TOTAL PSS:\\s+(\\d+)").find(sh("dumpsys meminfo ${ctx.packageName}"))?.groupValues?.get(1)?.toInt()
                ?: Regex("TOTAL\\s+(\\d+)").find(sh("dumpsys meminfo ${ctx.packageName}"))?.groupValues?.get(1)?.toInt() ?: 0
        }
        home()
        repeat(10) { i -> rule.runOnUiThread { vm.go(routes[i % routes.size]) }; settle(300); rule.runOnUiThread { vm.home() }; settle(300) }
        val start = pssKb()
        repeat(100) { i -> rule.runOnUiThread { vm.go(routes[i % routes.size]) }; settle(300); rule.runOnUiThread { vm.home() }; settle(300) }
        val end = pssKb()
        Log.i("BugHunt", "memory: start=${start}KB end=${end}KB")
        File(shotDir, "bughunt_memory.txt").writeText("start=$start end=$end")
        if (start > 0 && end - start > 40_000) found += "memory grew ${(end - start) / 1024}MB over 100 screen visits ($start -> $end KB)"
        report("memory")
    }

    /** A kids profile can only reach the allowed screens, whatever it tries. */
    @Test fun kidsProfileCannotReachLockedScreens() {
        val saved = runBlocking { App.instance.prefs.current() }
        try {
            runBlocking {
                App.instance.prefs.update {
                    it.copy(profiles = it.profiles + Profile(id = "kid", name = "こども", kids = true, allowed = setOf(vm.ui.value.all.first().packageName)), currentProfileId = "kid")
                }
            }
            val allowed = setOf(Route.Home, Route.Search, Route.Profiles, Route.PowerMenu, Route.AllApps)
            for (r in routes) {
                home()
                rule.runOnUiThread { vm.go(r) }
                settle(1200)
                val now = vm.stack.last()
                if (r !in allowed && now == r) found += "kids profile reached $r"
            }
            // Remote buttons must not open locked screens either.
            runBlocking { App.instance.prefs.update { it.copy(keyBindings = mapOf("RED" to com.example.m3etvlauncher.data.KeyBinding(com.example.m3etvlauncher.data.KeyAction.Settings))) } }
            home(); key(KeyEvent.KEYCODE_PROG_RED, 800)
            if (vm.stack.last() == Route.Settings) found += "kids profile opened Settings with a color button"
            // The app menu in kids mode must not offer system actions.
            home()
            longPress()
            if (!inLauncher()) { found += "kids: long press + release launched ${resumed()}"; backToLauncher() }
            for (bad in listOf("強制停止", "アンインストール", "凍結（無効化）", "非表示", "フォルダに追加…"))
                if (rule.onAllNodes(androidx.compose.ui.test.hasText(bad)).fetchSemanticsNodes().isNotEmpty()) found += "kids app menu offers \"$bad\""
            key(KeyEvent.KEYCODE_BACK, 500)
        } finally {
            runBlocking { App.instance.prefs.update { saved } }
        }
        report("kids")
    }

    /** Every dialog closes with Back and focus returns to the screen. */
    @Test fun dialogsCloseWithBackAndKeepFocus() {
        for (r in listOf<Route>(Route.Display, Route.Buttons, Route.Sound, Route.HomeLayout, Route.Settings)) {
            home()
            rule.runOnUiThread { vm.go(r) }
            settle(1500)
            // Walk down the list and press OK on each of the first rows; whatever opens must close with Back.
            for (row in 0 until 8) {
                if (!inLauncher()) { backToLauncher(); rule.runOnUiThread { vm.replace(Route.Home); vm.go(r) }; settle(1000) }
                key(KeyEvent.KEYCODE_DPAD_CENTER, 900)
                if (!inLauncher()) { backToLauncher(); rule.runOnUiThread { vm.replace(Route.Home); vm.go(r) }; settle(1000); repeat(row + 1) { key(KeyEvent.KEYCODE_DPAD_DOWN) }; continue }
                val dialog = !rule.activity.hasWindowFocus()
                if (dialog) {
                    key(KeyEvent.KEYCODE_BACK, 900)
                    if (!rule.activity.hasWindowFocus()) key(KeyEvent.KEYCODE_BACK, 900)   // first Back may only hide the keyboard
                    if (!rule.activity.hasWindowFocus()) { found += "$r row $row: dialog did not close with Back"; screen("bh_dialog_${r.javaClass.simpleName}_$row"); key(KeyEvent.KEYCODE_BACK, 600) }
                    else if (!focused()) found += "$r row $row: focus lost after closing a dialog"
                } else if (vm.stack.last() != r) {
                    key(KeyEvent.KEYCODE_BACK, 900)
                    if (vm.stack.last() != r) key(KeyEvent.KEYCODE_BACK, 900)   // a search screen's first Back only hides the keyboard
                    if (vm.stack.last() != r) found += "$r row $row: Back from ${vm.stack.last()} did not return"
                    else if (!focused()) found += "$r row $row: focus lost after coming back"
                }
                // Toggled settings stay as they were for the next run: undo via history is out of scope here.
                key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }
        report("dialogs")
    }
}
