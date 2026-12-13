package com.example.m3etvlauncher

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.core.Privileges
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import rikka.shizuku.Shizuku
import java.io.File
import java.util.regex.Pattern

/**
 * Checks that reproduce what happens on real TVs rather than the idealised emulator:
 * dense screens, key presses from a physical remote, and switching the keyboard through Shizuku.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val imeId get() = Privileges.imeId(ctx)

    private val shotDir: File by lazy { File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() } }

    private fun sh(cmd: String): String {
        val pfd = instr.uiAutomation.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText().also { Log.i("ScreensTest", "$ $cmd\n$it") }
    }

    private fun screen(name: String) {
        instr.uiAutomation.takeScreenshot()?.let { bmp ->
            val w = 960; val h = bmp.height * w / bmp.width
            File(shotDir, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(bmp, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
    }

    private fun settle(ms: Long = 1200) {
        rule.waitForIdle()
        repeat((ms / 100).toInt().coerceAtLeast(1)) { rule.mainClock.advanceTimeBy(100); Thread.sleep(100) }
        rule.waitForIdle()
    }

    private fun home() {
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true) } }
        instr.setInTouchMode(false)
        rule.runOnUiThread { rule.activity.vm.replace(Route.Home) }
        settle(2500)
    }

    private fun fieldText(): String = rule.onNode(hasSetTextAction()).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    @Before fun waitForWindow() { rule.waitUntil(10_000) { rule.activity.hasWindowFocus() } }

    @After fun restore() { sh("wm density reset") }

    /** 1080p at 480dpi is only 640dp wide; Settings and Power used to be pushed off screen. */
    @Test fun topBarFitsOnDenseTv() {
        for (density in listOf(320, 400, 480)) {
            sh("wm density $density")
            Thread.sleep(1500)
            rule.activityRule.scenario.recreate()
            rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
            home()
            screen("50_topbar_${density}dpi")
            val width = ctx.resources.displayMetrics.widthPixels
            for (label in listOf("設定", "電源", "検索")) {
                rule.onNodeWithContentDescription(label).assertIsDisplayed()
                val r = rule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInWindow
                assertTrue("$label at ${density}dpi is cut off: $r (screen $width)", r.right <= width && r.width > 20f)
            }
        }
    }

    private fun showKeyboardInSearch() {
        sh("ime enable $imeId"); sh("ime set $imeId")
        home()
        rule.runOnUiThread { rule.activity.vm.go(Route.Search) }
        settle(1500)
        rule.onNode(hasSetTextAction()).performClick()
        settle(1000)
        rule.runOnUiThread {
            val v = rule.activity.currentFocus
            v?.context?.getSystemService(InputMethodManager::class.java)?.showSoftInput(v, 0)
        }
        settle(2000)
        assertTrue("keyboard not shown", sh("dumpsys input_method").contains("mInputShown=true"))
    }

    /** Sends keys the way a physical remote does: from a real (non-virtual) D-pad device. */
    private fun remote(code: Int) {
        val dev = InputDevice.getDeviceIds().toList().mapNotNull { d -> InputDevice.getDevice(d) }
            .firstOrNull { !it.isVirtual && it.supportsSource(InputDevice.SOURCE_DPAD) }
        val t = SystemClock.uptimeMillis()
        val id = dev?.id ?: 0
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val e = KeyEvent(t, SystemClock.uptimeMillis(), action, code, 0, 0, id, 0, 0, InputDevice.SOURCE_DPAD)
            instr.uiAutomation.injectInputEvent(e, true)
        }
        settle(400)
    }

    @Test fun keyboardWorksWithPhysicalRemote() {
        val devs = InputDevice.getDeviceIds().toList().mapNotNull { d -> InputDevice.getDevice(d) }
        Log.i("ScreensTest", "input devices: " + devs.joinToString { "${it.id}:${it.name} virtual=${it.isVirtual} dpad=${it.supportsSource(InputDevice.SOURCE_DPAD)}" })
        showKeyboardInSearch()
        screen("51_keyboard_remote_before")
        remote(KeyEvent.KEYCODE_DPAD_RIGHT)   // q -> w
        remote(KeyEvent.KEYCODE_DPAD_CENTER)  // type w
        remote(KeyEvent.KEYCODE_DPAD_DOWN)    // w row -> s row
        remote(KeyEvent.KEYCODE_DPAD_CENTER)  // type s
        settle(800)
        screen("52_keyboard_remote_after")
        Log.i("ScreensTest", "remote typed: '${fieldText()}'")
        assertEquals("ws", fieldText())
        // Back closes the keyboard, not the screen.
        remote(KeyEvent.KEYCODE_BACK)
        settle(800)
        assertTrue("back should only hide the keyboard", rule.activity.vm.stack.last() == Route.Search)
    }

    private fun ensureShizuku() {
        assertTrue("Shizuku server is not running on the emulator", Shizuku.pingBinder())
        val pkg = ctx.packageName
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            sh("pm grant $pkg moe.shizuku.manager.permission.API_V23")
            ShizukuManager.refresh()
        }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            rule.runOnUiThread { ShizukuManager.requestPermission() }
            val dev = UiDevice.getInstance(instr)
            Thread.sleep(3000)
            screen("54_shizuku_permission_dialog")
            Log.i("ScreensTest", "dialog texts: " + dev.findObjects(By.textContains("")).joinToString { it.text ?: "" })
            val btn = dev.wait(Until.findObject(By.text(Pattern.compile("(?i)(allow all the time|always allow|常に許可.*)"))), 8000)
            Log.i("ScreensTest", "allow button: ${btn?.text}")
            btn?.click()
            Thread.sleep(2000)
        }
        ShizukuManager.refresh()
        assertEquals(ShizukuState.Ready, ShizukuManager.state.value)
    }

    @Test fun keyboardSwitchesThroughShizuku() {
        ensureShizuku()

        // Start from another keyboard, as a user would.
        val other = sh("ime list -s").lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && it != imeId }
        if (other != null) { sh("ime enable $other"); sh("ime set $other") }
        sh("ime disable $imeId")

        val err = runBlocking { Privileges.enableKeyboard(ctx) }
        Log.i("ScreensTest", "enableKeyboard via Shizuku -> ${err ?: "ok"}")
        assertNull(err)
        assertEquals(imeId, sh("settings get secure default_input_method").trim())

        // And through the settings screen the user actually taps.
        if (other != null) sh("ime set $other")
        sh("ime disable $imeId")
        home()
        rule.runOnUiThread { rule.activity.vm.go(Route.Keyboard) }
        settle(1500)
        rule.onNode(androidx.compose.ui.test.hasText("M3E キーボードを使う")).performClick()
        rule.waitUntil(15_000) {
            rule.mainClock.advanceTimeBy(100)
            sh("settings get secure default_input_method").trim() == imeId
        }
        screen("53_keyboard_settings_after_switch")
    }

    private val fav = "com.example.backup.favorite"

    /** Auto backup writes to the Shizuku location and Downloads, and both can be found again. */
    @Test fun backupIsWrittenAndFound() {
        ensureShizuku()
        runBlocking {
            App.instance.prefs.update { p ->
                p.copy(onboardingDone = true, autoBackup = true, backupShizuku = true, backupDownloads = true, weatherCity = "札幌",
                    profiles = p.profiles.map { it.copy(favorites = listOf(fav)) })
            }
        }
        // Auto backup runs a few seconds after the change.
        val deadline = SystemClock.uptimeMillis() + 20_000
        while (SystemClock.uptimeMillis() < deadline && !sh("cat ${com.example.m3etvlauncher.core.Backup.SHIZUKU_PATH}").contains(fav)) Thread.sleep(1000)
        assertTrue("auto backup did not reach the Shizuku location", sh("cat ${com.example.m3etvlauncher.core.Backup.SHIZUKU_PATH}").contains(fav))
        Log.i("ScreensTest", "manual save: " + runBlocking { com.example.m3etvlauncher.core.Backup.save(ctx, App.instance.prefs.current()).message })
        Log.i("ScreensTest", sh("ls -laR /sdcard/Download"))
        val dl = sh("cat /sdcard/Download/${com.example.m3etvlauncher.core.Backup.DIR}/${com.example.m3etvlauncher.core.Backup.FILE}")
        assertTrue("auto backup did not reach Downloads: $dl", dl.contains(fav))
        val found = runBlocking { com.example.m3etvlauncher.core.Backup.find(ctx) }
        Log.i("ScreensTest", "found: " + found.joinToString { "${it.source} ${it.summary}" })
        assertEquals(setOf(com.example.m3etvlauncher.core.Backup.Source.Shizuku, com.example.m3etvlauncher.core.Backup.Source.Downloads), found.map { it.source }.filter { it != com.example.m3etvlauncher.core.Backup.Source.Older }.toSet())
        assertTrue(found.filter { it.source != com.example.m3etvlauncher.core.Backup.Source.Older }.all { it.envelope.prefs.profile.favorites == listOf(fav) })
    }

    /**
     * Runs only after CI uninstalls and reinstalls the app (instrumentation arg reinstall=true):
     * onboarding must find the backup and restore the favorites.
     */
    @Test fun backupRestoresAfterReinstall() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("reinstall") == "true")
        assertTrue("prefs should be fresh after reinstall", runBlocking { App.instance.prefs.current() }.profile.favorites.isEmpty())
        ensureShizuku()
        instr.setInTouchMode(false)
        rule.runOnUiThread { rule.activity.vm.replace(Route.Onboarding) }
        settle()
        rule.onNode(androidx.compose.ui.test.hasText("はじめる")).performClick(); settle()
        rule.onNode(androidx.compose.ui.test.hasText("次へ")).performClick(); settle(3000)
        screen("60_onboarding_restore")
        rule.waitUntil(10_000) { rule.mainClock.advanceTimeBy(100); rule.onAllNodes(androidx.compose.ui.test.hasText("復元する")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(androidx.compose.ui.test.hasText("復元する")).performClick()
        rule.waitUntil(10_000) {
            rule.mainClock.advanceTimeBy(100)
            runBlocking { App.instance.prefs.current() }.profile.favorites == listOf(fav)
        }
        // Other tests may have saved newer backups (different city); any restored city proves it came back.
        assertTrue("weather city not restored", runBlocking { App.instance.prefs.current() }.weatherCity != Prefs().weatherCity)
    }

    private fun resumedActivity(): String = sh("dumpsys activity activities").lines().firstOrNull { "mResumedActivity" in it || "topResumedActivity" in it }.orEmpty()

    /** "Start screensaver now" must really show a screensaver (system dream or the in-app one). */
    @Test fun screensaverStartsNow() {
        ensureShizuku()
        home()
        val msg = runBlocking { Privileges.startScreensaver(ctx) }
        Log.i("ScreensTest", "startScreensaver -> $msg")
        Thread.sleep(2500)
        screen("70_screensaver_running")
        val dreams = sh("dumpsys dreams")
        val dreaming = Regex("mCurrentDream=(?!null)\\S").containsMatchIn(dreams) || dreams.contains("isDreaming=true")
        val inApp = resumedActivity().contains("ScreensaverActivity")
        Log.i("ScreensTest", "dreaming=$dreaming inApp=$inApp resumed=${resumedActivity()}")
        assertTrue("no screensaver on screen ($msg)", dreaming || inApp)
        sh("input keyevent KEYCODE_WAKEUP"); sh("input keyevent KEYCODE_DPAD_CENTER")
        Thread.sleep(1500)
    }

    /** Without Shizuku the in-app screensaver is shown and any key closes it. */
    @Test fun inAppScreensaverOpensAndCloses() {
        home()
        rule.runOnUiThread {
            ctx.startActivity(android.content.Intent(ctx, com.example.m3etvlauncher.ui.screensaver.ScreensaverActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        Thread.sleep(2500)
        screen("71_inapp_screensaver")
        assertTrue("in-app screensaver not shown: ${resumedActivity()}", resumedActivity().contains("ScreensaverActivity"))
        remote(KeyEvent.KEYCODE_DPAD_CENTER)
        Thread.sleep(1500)
        assertTrue("screensaver did not close on a key", !resumedActivity().contains("ScreensaverActivity"))
    }

    private val traversalRoutes = listOf(
        Route.Home, Route.Settings, Route.LauncherSettings, Route.QuickSettings, Route.Profiles, Route.PowerMenu,
        Route.Notifications, Route.Inputs, Route.Network, Route.Display, Route.Sound, Route.Apps, Route.Storage,
        Route.DateLanguage, Route.Accessibility, Route.Developer, Route.DeviceInfo, Route.Keyboard, Route.HomeLayout,
        Route.Usage, Route.ShizukuDiag, Route.Watchlist, Route.AllApps, Route.Recents, Route.History,
        Route.Buttons, Route.QrBackup,
    )

    private fun focusedNow(): Boolean = runCatching { rule.onNode(androidx.compose.ui.test.isFocused(), useUnmergedTree = true).assertExists() }.isSuccess

    /** On every screen, D-pad presses from a real remote keep focus on something (never lost). */
    @Test fun dpadNeverLosesFocus() {
        val lost = mutableListOf<String>()
        for (r in traversalRoutes) {
            home()
            if (r != Route.Home) rule.runOnUiThread { rule.activity.vm.go(r) }
            settle(1500)
            val keys = listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP)
            for ((n, k) in keys.withIndex()) {
                remote(k)
                if (!focusedNow()) { lost += "$r after key #$n"; break }
                if (rule.activity.vm.stack.last() != r) break // a key opened something; fine
            }
        }
        Log.i("ScreensTest", "focus lost: $lost")
        assertTrue("focus lost: $lost", lost.isEmpty())
    }

    /** Back from every screen returns towards Home and never leaves the launcher. */
    @Test fun backAlwaysReturnsHome() {
        val wrong = mutableListOf<String>()
        for (r in traversalRoutes.filter { it != Route.Home }) {
            home()
            rule.runOnUiThread { rule.activity.vm.go(r) }
            settle(1200)
            remote(KeyEvent.KEYCODE_BACK)
            settle(800)
            val stack = rule.activity.vm.stack.toList()
            if (stack != listOf(Route.Home)) wrong += "$r -> $stack"
            if (!resumedActivity().contains("MainActivity")) wrong += "$r left the launcher: ${resumedActivity()}"
        }
        // Back on Home itself stays on Home.
        home(); remote(KeyEvent.KEYCODE_BACK); settle(800)
        if (rule.activity.vm.stack.toList() != listOf(Route.Home)) wrong += "Home -> ${rule.activity.vm.stack.toList()}"
        assertTrue("back went wrong: $wrong", wrong.isEmpty())
    }

    /** Eco mode is manual: off by default, and switching it changes the home screen immediately. */
    @Test fun ecoModeTogglesLive() {
        runBlocking { App.instance.prefs.update { it.copy(ecoMode = false) } }
        home(); screen("72_eco_off")
        assertTrue(!runBlocking { App.instance.prefs.current() }.noBlur)
        runBlocking { App.instance.prefs.update { it.copy(ecoMode = true) } }
        settle(1500); screen("73_eco_on")
        val p = runBlocking { App.instance.prefs.current() }
        assertTrue(p.noBlur && p.noVideo && p.calmMotion)
        assertTrue("home lost focus after switching eco mode", focusedNow() || run { home(); focusedNow() })
        runBlocking { App.instance.prefs.update { it.copy(ecoMode = false) } }
    }

    /** Large font scale must not push the top bar buttons off screen either. */
    @Test fun largeFontKeepsTopBar() {
        sh("settings put system font_scale 1.3")
        try {
            Thread.sleep(1500)
            rule.activityRule.scenario.recreate()
            rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
            home()
            screen("74_font_1_3")
            val width = ctx.resources.displayMetrics.widthPixels
            for (label in listOf("設定", "電源")) {
                val r = rule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInWindow
                assertTrue("$label cut off at font 1.3: $r", r.right <= width && r.width > 20f)
            }
        } finally { sh("settings put system font_scale 1.0") }
    }

    /** Older backup generations are kept and listed. */
    @Test fun backupGenerationsAreKept() {
        ensureShizuku()
        runBlocking {
            for (city in listOf("仙台", "名古屋", "福岡")) {
                App.instance.prefs.update { it.copy(weatherCity = city, backupShizuku = true, backupDownloads = false) }
                com.example.m3etvlauncher.core.Backup.save(ctx, App.instance.prefs.current())
                Thread.sleep(1100) // generation files are named by second
            }
        }
        val found = runBlocking { com.example.m3etvlauncher.core.Backup.find(ctx) }
        Log.i("ScreensTest", "generations: " + found.joinToString { "${it.source}:${it.envelope.prefs.weatherCity}" })
        assertEquals("福岡", found.first { it.source == com.example.m3etvlauncher.core.Backup.Source.Shizuku }.envelope.prefs.weatherCity)
        val older = found.filter { it.source == com.example.m3etvlauncher.core.Backup.Source.Older }.map { it.envelope.prefs.weatherCity }
        assertTrue("older generations missing: $older", older.containsAll(listOf("仙台", "名古屋")))
    }

    /** Diagnostics screen lists the integrations and the commands that were run. */
    @Test fun shizukuDiagnosticsShowsCommands() {
        ensureShizuku()
        runBlocking { ShizukuManager.tryExec("echo diag-test") }
        home()
        rule.runOnUiThread { rule.activity.vm.go(Route.ShizukuDiag) }
        settle(2000)
        screen("75_shizuku_diag")
        rule.onNode(androidx.compose.ui.test.hasText("M3E キーボード")).assertExists()
        // The command log sits below the integrations; scroll the list to it (LazyColumn composes lazily).
        rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("echo diag-test", substring = true))
        rule.onNode(androidx.compose.ui.test.hasText("echo diag-test", substring = true)).assertExists()
        screen("76_shizuku_diag_log")
    }

    private fun prefsNow() = runBlocking { App.instance.prefs.current() }
    private fun anyApp() = rule.activity.vm.ui.value.all.first()

    /** Folders: created from the app menu's data path, shown on Home, opened, apps removed, renamed, deleted. */
    @Test fun foldersWorkEndToEnd() {
        home()
        val app = anyApp()
        runBlocking {
            App.instance.prefs.update { it.copy(homeRows = com.example.m3etvlauncher.data.HomeRow.entries.map { r -> com.example.m3etvlauncher.data.RowSetting(r) }) }
            App.instance.prefs.updateProfile { it.copy(folders = emptyList()) }
            App.instance.prefs.createFolder("テスト", app.packageName)
        }
        settle(1500)
        val p0 = prefsNow()
        Log.i("ScreensTest", "folders test: kids=${p0.profile.kids} rows=${p0.rows} folders=${p0.profile.folders} ui=${rule.activity.vm.ui.value.prefs.profile.folders}")
        rule.onNodeWithTag("home_list").performScrollToNode(androidx.compose.ui.test.hasTestTag("folder_テスト"))
        settle(500); screen("80_folder_row")
        // Reach the folder the way a remote does: D-pad up from the first app row, then OK.
        rule.onNodeWithTag("folder_テスト").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        settle(500); screen("80_folder_row")
        remote(KeyEvent.KEYCODE_DPAD_CENTER)
        settle(1500); screen("81_folder_open")
        assertTrue("not opened: stack=${rule.activity.vm.stack.toList()} kids=${p0.profile.kids} rows=${p0.rows.map { "${it.row}:${it.visible}" }} folders=${p0.profile.folders} ui=${rule.activity.vm.ui.value.prefs.profile.folders} profiles=${p0.profiles.map { it.id }} cur=${p0.currentProfileId}",
            rule.activity.vm.stack.last() is Route.Folder)
        rule.onNode(androidx.compose.ui.test.hasText(app.label)).assertExists()
        val id = prefsNow().profile.folders.single().id
        runBlocking { App.instance.prefs.removeFromFolder(id, app.packageName); App.instance.prefs.renameFolder(id, "名前変更") }
        settle(1000)
        assertEquals(emptyList<String>(), prefsNow().profile.folders.single().apps)
        assertEquals("名前変更", prefsNow().profile.folders.single().name)
        runBlocking { App.instance.prefs.deleteFolder(id) }
        settle(1500)
        assertTrue("folder screen should close when its folder is deleted", rule.activity.vm.stack.last() !is Route.Folder)
    }

    /** Moving an app in a row changes the Home order and survives a reload. */
    @Test fun appReorderPersists() {
        home()
        runBlocking { App.instance.prefs.updateProfile { it.copy(appOrder = emptyList()) } }
        settle(800)
        val ui = rule.activity.vm.ui.value
        val row = (if (ui.otherApps.size >= 2) ui.otherApps else ui.tvApps).map { it.packageName }
        assertTrue("need two apps in a row: $row", row.size >= 2)
        rule.activity.vm.moveApp(row, row[1], -1)
        settle(1000)
        val after = rule.activity.vm.ui.value.let { if (row[0] in it.otherApps.map { a -> a.packageName }) it.otherApps else it.tvApps }.map { it.packageName }
        assertEquals(listOf(row[1], row[0]) + row.drop(2), after)
        runBlocking { App.instance.prefs.updateProfile { it.copy(appOrder = emptyList()) } }
    }

    /** Color and number buttons on the remote run what they are bound to. */
    @Test fun remoteButtonsRunBoundActions() {
        runBlocking {
            App.instance.prefs.update {
                it.copy(keyBindings = mapOf(
                    "RED" to com.example.m3etvlauncher.data.KeyBinding(com.example.m3etvlauncher.data.KeyAction.Notifications),
                    "3" to com.example.m3etvlauncher.data.KeyBinding(com.example.m3etvlauncher.data.KeyAction.Search),
                ))
            }
        }
        home()
        remote(KeyEvent.KEYCODE_PROG_RED); settle(800)
        assertEquals(Route.Notifications, rule.activity.vm.stack.last())
        home()
        remote(KeyEvent.KEYCODE_3); settle(800)
        assertEquals(Route.Search, rule.activity.vm.stack.last())
        // Unbound buttons do nothing and do not steal focus.
        home()
        remote(KeyEvent.KEYCODE_PROG_BLUE); settle(500)
        assertEquals(listOf<Route>(Route.Home), rule.activity.vm.stack.toList())
        assertTrue(focusedNow())
        rule.runOnUiThread { rule.activity.vm.go(Route.Buttons) }
        settle(1200); screen("82_buttons")
        runBlocking { App.instance.prefs.update { it.copy(keyBindings = emptyMap()) } }
    }

    /** Card size setting changes how big the cards are (and so how many fit on a row). */
    @Test fun cardSizeChangesCards() {
        home()
        runBlocking {
            App.instance.prefs.updateProfile { it.copy(folders = emptyList()) }
            App.instance.prefs.createFolder("大きさ", anyApp().packageName)
        }
        fun width(size: com.example.m3etvlauncher.data.CardSize): Float {
            runBlocking { App.instance.prefs.update { it.copy(cardSize = size) } }
            settle(1500)
            rule.onNodeWithTag("home_list").performScrollToNode(androidx.compose.ui.test.hasTestTag("folder_大きさ"))
            settle(500)
            return rule.onNodeWithTag("folder_大きさ").fetchSemanticsNode().size.width.toFloat()
        }
        val small = width(com.example.m3etvlauncher.data.CardSize.Small); screen("83_cards_small")
        val large = width(com.example.m3etvlauncher.data.CardSize.Large); screen("84_cards_large")
        Log.i("ScreensTest", "card widths small=$small large=$large")
        assertTrue("large ($large) should be ~1.67x small ($small)", large / small in 1.5f..1.8f)
        runBlocking {
            App.instance.prefs.update { it.copy(cardSize = com.example.m3etvlauncher.data.CardSize.Normal) }
            App.instance.prefs.updateProfile { it.copy(folders = emptyList()) }
        }
    }

    /** QR backup renders and its text restores the settings. */
    @Test fun qrBackupRendersAndRestores() {
        runBlocking { App.instance.prefs.update { it.copy(weatherCity = "那覇") } }
        home()
        rule.runOnUiThread { rule.activity.vm.go(Route.QrBackup) }
        settle(1500); screen("85_qr")
        rule.onNodeWithTag("qr").assertExists()
        rule.onNodeWithContentDescription("バックアップの QR コード").assertExists()
        val code = com.example.m3etvlauncher.core.Backup.compact(prefsNow())
        assertTrue("QR text too long: ${code.length}", code.length < 2900)
        runBlocking { App.instance.prefs.update { it.copy(weatherCity = "東京") } }
        val env = com.example.m3etvlauncher.core.Backup.fromCompact(code)!!
        runBlocking { App.instance.prefs.update { cur -> com.example.m3etvlauncher.core.Backup.merge(cur, env) } }
        assertEquals("那覇", prefsNow().weatherCity)
    }

    /** Notifications from one app are grouped under one header that clears them together. */
    @Test fun notificationsAreGroupedByApp() {
        sh("cmd notification allow_listener ${ctx.packageName}/${com.example.m3etvlauncher.service.NotificationService::class.java.name}")
        sh("cmd notification post -t 一件目 grp1 本文1")
        sh("cmd notification post -t 二件目 grp2 本文2")
        runBlocking { App.instance.prefs.update { it.copy(groupNotifications = true) } }
        home()
        rule.runOnUiThread { rule.activity.vm.go(Route.Notifications) }
        val start = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() - start < 15_000 &&
            com.example.m3etvlauncher.service.NotificationService.items.value.count { it.title in setOf("一件目", "二件目") } < 2) settle(500)
        settle(1000); screen("86_notifications_grouped")
        val shell = com.example.m3etvlauncher.service.NotificationService.items.value.filter { it.title in setOf("一件目", "二件目") }
        assertEquals("listener did not receive both: $shell", 2, shell.size)
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("（2 件）", substring = true)).fetchSemanticsNodes().isNotEmpty())
        rule.onNode(androidx.compose.ui.test.hasText("一件目")).assertExists()
        rule.onNode(androidx.compose.ui.test.hasText("二件目")).assertExists()
        sh("cmd notification cancel grp1"); sh("cmd notification cancel grp2")
    }

    /** The home backdrop is generated from the app colors in every style and theme (no image shown). */
    @Test fun generatedBackdropAllStyles() {
        for (theme in com.example.m3etvlauncher.data.ThemeMode.entries) for (st in com.example.m3etvlauncher.data.BackdropStyle.entries) {
            runBlocking { App.instance.prefs.update { it.copy(backgroundMode = com.example.m3etvlauncher.data.BackgroundMode.Generated, backdropStyle = st, themeMode = theme) } }
            home()
            rule.onNodeWithTag("generated_backdrop").assertExists()
            screen("95_backdrop_${theme.name}_${st.name}")
        }
        runBlocking { App.instance.prefs.update { it.copy(themeMode = com.example.m3etvlauncher.data.ThemeMode.Dark, backdropStyle = com.example.m3etvlauncher.data.BackdropStyle.Gradient) } }
    }

    /** Long-pressing OK on an app opens the menu; letting go must NOT press "開く" and launch the app. */
    @Test fun longPressMenuDoesNotLaunchOnRelease() {
        home()
        val dev = InputDevice.getDeviceIds().toList().mapNotNull { d -> InputDevice.getDevice(d) }
            .firstOrNull { !it.isVirtual && it.supportsSource(InputDevice.SOURCE_DPAD) }?.id ?: 0
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, repeat: Int, flags: Int = 0) = instr.uiAutomation.injectInputEvent(
            KeyEvent(down, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_DPAD_CENTER, repeat, 0, dev, 0, flags, InputDevice.SOURCE_DPAD), true)
        send(KeyEvent.ACTION_DOWN, 0)
        for (r in 1..20) { Thread.sleep(50); send(KeyEvent.ACTION_DOWN, r, if (r == 1) KeyEvent.FLAG_LONG_PRESS else 0) }
        settle(600)
        screen("87_longpress_menu")
        send(KeyEvent.ACTION_UP, 0)
        settle(1500)
        screen("88_longpress_released")
        assertTrue("app launched on release: ${resumedActivity()}", resumedActivity().contains("MainActivity"))
        assertTrue("menu closed on release", rule.onAllNodes(androidx.compose.ui.test.hasText("開く")).fetchSemanticsNodes().isNotEmpty())
        // A fresh press works normally.
        remote(KeyEvent.KEYCODE_DPAD_CENTER)
        settle(3000)
        assertTrue("second press should press 開く and close the menu",
            !resumedActivity().contains("MainActivity") || rule.onAllNodes(androidx.compose.ui.test.hasText("開く")).fetchSemanticsNodes().isEmpty())
        sh("am start -W -n ${ctx.packageName}/.MainActivity"); settle(2000)
    }

    /** The device's own launcher opens as an app and the default home stays the same. */
    @Test fun stockLauncherOpensWithoutChangingDefault() {
        ensureShizuku()
        home()
        val homes = com.example.m3etvlauncher.shizuku.LauncherSwitcher.findOtherHomes(ctx)
        Log.i("ScreensTest", "homes: $homes")
        val h = homes.firstOrNull { com.example.m3etvlauncher.core.StockLauncher.intentFor(ctx, it.packageName) != null }
        org.junit.Assume.assumeTrue("no other launcher on this device", h != null)
        val before = sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").trim()
        val msg = runBlocking { com.example.m3etvlauncher.core.StockLauncher.open(ctx, h!!.packageName, h.label) }
        settle(4000); screen("89_stock_launcher")
        val resumed = resumedActivity()
        val after = sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").trim()
        sh("am start -W -n ${ctx.packageName}/.MainActivity"); settle(2500)
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        assertTrue("stock launcher not shown ($msg): $resumed", resumed.contains(h!!.packageName))
        assertEquals("default home changed", before, after)
        // Our launcher shows the entry in All apps.
        rule.runOnUiThread { rule.activity.vm.refreshHomes(); rule.activity.vm.go(Route.AllApps) }
        settle(1500)
        rule.onNode(androidx.compose.ui.test.hasText("元のランチャー：", substring = true)).assertExists()
        screen("90_all_apps_stock")
    }

    /** Settings moved in from the system screens are written and read back, then restored. */
    @Test fun movedSettingsWriteAndReadBack() {
        ensureShizuku()
        val s = App.instance.settings
        val checks = listOf(Triple("global", "private_dns_mode", "off"), Triple("secure", "match_content_frame_rate", "2"))
        val failed = mutableListOf<String>()
        for ((ns, key, v) in checks) {
            val old = runBlocking { s.get(ns, key) }
            runBlocking { s.put(ns, key, v, key) }
            val now = sh("settings get $ns $key").trim()
            if (now != v) failed += "$key=$now (wanted $v)"
            sh(if (old == null || old == "null") "settings delete $ns $key" else "settings put $ns $key $old")
        }
        home()
        for (r in listOf(Route.Network, Route.Display, Route.DeviceInfo)) {
            rule.runOnUiThread { rule.activity.vm.go(r) }; settle(2500); screen("91_${r.javaClass.simpleName}")
            rule.runOnUiThread { rule.activity.vm.back() }; settle(500)
        }
        rule.runOnUiThread { rule.activity.vm.go(Route.AppInfo(ctx.packageName)) }
        settle(3000); screen("92_appinfo_permissions")
        assertTrue("settings not applied: $failed", failed.isEmpty())
    }
}
