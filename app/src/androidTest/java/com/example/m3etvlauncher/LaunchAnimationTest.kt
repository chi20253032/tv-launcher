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

    private fun overlayShown() = rule.onAllNodes(SemanticsMatcher("overlay") {
        it.config.getOrNull(SemanticsProperties.TestTag) == "launch_overlay" }).fetchSemanticsNodes().isNotEmpty()

    @Before fun phone() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        sh("wm size 1080x2340"); sh("wm density 420")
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
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Auto, launchAnimation = true) } }
    }

    private fun firstOtherAppTag(): String {
        val tags = rule.onAllNodes(appIcon).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        return tags.first { !it.endsWith(ctx.packageName) }
    }

    @Test fun tapGrowsTheIconShapeThenOpensTheApp() {
        val tag = firstOtherAppTag()
        val pkg = tag.removePrefix("phone_app_")
        assertNotNull("icon position is known", LaunchAnim.bounds[pkg])
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(tag).performClick()
        rule.mainClock.advanceTimeByFrame()
        assertNotNull("launch started", LaunchAnim.current.value)
        assertTrue("overlay shown", overlayShown())
        // Frames of the growth, for the screenshot report.
        listOf(48L, 96L, 160L).forEachIndexed { i, t -> rule.mainClock.advanceTimeBy(t - if (i == 0) 0 else listOf(48L, 96L, 160L)[i - 1]); rule.waitForIdle(); screen("launch_anim_$i") }
        rule.mainClock.autoAdvance = true
        // The app is started after the shape has grown and then covers the launcher.
        rule.waitUntil(5_000) { LaunchAnim.current.value == null || !rule.activity.hasWindowFocus() }
        rule.waitUntil(8_000) { LaunchAnim.current.value == null }
        assertNull("overlay cleared once the app is open", LaunchAnim.current.value)
    }

    @Test fun turnedOffOpensDirectly() {
        runBlocking { App.instance.prefs.update { it.copy(launchAnimation = false) } }
        settle(800)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(firstOtherAppTag()).performClick()
        rule.mainClock.advanceTimeByFrame()
        assertNull("no animation when turned off", LaunchAnim.current.value)
        assertTrue(!overlayShown())
        rule.mainClock.autoAdvance = true
    }

    @Test fun tvCardsOpenWithTheAnimationToo() {
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Tv) } }
        sh("wm size reset"); sh("wm density reset")
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(2500)
        val pkg = vm.ui.value.all.map { it.packageName }.first { it != ctx.packageName && LaunchAnim.bounds.containsKey(it) }
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { vm.launch(pkg) }
        rule.mainClock.advanceTimeBy(96); rule.waitForIdle()
        assertTrue("overlay shown on TV", overlayShown())
        screen("launch_anim_tv")
        rule.mainClock.autoAdvance = true
    }
}
