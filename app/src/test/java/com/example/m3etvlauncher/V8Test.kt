package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.ButtonPress
import com.example.m3etvlauncher.core.LaunchStats
import com.example.m3etvlauncher.core.SmartHome
import com.example.m3etvlauncher.core.VoiceCommands
import com.example.m3etvlauncher.core.isProtected
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.core.remote.PhoneButton
import com.example.m3etvlauncher.core.remote.RemoteLayout
import com.example.m3etvlauncher.core.remote.safeName
import com.example.m3etvlauncher.data.Guide
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.data.LearnedButton
import com.example.m3etvlauncher.ui.home.Sky
import com.example.m3etvlauncher.ui.screensaver.isMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class V8Test {
    private class Clock { val waiting = mutableListOf<Triple<Long, () -> Unit, BooleanArray>>(); var now = 0L
        fun later(ms: Long, f: () -> Unit): () -> Unit { val off = BooleanArray(1); waiting += Triple(now + ms, f, off); return { off[0] = true } }
        fun pass(ms: Long) { now += ms; waiting.filter { it.first <= now }.also { waiting.removeAll(it) }.forEach { if (!it.third[0]) it.second() } } }

    @Test fun buttonPressesAreToldApart() {
        val c = Clock(); val got = mutableListOf<KeyAction>(); val p = ButtonPress(c::later) { got += it.action }
        fun did(f: () -> Unit): List<KeyAction> { got.clear(); f(); return got.toList() }
        val all = LearnedButton("k1", "x", press = KeyBinding(KeyAction.Guide), long = KeyBinding(KeyAction.Mute), double = KeyBinding(KeyAction.SidePanel))
        fun tap(b: LearnedButton) { p.down(b); c.pass(60); p.up(b, null) }
        assertEquals(listOf(KeyAction.Guide), did { tap(all); c.pass(400) })
        assertEquals(listOf(KeyAction.SidePanel), did { tap(all); c.pass(100); tap(all); c.pass(400) })
        assertEquals(listOf(KeyAction.Mute), did { p.down(all); c.pass(700); p.up(all, null); c.pass(400) })
        // Nothing to wait for: at once. Nothing bound: what the button always did.
        assertEquals(listOf(KeyAction.Guide), did { tap(all.copy(double = KeyBinding())) })
        assertEquals(listOf(KeyAction.Original), did { tap(LearnedButton("k1", "x", long = KeyBinding(KeyAction.Mute))) })
        // Per app.
        val per = LearnedButton("k1", "x", press = KeyBinding(KeyAction.Guide), perApp = mapOf("a" to KeyBinding(KeyAction.Mute)))
        assertEquals(listOf(KeyAction.Mute), did { p.down(per); p.up(per, "a") })
    }

    @Test fun neededButtonsCanNotBeTaught() { for (k in listOf(3, 4, 19, 20, 21, 22, 23, 26, 66)) assertTrue("k$k", isProtected("k$k")); assertFalse(isProtected("k172")); assertFalse(isProtected("s400")) }

    @Test fun pairLinksOnlyPointInside() {
        val t = ByteArray(16) { (it * 7).toByte() }; val l = PairLink.parse(PairLink.make("192.168.1.5", 4000, t, "居間 & TV"))!!
        assertEquals("192.168.1.5", l.host); assertEquals(4000, l.port); assertTrue(t.contentEquals(l.token)); assertEquals("居間 & TV", l.name)
        for (bad in listOf(PairLink.make("8.8.8.8", 4000, t, "x"), PairLink.make("evil.example", 4000, t, "x"), PairLink.make("192.168.1.5", 0, t, "x"), PairLink.make("192.168.1.5", 4000, ByteArray(4), "x"), "https://example.com", "m3etv://pair?", ""))
            assertNull(bad, PairLink.parse(bad))
    }

    @Test fun sentFileNamesStayInTheirFolder() {
        assertEquals("passwd", safeName("../../etc/passwd")); assertEquals("a.txt", safeName("C:\\x\\a.txt")); assertEquals("file", safeName("..")); assertEquals("file", safeName("")); assertEquals("bashrc", safeName(".bashrc"))
        assertEquals("写真 1.jpg", safeName("写真 1.jpg")); assertTrue(safeName("a".repeat(500) + ".mp4").let { it.length <= 120 && it.endsWith(".mp4") })
    }

    @Test fun smartHomeReadsStatesAndAddresses() {
        val l = SmartHome.parse("""[{"entity_id":"light.a","state":"on","attributes":{"friendly_name":"居間"}},{"entity_id":"sensor.x","state":"3"},{"entity_id":"scene.b","state":"unknown","attributes":{}}]""")
        assertEquals(listOf("light.a", "scene.b"), l.map { it.id }); assertEquals("居間", l[0].name); assertTrue(l[0].on && l[1].oneShot)
        assertEquals("http://192.168.1.5:8123", SmartHome.cleanUrl("192.168.1.5:8123/")); assertEquals("https://ha.example", SmartHome.cleanUrl("https://ha.example/lovelace"))
        assertNull(SmartHome.cleanUrl("ftp://a")); assertNull(SmartHome.cleanUrl("http://me:pw@a")); assertNull(SmartHome.cleanUrl(""))
    }

    @Test fun channelsWithoutTheBrowsableMarkStillCount() {
        val a = mapOf("_id" to "1", "browsable" to "1"); val b = mapOf("_id" to "2", "browsable" to "0")
        assertEquals(listOf(a), Guide.usable(listOf(a, b))); assertEquals(listOf(b), Guide.usable(listOf(b))); assertTrue(Guide.usable(emptyList()).isEmpty())
        // An app's channel with the mark must not hide the broadcast ones without it.
        val app = mapOf("_id" to "9", "browsable" to "1", "type" to "TYPE_OTHER"); val nhk = mapOf("_id" to "1", "browsable" to "0", "type" to "TYPE_ISDB_T")
        assertEquals(listOf(nhk, app), Guide.usable(listOf(app, nhk))); assertFalse(Guide.onAir(app)); assertTrue(Guide.onAir(nhk))
    }

    @Test fun severalVoiceCommandsInOneSentence() {
        val apps = listOf("yt" to "YouTube", "nf" to "Netflix")
        assertEquals(1, VoiceCommands.parseAll("YouTubeを開いて", apps).size)
        assertEquals(2, VoiceCommands.parseAll("音量を上げて、YouTubeを開いて", apps).size)
    }

    @Test fun habitsNeedManyOpeningsAtOneHour() {
        assertEquals(listOf(LaunchStats.Habit("a", 20, 12)), LaunchStats.habits(listOf("a@20" to 12, "a@9" to 3, "b@8" to 9, "c@7" to 11, "c@8" to 11, "c@9" to 11)))
    }

    @Test fun memoriesAreFromThisWeekInOtherYears() {
        fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis
        assertTrue(isMemory(at(2024, 5, 11), at(2026, 5, 10))); assertFalse(isMemory(at(2026, 5, 10), at(2026, 5, 10))); assertFalse(isMemory(at(2024, 6, 1), at(2026, 5, 10))); assertTrue(isMemory(at(2024, 12, 31), at(2026, 1, 1)))
    }

    @Test fun skyFollowsTheHour() { assertEquals(0f, Sky.light(2f)); assertEquals(1f, Sky.light(12f)); assertEquals(0.5f, Sky.light(6f)); assertEquals(0.5f, Sky.light(18f)); assertEquals(0f, Sky.light(23f)) }

    @Test fun phoneButtonsAreAllUnderstood() {
        for (b in PhoneButton.entries) { val r = b.request(); if (r.op == "action") assertNotNull(b.name, KeyAction.entries.firstOrNull { it.name == r.value }) else assertNotNull(b.name, b.key) }
        val l = RemoteLayout(perApp = mapOf("x" to listOf(PhoneButton.Red)))
        assertEquals(listOf(PhoneButton.Red), l.buttonsIn("x")); assertEquals(PhoneButton.DEFAULT, l.buttonsIn("y"))
    }
}
