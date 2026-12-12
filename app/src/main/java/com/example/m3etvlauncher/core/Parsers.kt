package com.example.m3etvlauncher.core

/** Pure parsers for shell command output, kept separate so they can be unit tested. */
object Parsers {

    data class WifiNet(val ssid: String, val bssid: String, val level: Int, val secure: Boolean, val security: String)

    /** `cmd wifi list-scan-results`: "BSSID Frequency RSSI Age(sec) SSID Flags". */
    fun wifiScan(out: String): List<WifiNet> = out.lines().drop(1).mapNotNull { line ->
        val m = Regex("""^\s*([0-9a-fA-F:]{17})\s+(\d+)\s+(-?\d+)\s+\S+\s+(.*?)\s+(\[.*)$""").find(line) ?: return@mapNotNull null
        val flags = m.groupValues[5]
        val ssid = m.groupValues[4].trim()
        if (ssid.isBlank()) return@mapNotNull null
        val sec = when { "SAE" in flags -> "wpa3"; "WPA" in flags || "RSN" in flags -> "wpa2"; "WEP" in flags -> "wep"; else -> "open" }
        WifiNet(ssid, m.groupValues[1].lowercase(), m.groupValues[3].toInt(), sec != "open", sec)
    }.sortedByDescending { it.level }.distinctBy { it.ssid }

    /**
     * `content query --projection a:b:c`: "Row: 0 a=1, b=two, c=NULL".
     * Values may contain ", " so we split only on known column names.
     */
    fun contentRows(out: String, projection: List<String>): List<Map<String, String>> {
        val keyRegex = Regex(", (${projection.joinToString("|") { Regex.escape(it) }})=")
        return out.lineSequence().filter { it.startsWith("Row:") }.map { line ->
            val normalized = ", " + line.substringAfter(' ').substringAfter(' ')
            val matches = keyRegex.findAll(normalized).toList()
            matches.mapIndexed { i, m ->
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else normalized.length
                m.groupValues[1] to normalized.substring(m.range.last + 1, end)
            }.toMap()
        }.toList()
    }

    /** `pm list packages -d` → package names. */
    fun packages(out: String): List<String> =
        out.lines().map { it.trim().removePrefix("package:") }.filter { it.isNotBlank() }

    /** `cmd wifi list-networks`: first column is the network id. */
    fun networkIds(out: String): List<Int> =
        out.lines().drop(1).mapNotNull { it.trim().split(Regex("\\s+")).firstOrNull()?.toIntOrNull() }

    /** Single-quote for sh. */
    fun shQuote(s: String) = "'" + s.replace("'", "'\\''") + "'"
}
