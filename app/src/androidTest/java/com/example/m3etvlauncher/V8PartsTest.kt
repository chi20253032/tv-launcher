package com.example.m3etvlauncher

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.m3etvlauncher.core.remote.PadMode
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.core.remote.PhoneButton
import com.example.m3etvlauncher.core.remote.RemoteLayout
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvField
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.ui.companion.RemoteActions
import com.example.m3etvlauncher.ui.companion.RemotePane
import com.example.m3etvlauncher.ui.companion.read
import com.example.m3etvlauncher.ui.settings.qrBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The phone's remote, piece by piece. */
@RunWith(AndroidJUnit4::class)
class V8PartsTest {
    @get:Rule val rule = createComposeRule()
    private val sent = mutableListOf<Request>(); private val typed = mutableListOf<String>()
    private val layout = mutableStateOf(RemoteLayout()); private val info = mutableStateOf<TvInfo?>(TvInfo(app = "a.b", appName = "動画"))

    private fun show(width: Int = 360) = rule.setContent { Box(Modifier.requiredWidth(width.dp)) { Column(Modifier.verticalScroll(rememberScrollState())) {
        RemotePane(info.value, layout.value, RemoteActions(send = { sent += it }, type = { typed += it }, edit = { f -> layout.value = f(layout.value) })) } } }
    private fun press(d: String) { rule.onNodeWithContentDescription(d).performScrollTo().performTouchInput { down(center); up() }; rule.waitForIdle() }

    @Test fun arrowsAndButtonsSendTheirKeys() {
        show(); listOf("上", "下", "左", "右", "決定", "戻る", "ミュート", "再生・一時停止").forEach(::press)
        assertEquals(listOf("Up", "Down", "Left", "Right", "Ok", "Back", "Mute", "PlayPause"), sent.map { it.value }); assertTrue(sent.all { it.op == "key" })
    }

    @Test fun buttonsMoveAndAreKeptPerApp() {
        show()
        rule.onNodeWithTag("edit_buttons").performScrollTo().performClick(); rule.waitForIdle()
        press("戻る"); press("ホーム")
        assertEquals(listOf(PhoneButton.Home, PhoneButton.Back, PhoneButton.Menu), layout.value.buttons.take(3))
        rule.onNodeWithText("「動画」の間だけの配置").performScrollTo().performClick(); rule.waitForIdle()
        press("戻る"); rule.onNodeWithText("「戻る」を外す").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(PhoneButton.Back in layout.value.buttons && PhoneButton.Back !in layout.value.buttonsIn("a.b"))
        assertTrue("moving a button must not press it: $sent", sent.isEmpty())
    }

    @Test fun textFieldFollowsTheTv() {
        show(); info.value = info.value!!.copy(field = TvField(true, "こん", "検索"))
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNodeWithTag("remote_text").assertIsFocused().performTextInput("にちは"); rule.waitForIdle()
        assertTrue("typed: $typed", typed.last().contains("にちは") && typed.last().contains("こん"))
        rule.onNodeWithContentDescription("確定").performClick(); assertEquals(Request("field_done"), sent.last())
    }

    /** Down and up arrive separately, so a game can tell how long a button is held. */
    @Test fun gamePadSendsBothEdges() {
        layout.value = RemoteLayout(mode = PadMode.Game); show()
        val a = rule.onNodeWithTag("pad_A").performScrollTo()
        a.performTouchInput { down(center) }; rule.waitForIdle(); assertEquals(listOf(Request("pad", "A 1")), sent)
        a.performTouchInput { up() }; rule.waitForIdle(); assertEquals(listOf(Request("pad", "A 1"), Request("pad", "A 0")), sent)
    }

    @Test fun smallScreensShowEverything() {
        show(320); rule.waitForIdle()
        for (d in listOf("左", "右", "ミュート", "早送り")) rule.onNodeWithContentDescription(d).performScrollTo().fetchSemanticsNode().boundsInRoot.let { b -> assertTrue("$d cut off: $b", b.width > 40 && b.height > 40) }
    }

    /** What the TV draws, the camera code reads. */
    @Test fun qrCodeIsReadBack() {
        val t = ByteArray(16) { (it + 3).toByte() }; val text = PairLink.make("192.168.10.20", 40123, t, "リビングのテレビ")
        val b: Bitmap = qrBitmap(text, 480)!!; val w = 1280; val h = 720; val y = ByteArray(w * h) { 120 }
        for (i in 0 until b.width) for (j in 0 until b.height) y[(j + 100) * w + i + 300] = if (b.getPixel(i, j) and 0xFF > 127) -1 else 0
        val l = PairLink.parse(read(y, w, h, w).orEmpty())!!
        assertEquals("リビングのテレビ", l.name); assertTrue(t.contentEquals(l.token))
    }
}
