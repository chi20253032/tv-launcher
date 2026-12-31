package com.example.m3etvlauncher.data

import android.media.tv.TvContract
import com.example.m3etvlauncher.core.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class GuideProgram(val title: String, val text: String, val start: Long, val end: Long)
data class GuideChannel(val id: Long, val inputId: String, val number: String, val name: String, val programs: List<GuideProgram>, val onAir: Boolean = true)

/** A channel with what is on now and next, as the phone gets it. */
@kotlinx.serialization.Serializable
data class GuideNow(val id: Long, val number: String, val name: String, val on: String, val until: Long, val next: String, val nextAt: Long)

/** The TV guide, from the channels and programmes the tuner or TV apps publish on this device. */
object Guide {
    private const val MAX_CHANNELS = 80

    private suspend fun rows() = App.instance.tv.query("content://android.media.tv/channel", listOf("_id", "input_id", "display_number", "display_name", "type", "browsable")).filter { it["type"] != "TYPE_PREVIEW" }.let { l ->
        // Makers may give broadcasts a kind of their own: a tuner built into the TV counts, whatever its channels are called.
        val built = tuners().filter { val a = it.serviceInfo.applicationInfo; a.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 && a.packageName !in STORES }.map { it.id }.toSet()
        l.map { if (it["input_id"] in built) it + (BUILT_IN to "1") else it }
    }
    private const val BUILT_IN = "built_in"
    /** Google's film apps come with the TV and call themselves a tuner. */
    private val STORES = setOf("com.google.android.videos", "com.google.android.youtube.tv", "com.google.android.youtube.googletv", "com.google.android.apps.tv.launcherx")

    /** The TV's own tuners. */
    private fun tuners() = runCatching { App.instance.getSystemService(android.media.tv.TvInputManager::class.java)?.tvInputList }.getOrNull().orEmpty().filter { it.type == android.media.tv.TvInputInfo.TYPE_TUNER }

    private val AIR = listOf("TYPE_ISDB", "TYPE_1SEG", "TYPE_DVB", "TYPE_ATSC", "TYPE_DTMB", "TYPE_CMMB", "TYPE_NTSC", "TYPE_PAL", "TYPE_SECAM", "TYPE_T_DMB", "TYPE_S_DMB")
    /** A broadcast channel by its kind. Apps such as Google Play Movies register channels too, sometimes even as a tuner. */
    fun onAir(row: Map<String, String>) = row[BUILT_IN] == "1" || AIR.any { row["type"].orEmpty().startsWith(it) }

    /**
     * Some TVs never mark their broadcast channels as "browsable", while an app's channel is marked: so broadcast and
     * each app are judged apart. When the mark would leave none of a group, all of that group count. Broadcast goes first.
     */
    fun usable(rows: List<Map<String, String>>): List<Map<String, String>> {
        val (air, app) = rows.partition(::onAir)
        fun marked(l: List<Map<String, String>>) = l.filter { it["browsable"] != "0" }.ifEmpty { l }
        return marked(air) + app.groupBy { it["input_id"] }.values.flatMap(::marked)
    }

    /** Channels with their programmes; a channel without any stays in the list, so it can still be watched. */
    suspend fun load(from: Long, to: Long): List<GuideChannel> = withContext(Dispatchers.IO) {
        val tv = App.instance.tv
        val chans = usable(rows())
            .sortedWith(compareBy({ !onAir(it) }, { numberKey(it["display_number"].orEmpty()) }, { it["display_number"] })).take(MAX_CHANNELS)
        val slots = Semaphore(6)
        coroutineScope { chans.map { c -> async { slots.withPermit {
            val id = c["_id"]?.toLongOrNull() ?: return@withPermit null
            val rows = tv.query(TvContract.buildProgramsUriForChannel(id, from, to).toString(), listOf("title", "short_description", "start_time_utc_millis", "end_time_utc_millis"))
            GuideChannel(id, c["input_id"].orEmpty(), c["display_number"].orEmpty().takeIf { it != "NULL" }.orEmpty(), c["display_name"].orEmpty(),
                tidy(rows.mapNotNull { r ->
                    val s = r["start_time_utc_millis"]?.toLongOrNull() ?: return@mapNotNull null
                    val e = r["end_time_utc_millis"]?.toLongOrNull() ?: return@mapNotNull null
                    GuideProgram(r["title"].orEmpty().takeIf { it != "NULL" }.orEmpty(), r["short_description"].orEmpty().takeIf { it != "NULL" }.orEmpty(), s, e)
                }, from, to), onAir(c))
        } } }.awaitAll().filterNotNull() }
    }

    /** The tuner a channel belongs to. */
    suspend fun input(id: Long): String? = rows().firstOrNull { it["_id"] == id.toString() }?.get("input_id")

    /** What is on now and next, for the phone. */
    suspend fun now(): List<GuideNow> {
        val t = System.currentTimeMillis()
        return load(t, t + 4 * 3_600_000L).map { c -> val on = c.programs.firstOrNull { t in it.start until it.end }; val next = c.programs.firstOrNull { it.start > t }
            GuideNow(c.id, c.number, c.name, on?.title.orEmpty(), on?.end ?: 0, next?.title.orEmpty(), next?.start ?: 0) }
    }

    enum class Trouble(val title: String, val text: String) {
        Permission("番組情報を読む許可がありません", "下の「直す」で許可します（Shizuku が必要です）"),
        NoTuner("このテレビは番組情報を他のアプリに出していません", "チューナーがないか、テレビのメーカーが番組表を自社のアプリだけで使っています。テレビ本来の番組表を開いてください"),
        NoScan("チャンネルがまだ登録されていません", "テレビの設定でチャンネルスキャン（初期スキャン）をすると出ることがあります"),
        AppsOnly("放送のチャンネルが、このテレビから届いていません", "今見えているのは、アプリが登録したチャンネルだけです。メーカーが放送の番組表を自社のアプリだけで使っているテレビでは、M3E の番組表に放送を出せません。テレビ本来の番組表を使ってください"),
        NoPrograms("チャンネルはありますが、番組の情報が届いていません", "放送を 1 局ずつしばらく映すと届くことがあります。メーカーが番組名を出していないテレビでは、チャンネル一覧として使えます"),
        None("番組表は正常です", ""),
    }
    data class Report(val trouble: Trouble, val lines: List<String>)

    /** Looks at each thing the guide needs, so an empty guide explains itself. */
    suspend fun diagnose(ctx: android.content.Context): Report = withContext(Dispatchers.IO) {
        val granted = ctx.checkSelfPermission(com.example.m3etvlauncher.core.Privileges.TV_LISTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val shell = com.example.m3etvlauncher.shizuku.ShizukuManager.ready
        val inputs = runCatching { ctx.getSystemService(android.media.tv.TvInputManager::class.java)?.tvInputList }.getOrNull().orEmpty()
        val tuners = tuners()
        val all = rows(); val now = System.currentTimeMillis()
        val air = all.any(::onAir)
        val programs = if (all.isEmpty()) 0 else load(now, now + 6 * 3_600_000L).sumOf { it.programs.size }
        Report(
            when { programs > 0 && air -> Trouble.None; all.isNotEmpty() && !air -> Trouble.AppsOnly; all.isNotEmpty() -> Trouble.NoPrograms; !granted && !shell -> Trouble.Permission; tuners.isEmpty() -> Trouble.NoTuner; else -> Trouble.NoScan },
            listOf("番組情報の許可: " + if (granted) "あり" else "なし", "Shizuku: " + if (shell) "使える" else "使えない", "放送の入力: ${tuners.size} 個（全部で ${inputs.size} 個）",
                "チャンネル: ${all.size} 件（表示の対象 ${usable(all).size} 件）", "これから 6 時間の番組: $programs 件") +
                // What there is, by who registered it.
                all.groupBy { it["input_id"].orEmpty().substringBefore('/') }.map { (p, l) -> "$p: ${l.size} 件（${l.mapNotNull { it["type"] }.distinct().joinToString("、") { it.removePrefix("TYPE_") }}）" },
        )
    }

    /** "011-1" sorts by its first number. */
    private fun numberKey(n: String) = n.takeWhile { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE

    /** In time order, inside the window, without overlaps: stations sometimes publish the same slot twice. */
    fun tidy(list: List<GuideProgram>, from: Long, to: Long): List<GuideProgram> {
        val out = mutableListOf<GuideProgram>()
        for (p in list.filter { it.end > from && it.start < to && it.end > it.start }.sortedBy { it.start }) {
            val s = maxOf(p.start, out.lastOrNull()?.end ?: Long.MIN_VALUE)
            if (s < p.end) out += p.copy(start = s)
        }
        return out
    }

    /** Pieces that fill the whole window: a null programme is a gap. */
    fun cells(list: List<GuideProgram>, from: Long, to: Long): List<Triple<GuideProgram?, Long, Long>> = buildList {
        var at = from
        for (p in list) {
            val s = maxOf(p.start, from); val e = minOf(p.end, to)
            if (s > at) add(Triple(null, at, s))
            if (e > s) add(Triple(p, s, e))
            at = maxOf(at, e)
        }
        if (at < to) add(Triple(null, at, to))
    }
}
