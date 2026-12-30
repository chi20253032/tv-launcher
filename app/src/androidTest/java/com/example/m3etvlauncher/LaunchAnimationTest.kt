package com.example.m3etvlauncher

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.UiMode
import com.example.m3etvlauncher.ui.components.LaunchAnim
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The M3E app open animation: the icon's shape grows from the tapped icon, then the app starts. */
@RunWith(AndroidJUnit4::class)
class LaunchAnimationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val vm get() = rule.activity.vm
    private val shotDir: File by lazy { File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() } }

    private fun sh(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(cmd)).bufferedReader().readText()

    private fun screen(name: String) {
        instr.uiAutomation.takeScreenshot()?.let { bmp ->
            val w = 540; val h = bmp.height * w / bmp.width
            File(shotDir, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(bmp, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
    }

    private fun settle(ms: Long = 1000) {
        rule.waitForIdle()
        repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(100) }
        rule.waitForIdle()
    }

    @Before fun tv() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        sh("settings put global animator_duration_scale 1"); sh("settings put global window_animation_scale 1"); sh("settings put global transition_animation_scale 1")
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true, uiMode = UiMode.Tv, launchAnimation = true, ecoMode = false) } }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(2500)
    }

    @After fun reset() {
        sh("input keyevent 3")
        sh("settings put global animator_duration_scale 0"); sh("settings put global window_animation_scale 0"); sh("settings put global transition_animation_scale 0")
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Auto, launchAnimation = true) } }
    }

    /** A card of another app that is on the screen now. */
    private fun card() = vm.ui.value.all.map { it.packageName }.first { p -> p != ctx.packageName && LaunchAnim.bounds[p]?.let { it.width > 0f && it.height > 0f } == true }
    private fun open(pkg: String): Long {
        LaunchAnim.lastStartNanos = 0L
        val t0 = System.nanoTime()
        rule.runOnUiThread { vm.launch(pkg) }
        rule.waitUntil(2_000) { LaunchAnim.lastStartNanos != 0L }
        return (LaunchAnim.lastStartNanos - t0) / 1_000_000
    }

    /** The app starts right away (no waiting for a launcher animation), grows out of its card, and coming back runs the return motion. */
    @Test fun opensAtOnceFromTheCardAndReturns() {
        val pkg = card(); val ms = open(pkg)
        assertTrue("app started ${ms}ms after the press", ms < 200)
        assertNotNull("window grows from the card", LaunchAnim.lastOptions)
        repeat(5) { i -> Thread.sleep(40); screen("launch_anim_$i") }
        val before = LaunchAnim.returnTick.intValue
        // (The test device's home key may open another launcher, so come back to ours directly.)
        sh("am start -n ${ctx.packageName}/.MainActivity")
        rule.waitUntil(8_000) { LaunchAnim.returnTick.intValue > before }
        rule.waitForIdle(); screen("launch_return")
        assertTrue(LaunchAnim.returnedPkg == pkg)
    }

    @Test fun turnedOffOpensWithoutTheAnimation() {
        runBlocking { App.instance.prefs.update { it.copy(launchAnimation = false) } }
        settle(800)
        open(card())
        assertNull("no animation when turned off", LaunchAnim.lastOptions)
    }
}
