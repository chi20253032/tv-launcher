package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.LaunchStats
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchStatsTest {
    @Test fun thisHourWinsOverOtherTimes() {
        val c = listOf("news@7" to 10, "game@21" to 30, "mail@8" to 4)
        assertEquals(listOf("news", "mail", "game"), LaunchStats.rank(c, 7))
        assertEquals("game", LaunchStats.rank(c, 21).first())
        assertEquals("game", LaunchStats.rank(c, 22).first())   // an hour off still counts
    }
}
