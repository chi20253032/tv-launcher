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

    private val appIcon = SemanticsMatcher("phone app icon") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("phone_app_") == true
    }

    @Suppress("unused") private fun overlayShown() = runCatching { rule.onAllNodes(SemanticsMatcher("overlay") {
        it.config.getOrNull(SemanticsProperties.TestTag) == "launch_overlay" }).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Before fun phone() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        sh("wm size 1080x2340"); sh("wm density 420")
        sh("settings put global animator_duration_scale 1"); sh("settings put global window_animation_scale 1"); sh("settings put global transition_animation_scale 1")
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true, uiMode = UiMode.Phone, launchAnimation = true, ecoMode = false) } }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        instr.setInTouchMode(true)
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(2500)
    }

    @After fun reset() {
        sh("input keyevent 3")
        sh("wm size reset"); sh("wm density reset")
        sh("settings put global animator_duration_scale 0"); sh("settings put global window_animation_scale 0"); sh("settings put global transition_animation_scale 0")
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Auto, launchAnimation = true) } }
    }

    private fun firstOtherAppTag(): String {
        val tags = rule.onAllNodes(appIcon).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        return tags.first { !it.endsWith(ctx.packageName) }
    }

    /** The app starts right away (no waiting for a launcher animation) and grows out of its icon. */
    @Test fun tapOpensAtOnceFromTheIcon() {
        val tag = firstOtherAppTag()
        val pkg = tag.removePrefix("phone_app_")
        assertNotNull("icon position is known", LaunchAnim.bounds[pkg])
        LaunchAnim.lastStartNanos = 0L
        val t0 = System.nanoTime()
        rule.onNodeWithTag(tag).performClick()
        rule.waitUntil(2_000) { LaunchAnim.lastStartNanos != 0L }
        val ms = (LaunchAnim.lastStartNanos - t0) / 1_000_000
        assertTrue("app started ${ms}ms after the tap", ms < 200)
        assertNotNull("window grows from the icon", LaunchAnim.lastOptions)
        repeat(5) { i -> Thread.sleep(40); screen("launch_anim_$i") }
        // Coming back home runs the return motion.
        val before = LaunchAnim.returnTick.intValue
        // (The test device's home key may open another launcher, so come back to ours directly.)
        sh("am start -n ${ctx.packageName}/.MainActivity")
        rule.waitUntil(8_000) { LaunchAnim.returnTick.intValue > before }
        rule.waitForIdle(); screen("launch_return")
        assertTrue(LaunchAnim.returnedPkg == pkg)
    }

    @Test fun turnedOffOpensWithoutTheIconAnimation() {
        runBlocking { App.instance.prefs.update { it.copy(launchAnimation = false) } }
        settle(800)
        LaunchAnim.lastStartNanos = 0L
        rule.onNodeWithTag(firstOtherAppTag()).performClick()
        rule.waitUntil(2_000) { LaunchAnim.lastStartNanos != 0L }
        assertNull("no icon animation when turned off", LaunchAnim.lastOptions)
    }

    @Test fun tvCardsOpenFromTheCardToo() {
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Tv) } }
        sh("wm size reset"); sh("wm density reset")
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(2500)
        val pkg = vm.ui.value.all.map { it.packageName }.first { p -> p != ctx.packageName && LaunchAnim.bounds[p]?.let { it.width > 0f && it.height > 0f } == true }   // a card on the screen
        LaunchAnim.lastStartNanos = 0L
        rule.runOnUiThread { vm.launch(pkg) }
        rule.waitUntil(2_000) { LaunchAnim.lastStartNanos != 0L }
        assertNotNull("TV card grows into the app", LaunchAnim.lastOptions)
    }
}
