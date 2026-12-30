package com.example.m3etvlauncher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
}
