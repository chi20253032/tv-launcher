package com.example.m3etvlauncher

import androidx.compose.ui.test.click
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.pinch
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.UiMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The phone / tablet home, shown on a portrait phone-sized screen with touch. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneTest {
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

    private val appIcon = androidx.compose.ui.test.SemanticsMatcher("phone app icon") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("phone_app_") == true
    }

    @Before fun phone() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        sh("wm size 1080x2340"); sh("wm density 420")
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true, uiMode = UiMode.Phone) } }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        instr.setInTouchMode(true)
        rule.runOnUiThread { vm.replace(Route.Home) }
        settle(2500)
    }

    @After fun tv() {
        sh("wm size reset"); sh("wm density reset")
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Auto) } }
    }

    @Test fun phoneHomeShowsClockAppsAndDock() {
        screen("p01_phone_home")
        rule.onNodeWithTag("phone_home").assertExists()
        rule.onNodeWithTag("phone_dock").assertExists()
        rule.onNodeWithContentDescription("設定").assertExists()
        // Everything fits on the portrait screen.
        val w = ctx.resources.displayMetrics.widthPixels
        val dock = rule.onNodeWithTag("phone_dock").fetchSemanticsNode().boundsInWindow
        assertTrue("dock off screen: $dock (width $w)", dock.right <= w + 1 && dock.left >= 0)
        val apps = rule.onAllNodes(appIcon).fetchSemanticsNodes()
        assertTrue("no app icons on the phone home", apps.isNotEmpty())
    }

    @Test fun swipeUpOpensDrawerAndSearchFilters() {
        rule.onNodeWithTag("phone_home").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.2f) }
        settle(1500)
        assertEquals(Route.AllApps, vm.stack.last())
        rule.onNodeWithTag("phone_drawer").assertExists()
        screen("p02_drawer")
        val first = vm.ui.value.all.first()
        rule.onNodeWithTag("apps_filter").performTextInput(first.label.take(3))
        settle(1000)
        screen("p03_drawer_filtered")
        rule.onNodeWithTag("phone_app_${first.packageName}").assertExists()
        rule.onNodeWithTag("apps_filter").performTextInput("zzzzzz")
        settle(800)
        assertTrue(rule.onAllNodes(hasText("一致するアプリはありません", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun settingsAreUsableInPortrait() {
        rule.onNodeWithContentDescription("設定").performClick()
        settle(1500)
        assertEquals(Route.Settings, vm.stack.last())
        screen("p04_settings_portrait")
        val w = ctx.resources.displayMetrics.widthPixels
        val row = rule.onNode(hasText("ランチャー設定")).fetchSemanticsNode().boundsInWindow
        assertTrue("settings row cut off in portrait: $row", row.right <= w + 1 && row.left >= 0 && row.width > w * 0.5f)
        rule.onNode(hasText("ランチャー設定")).performClick()
        settle(1500)
        assertEquals(Route.LauncherSettings, vm.stack.last())
        screen("p05_launcher_settings_portrait")
    }

    @Test fun longPressOnPhoneOpensMenuWithoutLaunching() {
        val app = rule.onAllNodes(appIcon).onFirst()
        app.performTouchInput { longClick() }
        settle(1200)
        screen("p06_phone_menu")
        assertTrue("menu not shown", rule.onAllNodes(hasText("開く")).fetchSemanticsNodes().isNotEmpty())
        assertTrue("left the launcher", sh("dumpsys activity activities").contains("topResumedActivity=ActivityRecord{") &&
            sh("dumpsys activity activities").lines().first { "topResumedActivity" in it }.contains("m3etvlauncher"))
    }

    /** Long press on empty home space opens the home menu; a bound widget shows on the first page and can be removed. */
    @Test fun widgetsCanBeAddedAndRemoved() {
        rule.onNodeWithTag("phone_pages").performTouchInput { longClick(androidx.compose.ui.geometry.Offset(width / 2f, height - 20f)) }
        settle(1200)
        screen("p07_home_menu")
        assertTrue("home menu not shown", rule.onAllNodes(hasText("ウィジェットを追加…")).fetchSemanticsNodes().isNotEmpty())
        sh("input keyevent 4"); settle()
        val w = com.example.m3etvlauncher.core.Widgets
        val providers = w.providers(ctx)
        org.junit.Assume.assumeTrue("no widgets installed on this image", providers.isNotEmpty())
        sh("appwidget grantbind --package ${ctx.packageName} --user 0")
        val info = providers.first()
        val id = w.host(ctx).allocateAppWidgetId()
        assertTrue("bind refused", w.manager(ctx).bindAppWidgetIdIfAllowed(id, info.provider))
        runBlocking { App.instance.prefs.update { it.copy(phoneWidgets = listOf(com.example.m3etvlauncher.data.PhoneWidget(id, 2))) } }
        settle(2500)
        screen("p08_widget")
        rule.onNodeWithTag("widget_$id").assertExists()
        runBlocking { App.instance.prefs.update { it.copy(phoneWidgets = emptyList()) } }
        w.delete(ctx, id); settle()
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasTestTag("widget_$id")).fetchSemanticsNodes().isEmpty())
    }

    /** The drawer's letter rail jumps to the last section; swipe-up can be reassigned. */
    @Test fun letterRailAndGestureSettings() {
        rule.runOnUiThread { vm.go(Route.AllApps) }; settle(1500)
        val rail = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("letter_rail")).fetchSemanticsNodes()
        if (rail.isNotEmpty()) {
            rule.onNodeWithTag("letter_rail").performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, height - 4f)) }
            settle(1000)
            screen("p09_rail_jump")
        }
        rule.runOnUiThread { vm.replace(Route.Home) }; settle(1000)
        runBlocking { App.instance.prefs.update { it.copy(phoneGestures = mapOf("swipe_up" to com.example.m3etvlauncher.data.KeyBinding(com.example.m3etvlauncher.data.KeyAction.Settings))) } }
        settle(800)
        rule.onNodeWithTag("phone_home").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.2f) }
        settle(1500)
        assertEquals(Route.Settings, vm.stack.last())
        runBlocking { App.instance.prefs.update { it.copy(phoneGestures = emptyMap()) } }
    }

    @Test fun drawerFindsCalculationAndWeb() {
        rule.onNodeWithTag("phone_home").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.2f) }
        settle(1500)
        rule.onNodeWithTag("apps_filter").performTextInput("12*3+4")
        settle(800)
        rule.onNodeWithTag("calc_result").assertExists()
        assertTrue(rule.onAllNodes(hasText("= 40")).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("web_search").assertExists()
    }

    @Test fun editModeDragMakesFolderAndDockEdits() {
        val before = vm.ui.value.prefs.profile.folders.size
        rule.onNodeWithTag("phone_pages").performTouchInput { longClick(androidx.compose.ui.geometry.Offset(width / 2f, height - 20f)) }
        settle(1500)
        rule.onNode(hasText("ホームを編集")).performClick()
        settle(800)
        rule.onNodeWithTag("edit_done").assertExists()
        val cells = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("cell") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("cell_") == true }).fetchSemanticsNodes()
        assertTrue("need two apps on home", cells.size >= 2)
        val a = cells[0].boundsInWindow; val b = cells[1].boundsInWindow
        val tag = cells[0].config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
        rule.onNodeWithTag(tag).performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(20f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(b.center.x - a.center.x - 20f, b.center.y - a.center.y)); up()
        }
        settle(1500)
        screen("phone_folder_drop")
        assertEquals("dropping onto an app makes a folder", before + 1, vm.ui.value.prefs.profile.folders.size)
        rule.onNodeWithTag("edit_done").performClick()
        // Dock editing from the view model, then the dock shows exactly that app.
        val pkg = vm.ui.value.otherApps.first().packageName
        rule.runOnUiThread { vm.updatePrefs { it.copy(phoneDock = listOf(pkg)) } }
        settle(1000)
        rule.onNodeWithTag("phone_app_$pkg").assertExists()
        runBlocking { App.instance.prefs.update { p -> p.copy(phoneDock = emptyList(), profiles = p.profiles.map { it.copy(folders = it.folders.take(before)) }) } }
    }

    @Test fun pinchInOpensAllApps() {
        rule.onNodeWithTag("phone_home").performTouchInput {
            pinch(androidx.compose.ui.geometry.Offset(centerX - 300f, centerY), androidx.compose.ui.geometry.Offset(centerX - 20f, centerY),
                androidx.compose.ui.geometry.Offset(centerX + 300f, centerY), androidx.compose.ui.geometry.Offset(centerX + 20f, centerY))
        }
        settle(1500)
        assertEquals(Route.AllApps, vm.stack.last())
    }

    /** On its side the phone keeps one pane; the dock, search and at least one row of apps stay on screen. */
    @Test fun landscapeFits() {
        sh("wm size 2340x1080"); settle(2500)
        screen("p10_landscape")
        val m = ctx.resources.displayMetrics
        assertTrue("two panes on a phone", rule.onAllNodes(androidx.compose.ui.test.hasTestTag("two_pane")).fetchSemanticsNodes().isEmpty())
        val dock = rule.onNodeWithTag("phone_dock").fetchSemanticsNode().boundsInWindow
        assertTrue("dock is not at the side: $dock", dock.height > dock.width && dock.right <= m.widthPixels + 200)
        assertTrue("no apps in landscape", rule.onAllNodes(appIcon).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("設定").assertExists()
    }

    /** A locked app is in no list; only the locked chip tells that there is one. */
    @Test fun lockedAppsLeaveEveryList() {
        val app = vm.ui.value.all.first { it.packageName != ctx.packageName }
        rule.runOnUiThread { vm.setLocked(app.packageName, true) }; settle()
        assertTrue(vm.ui.value.all.none { it.packageName == app.packageName })
        assertEquals(listOf(app.packageName), vm.ui.value.lockedApps.map { it.packageName })
        rule.onNodeWithTag("phone_home").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.2f) }; settle(1500)
        rule.onNodeWithTag("locked_space").assertExists()
        rule.onNodeWithTag("by_kind").performClick(); settle()
        assertTrue(vm.ui.value.prefs.drawerByKind)
        screen("phone_drawer_kinds")
        rule.runOnUiThread { vm.setLocked(app.packageName, false); vm.updatePrefs { it.copy(drawerByKind = false) } }; settle()
        assertTrue(vm.ui.value.all.any { it.packageName == app.packageName })
    }
}
