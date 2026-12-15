package com.example.m3etvlauncher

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
