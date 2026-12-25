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
data class GuideChannel(val id: Long, val inputId: String, val number: String, val name: String, val programs: List<GuideProgram>)

/** The TV guide, from the channels and programmes the tuner or TV apps publish on this device. */
object Guide {
    private const val MAX_CHANNELS = 80

    suspend fun load(from: Long, to: Long): List<GuideChannel> = withContext(Dispatchers.IO) {
        val tv = App.instance.tv
        val chans = tv.query("content://android.media.tv/channel", listOf("_id", "input_id", "display_number", "display_name", "type", "browsable"))
            .filter { it["type"] != "TYPE_PREVIEW" && it["browsable"] != "0" }
            .sortedWith(compareBy({ numberKey(it["display_number"].orEmpty()) }, { it["display_number"] })).take(MAX_CHANNELS)
        val slots = Semaphore(6)
        coroutineScope { chans.map { c -> async { slots.withPermit {
            val id = c["_id"]?.toLongOrNull() ?: return@withPermit null
            val rows = tv.query(TvContract.buildProgramsUriForChannel(id, from, to).toString(), listOf("title", "short_description", "start_time_utc_millis", "end_time_utc_millis"))
            GuideChannel(id, c["input_id"].orEmpty(), c["display_number"].orEmpty().takeIf { it != "NULL" }.orEmpty(), c["display_name"].orEmpty(),
                tidy(rows.mapNotNull { r ->
                    val s = r["start_time_utc_millis"]?.toLongOrNull() ?: return@mapNotNull null
                    val e = r["end_time_utc_millis"]?.toLongOrNull() ?: return@mapNotNull null
                    GuideProgram(r["title"].orEmpty().takeIf { it != "NULL" }.orEmpty(), r["short_description"].orEmpty().takeIf { it != "NULL" }.orEmpty(), s, e)
                }, from, to))
        } } }.awaitAll().filterNotNull() }.filter { it.programs.isNotEmpty() }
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
