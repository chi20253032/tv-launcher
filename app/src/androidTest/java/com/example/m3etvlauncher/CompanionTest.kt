package com.example.m3etvlauncher

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.DeviceKind
import com.example.m3etvlauncher.core.PhoneHome
import com.example.m3etvlauncher.core.remote.Ask
import com.example.m3etvlauncher.core.remote.KidsInfo
import com.example.m3etvlauncher.core.remote.Named
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteLayout
import com.example.m3etvlauncher.core.remote.RemoteLayoutStore
import com.example.m3etvlauncher.core.remote.RemoteProtocol
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Reply
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvField
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.core.remote.remoteJson
import com.example.m3etvlauncher.ui.companion.Tab
import kotlinx.serialization.builtins.ListSerializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** The app on phones and tablets, against a TV made of the real protocol in this process. */
@RunWith(AndroidJUnit4::class)
class CompanionTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instr = InstrumentationRegistry.getInstrumentation(); private val ctx = instr.targetContext

    private class Tv : RemoteProtocol.Host {
        override val id = "tv-test"; override val name = "リビング"; override var pairing = true
        val peers = CopyOnWriteArrayList<Peer>(); val got = CopyOnWriteArrayList<Request>()
        @Volatile var info = TvInfo(1, "8.0.0", "a.b", "動画アプリ", volume = 5, maxVolume = 15, shizuku = true, parent = true, kids = KidsInfo("はなこ", 58, 60), ask = Ask(7, "はなこ", 30))
        @Volatile var token: ByteArray? = null
        val server = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        init { thread(isDaemon = true) { while (true) { val s = runCatching { server.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { RemoteProtocol.serve(s, this) } } } } }
        override fun peer(id: String) = peers.firstOrNull { it.id == id }
        override fun allow(name: String, code: String) = true
        override fun paired(p: Peer) { peers += p }
        override fun qrToken() = token
        override fun handle(p: Peer, r: Request): Reply {
            if (r.op != "state" && r.op != "now" && r.op != "art") got += r
            return when (r.op) {
                "state" -> { repeat(50) { if (r.value == info.seq.toString()) Thread.sleep(100) }; Reply(true, remoteJson.encodeToString(TvInfo.serializer(), info)) }
                "apps" -> Reply(true, remoteJson.encodeToString(ListSerializer(Named.serializer()), listOf(Named("a.b", "動画アプリ"), Named("c.d", "音楽アプリ"))))
                "guide" -> Reply(true, "[]")
                "now" -> Reply(true, "")
                else -> Reply(true)
            }
        }
    }
    private val tv = Tv()

    private fun shot(name: String) = instr.uiAutomation.takeScreenshot()?.let { b -> val w = if (b.width > b.height) 960 else 540
        File(File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }, "$name.jpg").outputStream().use { Bitmap.createScaledBitmap(b, w, b.height * w / b.width, true).compress(Bitmap.CompressFormat.JPEG, 75, it) } }
    private fun has(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(what: String, f: () -> Boolean) { repeat(150) { if (runCatching(f).getOrDefault(false)) return; Thread.sleep(100) }; shot("companion_failed"); throw AssertionError(what) }

    @Before fun setUp() {
        assumeFalse("only on phones and tablets", DeviceKind.isTv(ctx))
        RemoteStore.update(ctx) { it.copy(tvs = emptyList(), current = "") }; RemoteLayoutStore.update(ctx) { RemoteLayout() }
        ctx.getSharedPreferences("companion", 0).edit().putBoolean("home_told", true).commit()
    }
    @After fun off() { runCatching { tv.server.close() }; if (!DeviceKind.isTv(ctx)) RemoteStore.update(ctx) { it.copy(tvs = emptyList(), current = "") } }

    private fun pairNow() { tv.token = ByteArray(16) { 5 }
        val p = RemoteProtocol.pairByQr(java.net.Socket("127.0.0.1", tv.server.localPort), RemoteStore.get(ctx).id, "Phone", ByteArray(16) { 5 })
        RemoteStore.update(ctx) { it.copy(tvs = listOf(p), current = p.id) } }

    /** Not a home any more: the phone keeps the one it has, and our icon opens the companion. */
    @Test fun givesTheHomeBack() {
        ActivityScenario.launch(CompanionActivity::class.java).use { waitFor("the home was not released") { !PhoneHome.isOurs(ctx) } }
        val home = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        assertTrue("no home is left: $home", home != null && home != ctx.packageName)
        assertEquals(CompanionActivity::class.java.name, ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.component?.className)
    }

    @Test fun pairsAndControls() {
        ActivityScenario.launch(CompanionActivity::class.java).use { sc ->
            waitFor("the pairing screen did not open") { has("pair") }; shot("companion_pair")
            tv.token = ByteArray(16) { 9 }
            sc.onActivity { it.model.pair(PairLink("127.0.0.1", tv.server.localPort, ByteArray(16) { 9 }, "リビング")) }
            waitFor("the remote did not open") { has("remote") }
            waitFor("not connected") { rule.onAllNodesWithText("表示中: 動画アプリ").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("決定").performScrollTo().performTouchInput { down(center); up() }
            waitFor("the key did not arrive: ${tv.got}") { Request("key", "Ok") in tv.got }
            waitFor("the child's request is not shown") { has("ask") }
            shot("companion_remote")
            rule.onAllNodesWithText("30 分のばす")[0].performScrollTo().performClick()
            waitFor("the answer did not arrive: ${tv.got}") { Request("grant", "30") in tv.got }
            // A field opens on the TV: the phone shows its text at once.
            tv.info = tv.info.copy(seq = 2, ask = null, field = TvField(true, "ねこ", "検索"))
            waitFor("the TV's text is not shown") { rule.onAllNodesWithText("ねこ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun everyTabOpensOnThisScreen() {
        pairNow()
        ActivityScenario.launch(CompanionActivity::class.java).use {
            waitFor("the remote did not open") { has("remote") }
            val wide = ctx.resources.configuration.screenWidthDp >= 840
            assertEquals("the layout for a wide screen", wide, has("wide"))
            for (t in Tab.entries) {
                if (wide && t == Tab.Remote) continue
                rule.onNodeWithTag("tab_${t.name}").performClick(); rule.waitForIdle()
                if (t == Tab.Apps) { waitFor("no apps") { rule.onAllNodesWithText("音楽アプリ").fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithText("音楽アプリ").performClick(); waitFor("not started: ${tv.got}") { Request("launch", "c.d") in tv.got } }
                Thread.sleep(300); shot("companion_${t.name}")
                if (wide) assertTrue("the remote stays beside it", has("remote"))
            }
        }
    }

    @Test fun saysWhyAndReconnects() {
        pairNow(); val port = tv.server.localPort; tv.server.close()
        ActivityScenario.launch(CompanionActivity::class.java).use {
            waitFor("no reason is shown") { has("trouble") }; shot("companion_trouble")
            val again = Tv().also { n -> n.peers += tv.peers }
            RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.map { p -> p.copy(port = again.server.localPort) }) }
            assertFalse(again.server.localPort == port && again.server.isClosed)
            waitFor("did not reconnect") { !has("trouble") }
            again.server.close()
        }
    }
}
