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
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.m3etvlauncher.core.App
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

    @Test fun keyboardSwitchesThroughShizuku() {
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
}
