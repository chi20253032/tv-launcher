package com.example.m3etvlauncher

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.data.UiMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tablets and unfolded foldables: home and the app list side by side, divider can be dragged. */
@RunWith(AndroidJUnit4::class)
class TabletTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private fun sh(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(cmd)).bufferedReader().readText()

    @Before fun tablet() {
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        sh("wm size 2560x1600"); sh("wm density 320")
        runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true, uiMode = UiMode.Phone) } }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { runCatching { rule.activity.hasWindowFocus() }.getOrDefault(false) }
        instr.setInTouchMode(true)
        rule.runOnUiThread { rule.activity.vm.replace(Route.Home) }
        rule.waitForIdle()
    }

    @After fun reset() {
        sh("wm size reset"); sh("wm density reset")
        runBlocking { App.instance.prefs.update { it.copy(uiMode = UiMode.Auto) } }
    }

    @Test fun twoPanesAndDraggableDivider() {
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithTag("two_pane").assertExists(); true }.getOrDefault(false) }
        rule.onNodeWithTag("phone_home", useUnmergedTree = true).assertExists()
        val before = rule.onNodeWithTag("pane_divider").fetchSemanticsNode().boundsInRoot.left
        rule.onNodeWithTag("pane_divider").performTouchInput { swipeRight(centerX, centerX + 300f) }
        rule.waitForIdle()
        val after = rule.onNodeWithTag("pane_divider").fetchSemanticsNode().boundsInRoot.left
        assertTrue("divider moved: $before -> $after", after > before + 100f)
    }
}
