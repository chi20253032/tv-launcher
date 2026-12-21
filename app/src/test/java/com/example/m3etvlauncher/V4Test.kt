package com.example.m3etvlauncher

import com.example.m3etvlauncher.data.stacks
import com.example.m3etvlauncher.core.FullCompile
import com.example.m3etvlauncher.data.scheduledFor
import com.example.m3etvlauncher.core.UpdateCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V4Test {
    @Test fun versions() {
        assertTrue(UpdateCheck.isNewer("4.0.0", "3.7.0"))
        assertTrue(UpdateCheck.isNewer("3.10.0", "3.9.2"))
        assertFalse(UpdateCheck.isNewer("3.7.0", "3.7.0"))
        assertFalse(UpdateCheck.isNewer("3.6.9", "3.7.0"))
        assertFalse(UpdateCheck.isNewer("3.7.0-beta.3", "3.7.0"))
    }
    @Test fun compileStatus() {
        assertEquals("speed", FullCompile.parse("      arm64: [status=speed] [reason=cmdline]"))
        assertEquals("speed-profile", FullCompile.parse("x86_64: [status=speed-profile] [reason=install-dm]"))
        assertEquals(null, FullCompile.parse("nothing here"))
        assertEquals("verify", FullCompile.parse("arm64: [status=speed] [reason=cmdline]\n  arm: [status=verify] [reason=install]"))
    }
}

class ScheduleTest {
    private fun p(f: Int, t: Int) = com.example.m3etvlauncher.data.Profile(name = "x", autoFrom = f, autoTo = t)
    @org.junit.Test fun dayAndNight() {
        val l = listOf(p(6, 18))
        org.junit.Assert.assertNotNull(l.scheduledFor(10))
        org.junit.Assert.assertNull(l.scheduledFor(20))
        val n = listOf(p(22, 7))
        org.junit.Assert.assertNotNull(n.let { it.scheduledFor(2) })
        org.junit.Assert.assertNull(listOf(p(-1, -1)).let { it.scheduledFor(2) })
    }
}

class MigrateTest {
    @org.junit.Test fun widgetsRowHiddenForUpgraders() {
        val old = com.example.m3etvlauncher.data.Prefs(homeRows = listOf(com.example.m3etvlauncher.data.RowSetting(com.example.m3etvlauncher.data.HomeRow.Favorites)))
        val m = com.example.m3etvlauncher.data.migrate(old)
        org.junit.Assert.assertEquals(com.example.m3etvlauncher.data.SCHEMA, m.schema)
        org.junit.Assert.assertFalse(m.homeRows.first { it.row == com.example.m3etvlauncher.data.HomeRow.Widgets }.visible)
    }
}

class V41Test {
    @org.junit.Test fun weekdays() {
        val p = com.example.m3etvlauncher.data.Profile(name = "x", autoFrom = 9, autoTo = 17, autoDays = setOf(2, 3, 4, 5, 6))
        org.junit.Assert.assertNotNull(listOf(p).scheduledFor(10, 2))
        org.junit.Assert.assertNull(listOf(p).scheduledFor(10, 1))
    }
    @org.junit.Test fun crashesGrouped() {
        val f = java.io.File("a")
        val g = com.example.m3etvlauncher.core.CrashLog.group(listOf(
            f to "time: 1\n\njava.lang.IllegalStateException: x\n at a", f to "time: 2\n\njava.lang.IllegalStateException: x\n at b",
            f to "time: 3\n\njava.lang.NullPointerException\n at c"))
        org.junit.Assert.assertEquals(2, g.size); org.junit.Assert.assertEquals(2, g.first().count)
    }
}

class FullCompileSectionTest {
    @org.junit.Test fun onlyOwnPackage() {
        val dump = "Dexopt state:\n  [com.other]\n    path: /a\n      arm64: [status=verify]\n  [com.example.m3etvlauncher]\n    path: /b\n      arm64: [status=speed] [reason=cmdline]\n  [com.third]\n      arm64: [status=quicken]\n"
        val sec = com.example.m3etvlauncher.core.FullCompile.section(dump, "com.example.m3etvlauncher")!!
        org.junit.Assert.assertEquals("speed", com.example.m3etvlauncher.core.FullCompile.parse(sec))
    }
}

class UnitsTest {
    @org.junit.Test fun converts() {
        val u = com.example.m3etvlauncher.core.Units
        org.junit.Assert.assertEquals("10 km = 6.2137 mi", u.convert("10 km mi"))
        org.junit.Assert.assertEquals("100 f = 37.7778 c", u.convert("100 f c"))
        org.junit.Assert.assertEquals("5 インチ = 12.7 cm", u.convert("5インチ cm"))
        org.junit.Assert.assertNull(u.convert("10 km kg"))
        org.junit.Assert.assertNull(u.convert("hello"))
    }
}

class VoiceDeviceTest {
    @org.junit.Test fun device() {
        val v = com.example.m3etvlauncher.core.VoiceCommands
        val apps = listOf("com.google.android.youtube" to "YouTube")
        org.junit.Assert.assertEquals(com.example.m3etvlauncher.core.VoiceCommands.Command.Volume(percent = 20), v.parse("音量を20にして", apps))
        org.junit.Assert.assertEquals(com.example.m3etvlauncher.core.VoiceCommands.Command.Volume(step = 1), v.parse("音量を上げて", apps))
        org.junit.Assert.assertEquals(com.example.m3etvlauncher.core.VoiceCommands.Command.Mute(true), v.parse("ミュートして", apps))
        org.junit.Assert.assertEquals("svc wifi disable", (v.parse("Wi-Fiを切って", apps) as com.example.m3etvlauncher.core.VoiceCommands.Command.Shell).cmd)
        org.junit.Assert.assertEquals(com.example.m3etvlauncher.core.VoiceCommands.Command.Open("com.google.android.youtube"), v.parse("YouTubeを開いて", apps))
    }
}

class KidsBonusTest {
    @org.junit.Test fun bonus() {
        val p = com.example.m3etvlauncher.data.Profile(name = "k", kids = true, dailyLimitMin = 60)
        org.junit.Assert.assertEquals(60, p.limitToday())
        org.junit.Assert.assertEquals(90, p.withBonus(15).withBonus(15).limitToday())
        org.junit.Assert.assertEquals(60, p.copy(bonusDay = 1, bonusMin = 30).limitToday())
    }
}

class ThemeShareTest {
    @org.junit.Test fun roundTrip() {
        val T = com.example.m3etvlauncher.core.ThemeShare
        val p = com.example.m3etvlauncher.data.Prefs(customSeed = 0x112233, iconPack = "builtin:cookie", iconStyle = "mono", appIcons = mapOf("a" to "builtin:gem", "b" to "file:1"))
        val back = T.apply(com.example.m3etvlauncher.data.Prefs(), "M3E-THEME " + T.export(p))!!
        org.junit.Assert.assertEquals(0x112233, back.customSeed)
        org.junit.Assert.assertEquals("builtin:cookie", back.iconPack)
        org.junit.Assert.assertEquals(mapOf("a" to "builtin:gem"), back.appIcons)
        org.junit.Assert.assertNull(T.apply(com.example.m3etvlauncher.data.Prefs(), "hello"))
    }
}

class WidgetStackTest {
    @org.junit.Test fun groups() {
        val l = listOf(com.example.m3etvlauncher.data.PhoneWidget(1), com.example.m3etvlauncher.data.PhoneWidget(2, stacked = true), com.example.m3etvlauncher.data.PhoneWidget(3))
        val g = l.stacks()
        org.junit.Assert.assertEquals(listOf(listOf(1, 2), listOf(3)), g.map { s -> s.map { it.id } })
    }
}

class KanaTest {
    private val k = com.example.m3etvlauncher.core.Kana
    @org.junit.Test fun marks() {
        org.junit.Assert.assertEquals('が', k.voice('か'))
        org.junit.Assert.assertEquals('ば', k.voice('は'))
        org.junit.Assert.assertEquals('ぱ', k.voice('ば'))
        org.junit.Assert.assertEquals('は', k.voice('ぱ'))
        org.junit.Assert.assertEquals('づ', k.voice('つ'))
        org.junit.Assert.assertEquals('つ', k.voice('づ'))
        org.junit.Assert.assertNull(k.voice('ん'))
    }
    @org.junit.Test fun smallKeyCyclesBackToTheStart() {
        for (c in "かはうつやわ") { var x = c; repeat(3) { x = k.cycle(x)!!; if (x == c) return@repeat }; generateSequence(c) { k.cycle(it) }.take(7).toList().let { org.junit.Assert.assertEquals(c, it[6]) } }
    }
}

class HomeIsNeverTakenTest {
    /** An update once made this the default home for people who had not chosen it. */
    @org.junit.Test fun compilingWhenNotHomeLeavesTheHomeAlone() {
        val c = FullCompile.script("com.example.m3etvlauncher", null)
        org.junit.Assert.assertFalse(c, "home" in c.lowercase() || "role" in c)
    }
    @org.junit.Test fun compilingAsHomePutsUsBackInTheSameCommand() {
        val c = FullCompile.script("com.example.m3etvlauncher", "a.b/.C").split("; ")
        org.junit.Assert.assertEquals("cmd package set-home-activity --user 0 a.b/.C", c.first())
        org.junit.Assert.assertTrue(c[c.size - 2].endsWith("com.example.m3etvlauncher/com.example.m3etvlauncher.MainActivity"))
    }
}
