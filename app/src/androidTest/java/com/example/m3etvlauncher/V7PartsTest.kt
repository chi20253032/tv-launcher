package com.example.m3etvlauncher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.Reminder
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.data.GuideChannel
import com.example.m3etvlauncher.data.GuideProgram
import com.example.m3etvlauncher.service.KbAction
import com.example.m3etvlauncher.service.KbMode
import com.example.m3etvlauncher.service.PhoneKeyboard
import com.example.m3etvlauncher.ui.components.NowPlayingCard
import com.example.m3etvlauncher.ui.screens.GuideGrid
import com.example.m3etvlauncher.ui.settings.TouchPad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V7PartsTest {
    @get:Rule val rule = createComposeRule()

    /** Straight steps for a slide, OK for a tap. */
    @Test fun touchPadSendsStepsAndOk() {
        val keys = mutableListOf<RemoteKey>()
        rule.setContent { Box(Modifier.requiredWidth(300.dp)) { TouchPad { keys += it } } }
        val pad = rule.onNodeWithTag("touch_pad")
        pad.performTouchInput { down(centerLeft + Offset(20f, 0f)); repeat(30) { moveBy(Offset((width - 40) / 30f, 0f)) }; up() }
        rule.waitForIdle()
        assertTrue("a slide to the right gave $keys", keys.size in 3..8 && keys.all { it == RemoteKey.Right })
        keys.clear(); pad.performTouchInput { down(center); up() }; rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertEquals(listOf(RemoteKey.Ok), keys)
    }

    @Test fun nowPlayingButtonsSendTheirCommands() {
        val got = mutableListOf<NowPlaying.Command>()
        val t = NowPlaying.Track("p", "Song", "Artist", null, true, 0, 60_000, 1f, android.os.SystemClock.elapsedRealtime(), true, true, true)
        rule.mainClock.autoAdvance = false
        rule.setContent { NowPlayingCard(t) { got += it } }
        rule.mainClock.advanceTimeBy(500)
        listOf("前へ", "10 秒戻す", "一時停止", "10 秒進める", "次へ").forEach { rule.onNodeWithContentDescription(it).performClick(); rule.mainClock.advanceTimeBy(100) }
        assertEquals(listOf(NowPlaying.Command.Previous, NowPlaying.Command.Back10, NowPlaying.Command.PlayPause, NowPlaying.Command.Forward10, NowPlaying.Command.Next), got)
    }

    /** The permission "grant all" asks for can really be granted, as Shizuku does it. */
    @androidx.test.filters.SdkSuppress(minSdkVersion = 31)
    @Test fun tvListingsPermissionCanBeGranted() {
        val ins = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation(); val ctx = ins.targetContext
        fun read(f: android.os.ParcelFileDescriptor) = android.os.ParcelFileDescriptor.AutoCloseInputStream(f).bufferedReader().readText().trim()
        fun sh(cmd: String): String { val f = ins.uiAutomation.executeShellCommandRwe(cmd); f[1].close(); return (read(f[0]) + " " + read(f[2])).trim().also { android.util.Log.i("ScreensTest", "TVPERM $cmd => ${it.take(600)}") } }
        fun level(n: String) = runCatching { ctx.packageManager.getPermissionInfo(n, 0).let { "${it.packageName} ${it.protection}" } }.getOrDefault("unknown")
        val old = "com.android.providers.tv.permission.READ_EPG_DATA"; val new = com.example.m3etvlauncher.core.Privileges.TV_LISTINGS
        android.util.Log.i("ScreensTest", "TVPERM old=${level(old)} new=${level(new)}")
        sh("pm grant ${ctx.packageName} $old")
        org.junit.Assume.assumeTrue(com.example.m3etvlauncher.core.Privileges.hasTvListings(ctx))
        assertEquals("", sh("pm grant ${ctx.packageName} $new"))
        assertEquals(android.content.pm.PackageManager.PERMISSION_GRANTED, ctx.checkSelfPermission(new))
        // What a channel of another app looks like to us; only written down.
        sh("content insert --uri content://android.media.tv/channel --bind input_id:s:com.other/.In --bind type:s:TYPE_OTHER --bind display_name:s:PermTest --bind display_number:s:9")
        sh("content query --uri content://android.media.tv/channel --projection _id:package_name:display_name:searchable")
        android.util.Log.i("ScreensTest", "TVPERM direct=" + runCatching { ctx.contentResolver.query(android.net.Uri.parse("content://android.media.tv/channel"), arrayOf("display_name"), null, null, null)?.use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } } })
        sh("content delete --uri content://android.media.tv/channel --where display_name='PermTest'")
    }

    /** Programmes are as wide as they are long, and a later one can be set as a reminder. */
    @Test fun guideShowsTimesAndReminds() {
        val h = 3_600_000L; val from = System.currentTimeMillis().let { it - it % 1_800_000 }
        val ch = GuideChannel(1, "in", "011", "テスト局", listOf(GuideProgram("ニュースA", "", from, from + h), GuideProgram("ドラマB", "説明", from + h, from + h * 3 / 2)))
        val asked = mutableListOf<GuideProgram>(); var watched: GuideChannel? = null
        rule.mainClock.autoAdvance = false
        rule.setContent { GuideGrid(listOf(ch), from, from + 2 * h, emptyList<Reminder>(), {}, { watched = it }, { _, p -> asked += p }) }
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("テスト局").assertExists()
        rule.onNodeWithText("ドラマB").performClick(); rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("始まる前に知らせる").performClick(); rule.mainClock.advanceTimeBy(1000)
        assertEquals(listOf("ドラマB"), asked.map { it.title })
        rule.onNodeWithText("ニュースA").performClick(); rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("このチャンネルを見る").performClick(); rule.mainClock.advanceTimeBy(1000)
        assertEquals(1L, watched?.id)
    }

    @Test fun keyboardToolsEmojiClipsAndOneHand() {
        val got = mutableListOf<KbAction>()
        val mode = androidx.compose.runtime.mutableStateOf(KbMode.Abc); val side = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent { Box(Modifier.requiredWidth(360.dp)) { PhoneKeyboard(mode.value, false, false, emptyList(), {}, side = side.value, clips = listOf("コピーA")) { got += it } } }
        listOf("絵文字", "コピー履歴", "片手用に寄せる").forEach { rule.onNodeWithContentDescription(it).performClick() }
        assertEquals(listOf(KbAction.Mode(KbMode.Emoji), KbAction.Mode(KbMode.Clip), KbAction.Side), got.toList())
        val full = rule.onNodeWithTag("keys").getUnclippedBoundsInRoot().width
        mode.value = KbMode.Emoji; rule.waitForIdle(); rule.onNodeWithText("😃").performClick()
        assertEquals(KbAction.Text("😃"), got.last())
        mode.value = KbMode.Clip; rule.waitForIdle(); rule.onNodeWithText("コピーA").performClick(); assertEquals(KbAction.Text("コピーA"), got.last())
        mode.value = KbMode.Kana; side.value = 1; rule.waitForIdle()
        assertTrue(rule.onNodeWithTag("keys").getUnclippedBoundsInRoot().width < full)
    }
}
