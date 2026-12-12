package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.Backup
import com.example.m3etvlauncher.data.HomeRow
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.Profile
import com.example.m3etvlauncher.data.RowSetting
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.data.Weather
import org.junit.Assert.assertEquals
import org.junit.Test

class PrefsTest {
    @Test fun backupRoundTrip() {
        val p = Prefs(
            profiles = listOf(Profile(id = "default", name = "メイン", favorites = listOf("a", "b")), Profile(id = "k", name = "子", kids = true, allowed = setOf("a"), dailyLimitMin = 60)),
            themeSeed = ThemeSeed.Ocean,
            homeRows = listOf(RowSetting(HomeRow.TvApps), RowSetting(HomeRow.Favorites, visible = false)),
        )
        assertEquals(p, Backup.decode(Backup.encode(p)))
    }

    @Test fun decodeIgnoresUnknownFieldsAndFillsDefaults() {
        val p = Backup.decode("""{"currentProfileId":"default","someFutureField":42}""")
        assertEquals("default", p.profile.id)
        assertEquals(HomeRow.entries.size, p.rows.size)
    }

    @Test fun rows_appendsRowsMissingFromOldSaves() {
        val p = Prefs(homeRows = listOf(RowSetting(HomeRow.OtherApps), RowSetting(HomeRow.Favorites)))
        assertEquals(HomeRow.OtherApps, p.rows.first().row)
        assertEquals(HomeRow.entries.toSet(), p.rows.map { it.row }.toSet())
    }

    @Test fun profileFallsBackToFirst() {
        assertEquals("default", Prefs(currentProfileId = "missing").profile.id)
    }

    @Test fun weatherCodes() {
        assertEquals("快晴", Weather(20.0, 0, 25.0, 15.0).label)
        assertEquals("雨", Weather(20.0, 61, 25.0, 15.0).label)
        assertEquals("雪", Weather(0.0, 73, 1.0, -3.0).label)
    }
}
