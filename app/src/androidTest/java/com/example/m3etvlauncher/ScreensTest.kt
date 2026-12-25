package com.example.m3etvlauncher

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Smoke test on an Android TV emulator: opens every screen, checks it renders
 * without crashing and that D-pad focus lands somewhere, and saves a screenshot.
 * (Shizuku is not running on the emulator, so privileged features show their "not ready" state.)
 *
 * Uses the v2 Compose test APIs (StandardTestDispatcher): coroutines are queued, so every
 * check waits with waitUntil/waitForIdle instead of assuming immediate execution.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** When a test hangs, also between tests, says where: the main and test threads' stacks go to the log after 90 quiet seconds. */
    @get:Rule val hang = org.junit.rules.TestRule { base, d -> object : org.junit.runners.model.Statement() {
        override fun evaluate() {
            Watch.on("start ${d.methodName}")
            try { base.evaluate() } finally { Watch.on("end ${d.methodName}") }
        }
    } }

    private object Watch {
        @Volatile private var at = 0L
        @Volatile private var test: Thread? = null
        fun on(what: String) {
            Log.i("ScreensTest", what); at = System.nanoTime()
            if (test == null) kotlin.concurrent.thread(isDaemon = true) { while (true) {
                Thread.sleep(15_000)
                val quiet = (System.nanoTime() - at) / 1_000_000_000
                if (quiet in 90..200) for (t in listOf(android.os.Looper.getMainLooper().thread, test)) if (t != null)
                    Log.e("ScreensTest", "HANG ${quiet}s ${t.name} ${t.state}\n" + t.stackTrace.take(45).joinToString("\n"))
            } }
            test = Thread.currentThread()
        }
    }

    private val shotDir: File by lazy {
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
    }

    private fun shot(name: String) {
        runCatching {
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            val w = 960; val h = bmp.height * w / bmp.width
            File(shotDir, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(bmp, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }.onFailure { Log.e("ScreensTest", "screenshot $name failed", it) }
    }

    /**
     * v2 rules run effects on a StandardTestDispatcher: delay() inside LaunchedEffect only moves
     * when the test clock does, so advance the clock in step with real time.
     */
    private fun settle(ms: Long = 1200) {
        rule.waitForIdle()
        repeat((ms / 100).toInt().coerceAtLeast(1)) { rule.mainClock.advanceTimeBy(100); Thread.sleep(100) }
        rule.waitForIdle()
    }

    /** A TV is never in touch mode; injected clicks would otherwise put the window into it. */
    private fun dpadMode() {
        val i = InstrumentationRegistry.getInstrumentation()
        i.setInTouchMode(false)
        // Before Android 13 the switch only reaches open windows with the next key: send a harmless one,
        // as a remote's first key press would.
        if (android.os.Build.VERSION.SDK_INT < 33) i.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_A)
    }

    private fun focusedNow(): Boolean = runCatching { rule.onNode(isFocused(), useUnmergedTree = true).assertExists() }.isSuccess

    /** Waits (advancing the Compose clock) until something has focus. */
    private fun hasFocus(timeoutMs: Long = 5_000): Boolean = dpadMode().let {
        runCatching {
            rule.waitUntil(timeoutMs) { focusedNow() || run { rule.mainClock.advanceTimeBy(100); false } }
        }.isSuccess
    }

    /** The permission results must not hide the next step ("replace the launcher") or its buttons. */
    @Test fun onboardingPermissionResultDoesNotHideLauncherStep() {
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = false) } }
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        dpadMode()
        rule.runOnUiThread { rule.activity.vm.replace(Route.Onboarding) }
        settle()
        rule.onNodeWithText("はじめる").performClick(); settle()
        rule.onNodeWithText("スキップ").performClick(); settle()      // Shizuku
        rule.onNodeWithText("スキップ").performClick(); settle()      // restore
        rule.onNodeWithText("付与する").performClick(); settle(3000)
        shot("04_onboarding_permissions_result")
        rule.onNodeWithText("次へ").performClick(); settle()
        shot("05_onboarding_launcher_step")
        rule.onNodeWithText("標準ランチャーを置き換え").assertIsDisplayed()
        rule.onNodeWithText("置き換える").assertIsDisplayed()
        rule.onNodeWithText("スキップ").assertIsDisplayed()
        assertTrue("permission log leaked into the launcher step",
            rule.onAllNodesWithText("件の権限を付与しました", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun onboardingFlowReachesHome() {
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = false) } }
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        rule.runOnUiThread { rule.activity.vm.replace(Route.Onboarding) }
        settle()
        shot("00_onboarding_welcome")
        rule.onNodeWithText("はじめる").performClick(); settle(); shot("01_onboarding_shizuku")
        repeat(6) {
            if (rule.onAllNodesWithText("スキップ").fetchSemanticsNodes().isNotEmpty()) { rule.onNodeWithText("スキップ").performClick(); settle() }
        }
        shot("02_onboarding_done")
        rule.onNodeWithText("ホームへ").performClick(); dpadMode(); rule.runOnUiThread { rule.activity.vm.replace(Route.Home) }; settle(2500)
        shot("03_home")
        assertTrue("home should have a focused element", hasFocus())
    }

    @Test fun everyScreenRendersWithFocus() {
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true) } }
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        val routes = listOf(
            "home" to Route.Home, "search" to Route.Search, "watchlist" to Route.Watchlist,
            "notifications" to Route.Notifications, "quick_settings" to Route.QuickSettings, "inputs" to Route.Inputs,
            "recents" to Route.Recents, "all_apps" to Route.AllApps, "app_info" to Route.AppInfo(pkg),
            "profiles" to Route.Profiles, "power" to Route.PowerMenu, "settings" to Route.Settings,
            "network" to Route.Network, "bluetooth" to Route.Bluetooth, "display" to Route.Display, "sound" to Route.Sound,
            "apps" to Route.Apps, "storage" to Route.Storage, "date_language" to Route.DateLanguage,
            "accessibility" to Route.Accessibility, "developer" to Route.Developer, "device_info" to Route.DeviceInfo,
            "launcher_settings" to Route.LauncherSettings, "history" to Route.History, "keyboard" to Route.Keyboard,
            "home_layout" to Route.HomeLayout, "usage" to Route.Usage,
        )
        val noFocus = mutableListOf<String>()
        routes.forEachIndexed { i, (name, route) ->
            dpadMode()
            rule.runOnUiThread { rule.activity.vm.replace(Route.Home); if (route != Route.Home) rule.activity.vm.go(route) }
            settle(if (route == Route.Home) 2500 else 1500)
            if (!hasFocus()) {
                noFocus += name
                Log.i("ScreensTest", "$name: no focus, stack=${rule.activity.vm.stack.toList()} focusedApp=${rule.activity.vm.focusedApp.value?.packageName}")
                try { rule.onRoot(useUnmergedTree = true).printToLog("ScreensTest") } catch (e: Throwable) { Log.w("ScreensTest", "tree dump failed", e) }
            }
            shot("%02d_%s".format(10 + i, name))
            // D-pad down must not crash and should keep focus
            try { rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) } } catch (e: Throwable) { Log.w("ScreensTest", "$name: key input failed", e) }
            settle(300)
        }
        Log.i("ScreensTest", "screens without initial focus: $noFocus")
        assertTrue("screens without initial focus: $noFocus", noFocus.isEmpty())
    }

    private fun sh(cmd: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText().also {
            Log.i("ScreensTest", "$ $cmd\n$it")
        }
    }

    private fun fieldText(): String = rule.onNode(hasSetTextAction()).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    /** The M3E keyboard must be listed by the system, selectable, shown for a text field and type. */
    @Test fun keyboardIsRecognizedAndTypes() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        val pkg = rule.activity.packageName
        val id = "$pkg/.service.LauncherIme"
        val all = sh("ime list -a -s")
        assertTrue("IME not registered with the system: $all", all.lines().any { it.trim() == id })
        // The id the app passes to `ime enable` via Shizuku must be exactly the listed one.
        val appId = com.example.m3etvlauncher.core.Privileges.imeId(rule.activity)
        assertTrue("app uses '$appId' but system lists: $all", all.lines().any { it.trim() == appId })
        val oldId = "$pkg/$pkg.service.LauncherIme"
        Log.i("ScreensTest", "fully-qualified id accepted? " + sh("ime enable $oldId"))
        sh("ime enable $id"); sh("ime set $id")
        assertTrue("IME not selected", sh("settings get secure default_input_method").trim() == id)

        dpadMode()
        rule.runOnUiThread { rule.activity.vm.replace(Route.Home); rule.activity.vm.go(Route.Search) }
        settle(1500)
        rule.onNode(hasSetTextAction()).performClick()
        settle(2000)
        rule.runOnUiThread {
            val v = rule.activity.currentFocus
            v?.context?.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showSoftInput(v, 0)
        }
        settle(2000)
        val shown = sh("dumpsys input_method").lines().filter { "mInputShown" in it || "mCurMethodId" in it || "mIsInputViewShown" in it }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bmp ->
            val w = 960; val h = bmp.height * w / bmp.width
            File(shotDir, "40_keyboard_shown.jpg").outputStream().use { Bitmap.createScaledBitmap(bmp, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
        assertTrue("keyboard not shown: $shown", shown.any { it.contains("mInputShown=true") })

        // Cursor starts on "q"; right -> "w", center types it.
        sh("input keyevent KEYCODE_DPAD_RIGHT"); settle(300)
        sh("input keyevent KEYCODE_DPAD_CENTER"); settle(800)
        rule.waitUntil(5_000) { fieldText().isNotEmpty() || run { rule.mainClock.advanceTimeBy(100); false } }
        Log.i("ScreensTest", "typed: '${fieldText()}'")
        assertTrue("typed text was '${fieldText()}'", fieldText() == "w")
    }
}
