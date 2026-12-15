package com.example.m3etvlauncher

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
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

/** M3E motion on the phone home: folders, drawer, free placement, suggestions. */
@RunWith(AndroidJUnit4::class)
class MotionTest {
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


    private fun cellTags() = rule.onAllNodes(SemanticsMatcher("cell") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("cell_") == true })
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }

    @Test fun folderOpensInPlaceAndCloses() {
        val apps = vm.ui.value.otherApps.take(3).map { it.packageName }
        runBlocking { App.instance.prefs.update { p -> p.copy(profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(folders = it.folders + com.example.m3etvlauncher.data.AppFolder(id = "mt", name = "テスト", apps = apps)) else it }) } }
        settle(1500)
        rule.onNodeWithTag("phone_folder_テスト").performClick()
        repeat(4) { i -> rule.mainClock.advanceTimeBy(60); screen("motion_folder_$i") }
        settle(800)
        rule.onNodeWithTag("folder_popup").assertExists()
        sh("input keyevent 4"); settle(1200)
        assertTrue("closed", rule.onAllNodes(SemanticsMatcher("p") { it.config.getOrNull(SemanticsProperties.TestTag) == "folder_popup" }).fetchSemanticsNodes().isEmpty())
        assertTrue("still home", vm.stack.last() == Route.Home)
        runBlocking { App.instance.prefs.update { p -> p.copy(profiles = p.profiles.map { pr -> pr.copy(folders = pr.folders.filter { it.id != "mt" }) }) } }
    }

    @Test fun drawerFollowsTheFingerAndOpens() {
        rule.onNodeWithTag("phone_home").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(centerX, bottom * 0.8f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, -60f)); moveBy(androidx.compose.ui.geometry.Offset(0f, -250f))
        }
        rule.waitForIdle(); screen("motion_drawer_peek")
        rule.onNodeWithTag("drawer_peek").assertExists()
        rule.onNodeWithTag("phone_home").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, -500f)); up() }
        settle(1500)
        assertTrue(vm.stack.last() == Route.AllApps)
    }

    @Test fun dragToAnEmptyPlaceLeavesAGap() {
        val before = vm.ui.value.prefs.profile.favorites
        rule.onNodeWithTag("phone_pages").performTouchInput { longClick(androidx.compose.ui.geometry.Offset(width / 2f, height - 20f)) }
        settle(1500)
        rule.onNode(androidx.compose.ui.test.hasText("ホームを編集")).performClick()
        settle(800)
        val tag = cellTags().first()
        // Drag the first app three rows down (an empty place) without landing on another app.
        rule.onNodeWithTag(tag).performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, 30f)); moveBy(androidx.compose.ui.geometry.Offset(0f, height * 3f - 30f)); up()
        }
        settle(1500); screen("motion_free_place")
        val fav = vm.ui.value.prefs.profile.favorites
        assertTrue("an empty place was left: $fav", fav.firstOrNull() == com.example.m3etvlauncher.ui.phone.GAP)
        rule.onNodeWithTag("edit_done").performClick()
        runBlocking { App.instance.prefs.update { p -> p.copy(phoneDock = emptyList(), profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(favorites = before) else it }) } }
    }

    @Test fun drawerSuggestsAppsOpenedAtThisHour() {
        val pkg = vm.ui.value.otherApps.first().packageName
        repeat(3) { com.example.m3etvlauncher.core.LaunchStats.record(ctx, pkg) }
        rule.runOnUiThread { vm.go(Route.AllApps) }
        settle(1500)
        rule.onNodeWithTag("suggestions").assertExists()
        ctx.getSharedPreferences("launch_stats", 0).edit().clear().commit()
    }

    @Test fun pagesSlideWithSharedAxis() {
        rule.onNodeWithContentDescription("設定").performClick()
        repeat(4) { i -> rule.mainClock.advanceTimeBy(50); screen("motion_page_$i") }
        settle(1000)
        assertTrue(vm.stack.last() == Route.Settings)
    }

    @Test fun drawerClosesByPullingDown() {
        rule.runOnUiThread { vm.go(Route.AllApps) }
        settle(1500)
        rule.onNodeWithTag("phone_drawer").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(centerX, height * 0.12f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, 60f)); moveBy(androidx.compose.ui.geometry.Offset(0f, 300f))
        }
        rule.waitForIdle(); screen("motion_drawer_close")
        rule.onNodeWithTag("phone_drawer").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 600f)); up() }
        settle(1500)
        assertTrue("back home: ${vm.stack.last()}", vm.stack.last() == Route.Home)
    }

    @Test fun neighboursMakeRoomWhileDragging() {
        rule.onNodeWithTag("phone_pages").performTouchInput { longClick(androidx.compose.ui.geometry.Offset(width / 2f, height - 20f)) }
        settle(1500)
        rule.onNode(androidx.compose.ui.test.hasText("ホームを編集")).performClick()
        settle(800)
        val tags = cellTags(); assertTrue(tags.size >= 2)
        val second = rule.onNodeWithTag(tags[1]).fetchSemanticsNode().boundsInWindow
        rule.onNodeWithTag(tags[0]).performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(30f, 0f)); moveBy(androidx.compose.ui.geometry.Offset(width * 1.55f - 30f, 0f))
        }
        settle(800); screen("motion_make_room")
        val moved = rule.onNodeWithTag(tags[1]).fetchSemanticsNode().boundsInWindow
        assertTrue("the next app slid aside: ${second.left} -> ${moved.left}", moved.left < second.left - 20f)
        rule.onNodeWithTag(tags[0]).performTouchInput { up() }
        settle(800)
        rule.onNodeWithTag("edit_done").performClick()
    }

    @Test fun savedAppListIsWrittenForFastStart() {
        settle(4500)
        val idx = java.io.File(ctx.cacheDir, "apps_snapshot/index.json")
        assertTrue("snapshot saved", idx.exists() && idx.length() > 10)
    }

    @Test fun motionLevelCycles() {
        runBlocking { App.instance.prefs.update { it.copy(motionLevel = com.example.m3etvlauncher.data.MotionLevel.Bold) } }
        settle(500)
        assertTrue(com.example.m3etvlauncher.ui.components.Motion.level == com.example.m3etvlauncher.data.MotionLevel.Bold)
        runBlocking { App.instance.prefs.update { it.copy(motionLevel = com.example.m3etvlauncher.data.MotionLevel.Standard) } }
    }
}
