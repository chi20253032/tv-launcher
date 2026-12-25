package com.example.m3etvlauncher

import com.example.m3etvlauncher.ui.phone.drawerSection
import com.example.m3etvlauncher.data.HomeRow as H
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
        assertEquals(Backup.sanitize(p, true), Backup.decode(Backup.encode(p)))
    }

    @Test fun backupLeavesOutSecretsUnlessAsked_andRestoreKeepsCurrentOnes() {
        val p = Prefs(pin = "1234", tmdbKey = "key", history = listOf())
        val e = Backup.decodeEnvelope(Backup.encode(p, includeSecrets = false))
        assertEquals("", e.prefs.pin); assertEquals("", e.prefs.tmdbKey)
        val restored = Backup.merge(Prefs(pin = "9999", tmdbKey = "mine"), e)
        assertEquals("9999", restored.pin); assertEquals("mine", restored.tmdbKey)
        assertEquals(true, restored.onboardingDone)
        val withSecrets = Backup.merge(Prefs(), Backup.decodeEnvelope(Backup.encode(p, includeSecrets = true)))
        assertEquals("1234", withSecrets.pin)
    }

    @Test fun oldBareBackupsStillLoad() {
        val e = Backup.decodeEnvelope("""{"currentProfileId":"default","weatherCity":"大阪"}""")
        assertEquals("大阪", e.prefs.weatherCity)
    }

    @Test fun decodeIgnoresUnknownFieldsAndFillsDefaults() {
        val p = Backup.decode("""{"currentProfileId":"default","someFutureField":42}""")
        assertEquals("default", p.profile.id)
        assertEquals(HomeRow.entries.size, p.rows.size)
    }

    @Test fun rows_appendsRowsMissingFromOldSaves() {
        val p = Prefs(homeRows = listOf(RowSetting(HomeRow.OtherApps), RowSetting(HomeRow.Favorites)))
        assertEquals(listOf(HomeRow.NowPlaying, HomeRow.OtherApps), p.rows.take(2).map { it.row })   // the playing card on top, the saved order after it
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

    @Test fun bedtimeWindow_wrapsPastMidnight() {
        val p = Prefs(kidsBedStart = 21, kidsBedEnd = 7)
        assertEquals(true, p.inBedtime(21)); assertEquals(true, p.inBedtime(23)); assertEquals(true, p.inBedtime(0)); assertEquals(true, p.inBedtime(6))
        assertEquals(false, p.inBedtime(7)); assertEquals(false, p.inBedtime(20)); assertEquals(false, p.inBedtime(12))
    }

    @Test fun bedtimeWindow_sameDayAndOff() {
        val p = Prefs(kidsBedStart = 13, kidsBedEnd = 15)
        assertEquals(true, p.inBedtime(14)); assertEquals(false, p.inBedtime(15)); assertEquals(false, p.inBedtime(12))
        assertEquals(false, Prefs().inBedtime(22))
        assertEquals(false, Prefs(kidsBedStart = 5, kidsBedEnd = 5).inBedtime(5))
    }

    @Test fun ecoMode_isManualAndPerItem() {
        val off = Prefs()
        assertEquals(false, off.noBlur || off.noVideo || off.calmMotion || off.slowRefresh)
        val on = Prefs(ecoMode = true, ecoVideo = false)
        assertEquals(true, on.noBlur); assertEquals(false, on.noVideo); assertEquals(true, on.calmMotion); assertEquals(true, on.slowRefresh)
    }

    @Test fun newSettingsSurviveBackup() {
        val p = Prefs(ecoMode = true, ssIntervalSec = 30, ssClock = false, kidsBedStart = 21, kidsBedEnd = 7, searchHistory = listOf("a"), keepServices = true)
        val r = Backup.decode(Backup.encode(p))
        assertEquals(p.ecoMode, r.ecoMode); assertEquals(30, r.ssIntervalSec); assertEquals(false, r.ssClock)
        assertEquals(21, r.kidsBedStart); assertEquals(listOf("a"), r.searchHistory); assertEquals(true, r.keepServices)
    }

    @Test fun appOrder_sortsKnownFirstAndKeepsTheRest() {
        val apps = listOf("a", "b", "c", "d")
        assertEquals(apps, com.example.m3etvlauncher.data.orderBy(apps, emptyList()) { it })
        assertEquals(listOf("c", "a", "b", "d"), com.example.m3etvlauncher.data.orderBy(apps, listOf("c", "a", "x")) { it })
    }

    @Test fun moveInOrder_clampsAtEnds() {
        val v = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), com.example.m3etvlauncher.data.moveInOrder(v, "b", -1))
        assertEquals(v, com.example.m3etvlauncher.data.moveInOrder(v, "a", -1))
        assertEquals(listOf("a", "c", "b"), com.example.m3etvlauncher.data.moveInOrder(v, "b", 5))
        assertEquals(v, com.example.m3etvlauncher.data.moveInOrder(v, "zz", 1))
    }

    @Test fun qrBackup_roundTripsWithoutSecrets() {
        val p = Prefs(weatherCity = "那覇", pin = "1234", tmdbKey = "k", cardSize = com.example.m3etvlauncher.data.CardSize.Small,
            keyBindings = mapOf("RED" to com.example.m3etvlauncher.data.KeyBinding(com.example.m3etvlauncher.data.KeyAction.Search)),
            profiles = listOf(com.example.m3etvlauncher.data.Profile(id = "default", name = "メイン",
                folders = listOf(com.example.m3etvlauncher.data.AppFolder(name = "映画", apps = listOf("x"))), appOrder = listOf("y"))))
        val code = Backup.compact(p)
        assertEquals(true, code.startsWith(Backup.QR_PREFIX))
        val e = Backup.fromCompact(code)!!
        assertEquals("那覇", e.prefs.weatherCity); assertEquals("", e.prefs.pin); assertEquals(false, e.includesSecrets)
        assertEquals(com.example.m3etvlauncher.data.CardSize.Small, e.prefs.cardSize)
        assertEquals("映画", e.prefs.profile.folders.single().name); assertEquals(listOf("y"), e.prefs.profile.appOrder)
        assertEquals(com.example.m3etvlauncher.data.KeyAction.Search, e.prefs.keyBindings["RED"]?.action)
        assertEquals(null, Backup.fromCompact("garbage")); assertEquals(null, Backup.fromCompact("M3E1:!!!"))
    }

    @Test fun qrBackup_fitsInAQrCodeForATypicalSetup() {
        val profile = com.example.m3etvlauncher.data.Profile(id = "default", name = "メイン",
            favorites = (1..20).map { "com.example.app$it" }, hidden = (1..10).map { "com.example.hidden$it" }.toSet(),
            folders = (1..4).map { f -> com.example.m3etvlauncher.data.AppFolder(name = "F$f", apps = (1..6).map { "com.example.f$f.a$it" }) })
        val code = Backup.compact(Prefs(profiles = listOf(profile), searchHistory = (1..20).map { "q$it" }))
        assertEquals("length ${code.length}", true, code.length < 2900)
    }

    @Test fun oldBackupWithoutNewFields_decodesWithDefaults() {
        val r = Backup.decode("""{"weatherCity":"札幌"}""")
        assertEquals("札幌", r.weatherCity); assertEquals(com.example.m3etvlauncher.data.CardSize.Normal, r.cardSize)
        assertEquals(true, r.numberKeysOpenFavorites); assertEquals(emptyList<com.example.m3etvlauncher.data.AppFolder>(), r.profile.folders)
        assertEquals(true, r.rows.any { it.row == com.example.m3etvlauncher.data.HomeRow.Folders })
    }

    @Test fun newRowsAreInsertedInTheirDefaultPlace() {
        val saved = listOf(H.TvApps, H.Favorites, H.WatchNext, H.Trending, H.Channels, H.OtherApps).map { com.example.m3etvlauncher.data.RowSetting(it) }
        val rows = Prefs(homeRows = saved).rows.map { it.row }
        assertEquals(listOf(H.NowPlaying, H.TvApps, H.Favorites, H.Suggested, H.Folders, H.Recent, H.WatchNext, H.Trending, H.Channels, H.OtherApps, H.Widgets, H.Custom), rows)
        assertEquals(H.entries.toList(), Prefs().rows.map { it.row })
    }

    @Test fun perAppLimits_blockOnlyAppsOverTheirTime() {
        val limits = mapOf("a" to 30, "b" to 60, "c" to 0)
        assertEquals(setOf("a"), com.example.m3etvlauncher.data.appsOverLimit(limits, mapOf("a" to 30L, "b" to 59L, "c" to 500L)))
        assertEquals(emptySet<String>(), com.example.m3etvlauncher.data.appsOverLimit(limits, emptyMap()))
    }

    @Test fun settingsSearch_findsItemsAndScreens() {
        val dns = com.example.m3etvlauncher.ui.settings.searchSettings("dns")
        assertEquals(com.example.m3etvlauncher.core.Route.Network, dns.first().third)
        assertEquals(true, com.example.m3etvlauncher.ui.settings.searchSettings("キーボード").any { it.third == com.example.m3etvlauncher.core.Route.Keyboard })
        assertEquals(emptyList<Any>(), com.example.m3etvlauncher.ui.settings.searchSettings("   "))
        assertEquals(emptyList<Any>(), com.example.m3etvlauncher.ui.settings.searchSettings("存在しない項目xyz"))
    }

    @Test fun v3SettingsHaveSafeDefaultsAndSurviveBackup() {
        val d = Prefs()
        assertEquals(com.example.m3etvlauncher.data.ThemeMode.Dark, d.themeMode)
        assertEquals(com.example.m3etvlauncher.data.AppSort.Name, d.allAppsSort)
        val p = Prefs(themeMode = com.example.m3etvlauncher.data.ThemeMode.Black, allAppsSort = com.example.m3etvlauncher.data.AppSort.Recent,
            profiles = listOf(Profile(id = "default", name = "x", appLimits = mapOf("a" to 30))))
        val r = Backup.decode(Backup.encode(p))
        assertEquals(com.example.m3etvlauncher.data.ThemeMode.Black, r.themeMode); assertEquals(com.example.m3etvlauncher.data.AppSort.Recent, r.allAppsSort)
        assertEquals(mapOf("a" to 30), r.profile.appLimits)
    }

    @Test fun drawerSections() {
        val f = ::drawerSection
        assertEquals("C", f("chrome")); assertEquals("Y", f("YouTube")); assertEquals("か", f("カメラ")); assertEquals("か", f("ギャラリー"))
        assertEquals("あ", f("アルバム")); assertEquals("や", f("ゆうちょ")); assertEquals("わ", f("ワンセグ")); assertEquals("#", f("1Password")); assertEquals("#", f(""))
    }
}
