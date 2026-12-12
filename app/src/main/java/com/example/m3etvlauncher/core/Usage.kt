package com.example.m3etvlauncher.core

import android.app.usage.UsageStatsManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

object Usage {
    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Foreground minutes per package since midnight. Needs GET_USAGE_STATS (granted via Shizuku appops). */
    suspend fun todayMinutes(ctx: Context): Map<String, Long> = withContext(Dispatchers.IO) {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        runCatching { usm.queryAndAggregateUsageStats(startOfToday(), System.currentTimeMillis()) }.getOrNull().orEmpty()
            .mapValues { it.value.totalTimeInForeground / 60_000 }
            .filterValues { it > 0 }
    }

    fun format(min: Long) = if (min >= 60) "${min / 60} 時間 ${min % 60} 分" else "$min 分"
}
