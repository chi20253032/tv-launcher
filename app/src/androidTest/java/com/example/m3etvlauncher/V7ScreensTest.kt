package com.example.m3etvlauncher

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.AppLanguage
import com.example.m3etvlauncher.core.Automation
import com.example.m3etvlauncher.core.DoKind
import com.example.m3etvlauncher.core.Lang
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.Route
import com.example.m3etvlauncher.core.Rule as AutoRule
import com.example.m3etvlauncher.core.RuleAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 7.0 on the real app: what is playing, automation, English, and labels for spoken feedback. */
@RunWith(AndroidJUnit4::class)
class V7ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private fun sh(c: String) = ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(c)).bufferedReader().readText()
    private fun settle(ms: Long = 1200) { rule.waitForIdle(); repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(100) }; rule.waitForIdle() }
    private fun waitFor(what: String, f: () -> Boolean) { repeat(100) { if (f()) return; Thread.sleep(100) }; throw AssertionError(what) }
    private fun shot(name: String) = instr.uiAutomation.takeScreenshot()?.let { b ->
        File(File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(b, 960, b.height * 960 / b.width, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
    private fun home() { runBlocking { App.instance.prefs.update { it.copy(onboardingDone = true) } }; rule.runOnUiThread { rule.activity.vm.replace(Route.Home) }; settle() }

    /** A real media session: its title shows on the home screen, and the pause button reaches it. */
    @Test fun nowPlayingShowsAndControls() {
        home()
        sh("cmd notification allow_listener ${ctx.packageName}/.service.NotificationService")
        var paused = false
        lateinit var s: MediaSession
        rule.runOnUiThread {
            s = MediaSession(ctx, "test")
            s.setCallback(object : MediaSession.Callback() { override fun onPause() { paused = true } })
            s.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Test Song").putString(MediaMetadata.METADATA_KEY_ARTIST, "Artist")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000).putBitmap(MediaMetadata.METADATA_KEY_ART, Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)).build())
            s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_NEXT).setState(PlaybackState.STATE_PLAYING, 30_000, 1f).build())
            s.isActive = true
        }
        try {
            waitFor("the session was not found") { NowPlaying.track.value?.title == "Test Song" }
            val t = NowPlaying.track.value!!
            assertTrue(t.playing && t.canNext && t.canSeek && !t.canPrev && t.positionNow() in 30_000..60_000)
            settle()
            rule.waitUntil(10_000) { rule.onAllNodesWithTag("now_playing").fetchSemanticsNodes().isNotEmpty() || run { settle(400); false } }
            settle()
            val card = rule.onAllNodesWithTag("now_playing").fetchSemanticsNodes().first().boundsInRoot
            assertTrue("the card is outside the screen: $card", card.top >= 0 && card.height > 60 && card.bottom <= ctx.resources.displayMetrics.heightPixels)
            shot("v7_now_playing")
            rule.runOnUiThread { NowPlaying.send(NowPlaying.Command.PlayPause) }
            waitFor("pause did not arrive") { paused }
        } finally { rule.runOnUiThread { s.release() } }
        waitFor("the card stayed after playback ended") { NowPlaying.track.value == null }
    }

    /** A rule does its actions and leaves a record; one that isn't due does nothing. */
    @Test fun automationRunsAndIsRecorded() {
        home()
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        am.setStreamVolume(3, 1, 0)
        val r = AutoRule(name = "test", actions = listOf(RuleAction(DoKind.Volume, "60"), RuleAction(DoKind.Eco, "on")))
        runBlocking { Automation.run(ctx, r) }
        assertEquals((am.getStreamMaxVolume(3) * 60 + 50) / 100, am.getStreamVolume(3))
        assertTrue(runBlocking { App.instance.prefs.current().ecoMode })
        assertEquals("test", Automation.log.value.first().name)
        val n = Automation.log.value.size
        val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.HOUR_OF_DAY, 3) }
        runBlocking {
            App.instance.prefs.update { it.copy(ecoMode = false, rules = listOf(r.copy(enabled = true, minute = c.get(java.util.Calendar.HOUR_OF_DAY) * 60))) }
            Automation.tick(App.instance)
        }
        assertEquals("a rule ran before its time", n, Automation.log.value.size)
        waitFor("no alarm was set") { "AUTOMATION" in sh("dumpsys alarm") }
        rule.runOnUiThread { rule.activity.vm.go(Route.Automation) }; settle(); shot("v7_automation")
        runBlocking { App.instance.prefs.update { it.copy(rules = emptyList()) } }
    }

    private val routes = listOf(Route.Home, Route.Search, Route.QuickSettings, Route.Inputs, Route.AllApps, Route.Profiles, Route.PowerMenu, Route.Settings, Route.Network, Route.Bluetooth, Route.Display, Route.Sound,
        Route.Apps, Route.Storage, Route.DateLanguage, Route.Accessibility, Route.Developer, Route.DeviceInfo, Route.LauncherSettings, Route.Keyboard, Route.HomeLayout, Route.Usage, Route.Remote, Route.Automation, Route.Guide, Route.UserWords, Route.History, Route.Learned, Route.Macros, Route.PanelSetup, Route.SelfCheck, Route.SmartHome, Route.ThemeSets)

    private fun nodes(m: SemanticsMatcher, merged: Boolean) = rule.onAllNodes(m, useUnmergedTree = !merged).fetchSemanticsNodes()
    private fun words(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
        n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    /** Everything that can be pressed says what it is. */
    @Test fun everythingPressableHasALabel() {
        home()
        val silent = mutableSetOf<String>()
        for (r in routes) {
            rule.runOnUiThread { rule.activity.vm.replace(Route.Home); if (r != Route.Home) rule.activity.vm.go(r) }; settle()
            nodes(hasClickAction(), true).filter { n -> words(n).all { it.isBlank() } }.forEach { n ->
                silent += "$r: ${n.config.getOrNull(SemanticsProperties.TestTag)} ${n.boundsInRoot}"
            }
        }
        Log.i("ScreensTest", "without a label: $silent")
        assertTrue("without a label:\n" + silent.joinToString("\n"), silent.isEmpty())
    }

    /** No Japanese is left on the screens in English. */
    @Test fun englishCoversTheScreens() {
        home()
        val made = AutoRule(name = "Night", days = setOf(2, 3), actions = listOf(RuleAction(DoKind.Volume, "10"), RuleAction(DoKind.Theme, "Dark")))
        runBlocking { App.instance.prefs.update { it.copy(language = AppLanguage.En, rules = listOf(made)) } }
        try {
            waitFor("English did not load") { Lang.english }
            val jp = Regex("[ぁ-んァ-ヶ一-龠]"); val left = mutableSetOf<String>()
            for (r in routes + Route.RuleEdit(made.id)) {
                rule.runOnUiThread { rule.activity.vm.replace(Route.Home); if (r != Route.Home) rule.activity.vm.go(r) }; settle()
                nodes(!isRoot(), false).flatMap(::words).filter { jp.containsMatchIn(it) && it !in setOf("日本語", "简体中文", "繁體中文") }.forEach { left += "$r: $it" }
                if (r in listOf(Route.Home, Route.Settings, Route.LauncherSettings, Route.Guide)) shot("v7_en_${r::class.simpleName}")
            }
            assertTrue("still Japanese:\n" + left.joinToString("\n"), left.isEmpty())
        } finally { runBlocking { App.instance.prefs.update { it.copy(language = AppLanguage.Auto, rules = emptyList()) } } }
    }
}
