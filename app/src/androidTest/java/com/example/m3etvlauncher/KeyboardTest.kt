package com.example.m3etvlauncher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.m3etvlauncher.service.KbAction
import com.example.m3etvlauncher.service.KbKey
import com.example.m3etvlauncher.service.KbMode
import com.example.m3etvlauncher.service.PhoneKeyboard
import com.example.m3etvlauncher.service.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyboardTest {
    @get:Rule val rule = createComposeRule()

    /** On a phone the keyboard once ran off the screen: every key must be inside the window and wide enough to hit. */
    @Test fun keysFitAPhone() {
        val grid = listOf("qwertyuiop".map { KbKey(it.toString(), KbAction.Text(it.toString())) },
            listOf(KbKey("かな", KbAction.Shift, 1.4f), KbKey("空白", KbAction.Text(" "), 3f), KbKey("閉じる", KbAction.Close, 1.6f)))
        rule.setContent { Box(Modifier.requiredWidth(320.dp).testTag("window")) { KeyboardView(grid, 0, 0) { _, _ -> } } }
        val win = rule.onNodeWithTag("window").getUnclippedBoundsInRoot()
        for (k in grid.flatten()) {
            val b = rule.onNodeWithTag("key_${k.label}").getUnclippedBoundsInRoot()
            assertTrue("${k.label} is cut off: $b in $win", b.left >= win.left && b.right <= win.right)
            assertTrue("${k.label} is too narrow: ${b.width}", b.width >= 24.dp)
        }
    }

    /** Flicking picks the character in that direction, and every key of the phone keyboard is inside the window. */
    @Test fun phoneKeyboardFlicksAndFits() {
        val typed = mutableListOf<KbAction>()
        val mode = androidx.compose.runtime.mutableStateOf(KbMode.Kana)
        rule.setContent { Box(Modifier.requiredWidth(320.dp).testTag("window")) {
            PhoneKeyboard(mode.value, false, false, listOf("日本", "二本"), { typed += KbAction.Text("c$it") }) { typed += it } } }
        val key = rule.onNodeWithTag("flick_か")
        key.performTouchInput { down(center); up() }
        key.performTouchInput { down(center); moveBy(Offset(-width.toFloat(), 0f)); up() }
        key.performTouchInput { down(center); moveBy(Offset(0f, -height.toFloat())); up() }
        key.performTouchInput { down(center); moveBy(Offset(0f, height.toFloat())); up() }
        rule.onNodeWithTag("candidate_1").performClick()
        rule.waitForIdle()
        assertEquals(listOf("か", "き", "く", "こ", "c1"), typed.map { (it as KbAction.Text).text })
        val win = rule.onNodeWithTag("window").getUnclippedBoundsInRoot()
        for (m in KbMode.entries) {
            rule.runOnIdle { mode.value = m }
            rule.waitForIdle()
            val keys = rule.onAllNodes(SemanticsMatcher("key") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let { it.startsWith("key_") || it.startsWith("flick_") } == true })
            repeat(keys.fetchSemanticsNodes().size) { i -> keys[i].getUnclippedBoundsInRoot().let { assertTrue("$m key $i cut off: $it", it.left >= win.left && it.right <= win.right && it.width >= 22.dp) } }
        }
    }
}
