package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.Parsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    @Test fun wifiScan_parsesSecuritySortsAndDedupes() {
        val out = """
            BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
            aa:bb:cc:dd:ee:01     5180           -45            0.5          Home 5G                              [WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]
            aa:bb:cc:dd:ee:02     2412           -70            1.2          Home 5G                              [WPA2-PSK-CCMP][ESS]
            aa:bb:cc:dd:ee:03     2437           -60            1.0          Cafe Free                            [ESS]
            aa:bb:cc:dd:ee:04     5745           -50            0.2          Secure6                              [RSN-SAE-CCMP][ESS]
            aa:bb:cc:dd:ee:05     2462           -80            3.0                                               [ESS]
        """.trimIndent()
        val nets = Parsers.wifiScan(out)
        assertEquals(listOf("Home 5G", "Secure6", "Cafe Free"), nets.map { it.ssid })
        assertEquals("wpa2", nets[0].security)
        assertEquals(-45, nets[0].level)
        assertEquals("wpa3", nets[1].security)
        assertEquals("open", nets[2].security)
        assertTrue(!nets[2].secure)
    }

    @Test fun contentRows_handlesCommasInValuesAndNull() {
        val proj = listOf("_id", "title", "short_description", "poster_art_uri")
        val out = """
            Row: 0 _id=1, title=Hello, world, short_description=A, B and C, poster_art_uri=NULL
            Row: 1 _id=2, title=Second, short_description=, poster_art_uri=https://x/y.jpg
            No result found.
        """.trimIndent()
        val rows = Parsers.contentRows(out, proj)
        assertEquals(2, rows.size)
        assertEquals("Hello, world", rows[0]["title"])
        assertEquals("A, B and C", rows[0]["short_description"])
        assertEquals("NULL", rows[0]["poster_art_uri"])
        assertEquals("", rows[1]["short_description"])
        assertEquals("https://x/y.jpg", rows[1]["poster_art_uri"])
    }

    @Test fun packagesAndNetworkIds() {
        assertEquals(listOf("a.b", "c.d"), Parsers.packages("package:a.b\npackage:c.d\n\n"))
        assertEquals(listOf(0, 3), Parsers.networkIds("Network Id      SSID   Security type\n0  Home  wpa2-psk\n3  Cafe  open\n"))
    }

    @Test fun shQuote_escapesSingleQuotes() {
        assertEquals("'it'\\''s'", Parsers.shQuote("it's"))
        assertEquals("'a; rm -rf /'", Parsers.shQuote("a; rm -rf /"))
    }

    @Test fun runtimePermissions_firstSectionOnly() {
        val d = """
    install permissions:
      android.permission.INTERNET: granted=true
    User 0: ceDataInode=1
      runtime permissions:
        android.permission.RECORD_AUDIO: granted=false, flags=[ USER_SET ]
        android.permission.CAMERA: granted=true
      enabledComponents:
    User 10:
      runtime permissions:
        android.permission.READ_CONTACTS: granted=true
""".trimIndent()
        val p = com.example.m3etvlauncher.core.Parsers.runtimePermissions(d)
        org.junit.Assert.assertEquals(mapOf("android.permission.RECORD_AUDIO" to false, "android.permission.CAMERA" to true), p)
        org.junit.Assert.assertEquals(emptyMap<String, Boolean>(), com.example.m3etvlauncher.core.Parsers.runtimePermissions("nothing"))
        org.junit.Assert.assertEquals("マイク", com.example.m3etvlauncher.core.Parsers.permissionLabel("android.permission.RECORD_AUDIO"))
        org.junit.Assert.assertEquals("FOO", com.example.m3etvlauncher.core.Parsers.permissionLabel("x.y.FOO"))
    }
}
