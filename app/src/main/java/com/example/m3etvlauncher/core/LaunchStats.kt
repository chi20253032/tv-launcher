package com.example.m3etvlauncher.core

import android.content.Context
import java.util.Calendar

/** Counts app opens by hour of day, to suggest the apps likely wanted now. Stored on the device only. */
object LaunchStats {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("launch_stats", Context.MODE_PRIVATE)

    fun record(ctx: Context, pkg: String, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        val s = sp(ctx); val k = "$pkg@$hour"
        s.edit().putInt(k, s.getInt(k, 0) + 1).apply()
    }

    /** Apps opened most around this hour (±1 h counts half), then most overall. */
    fun suggest(ctx: Context, n: Int, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): List<String> =
        rank(sp(ctx).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }, hour).take(n)

    data class Habit(val pkg: String, val hour: Int, val times: Int) { val key get() = "$pkg@$hour" }
    /** Apps opened again and again at one hour: at least 10 times, and at least half of all their openings. */
    fun habits(ctx: Context): List<Habit> = habits(sp(ctx).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } })
    fun habits(counts: List<Pair<String, Int>>): List<Habit> = counts.groupBy { it.first.substringBeforeLast('@') }.mapNotNull { (pkg, l) ->
        val top = l.maxByOrNull { it.second } ?: return@mapNotNull null
        Habit(pkg, top.first.substringAfterLast('@').toIntOrNull() ?: return@mapNotNull null, top.second).takeIf { it.times >= 10 && it.times * 2 >= l.sumOf { x -> x.second } }
    }.sortedByDescending { it.times }

    fun rank(counts: List<Pair<String, Int>>, hour: Int): List<String> {
        val score = HashMap<String, Double>()
        counts.forEach { (k, v) ->
            val at = k.lastIndexOf('@'); if (at < 0) return@forEach
            val pkg = k.substring(0, at); val h = k.substring(at + 1).toIntOrNull() ?: return@forEach
            val d = minOf((h - hour + 24) % 24, (hour - h + 24) % 24)
            score[pkg] = (score[pkg] ?: 0.0) + v * when (d) { 0 -> 1.0; 1 -> 0.5; else -> 0.05 }
        }
        return score.entries.sortedByDescending { it.value }.map { it.key }
    }
}
