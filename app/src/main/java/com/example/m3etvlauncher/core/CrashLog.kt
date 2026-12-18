package com.example.m3etvlauncher.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last crashes on the device (never sent anywhere); shown and shared from settings. */
object CrashLog {
    private fun dir(ctx: Context) = File(ctx.filesDir, "crashes").apply { mkdirs() }

    fun install(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val name = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                File(dir(ctx), "$name.txt").writeText(
                    "time: $name\nthread: ${t.name}\nversion: ${runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()}\n" +
                        "android: ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT}) ${android.os.Build.MODEL}\n\n" + e.stackTraceToString())
                dir(ctx).listFiles()?.sortedByDescending { it.name }?.drop(20)?.forEach { it.delete() }
            }
            prev?.uncaughtException(t, e)
        }
    }

    fun list(ctx: Context): List<File> = dir(ctx).listFiles()?.sortedByDescending { it.name } ?: emptyList()
    /** The same error once, with how many times it happened (the first line of the stack trace is the key). */
    data class Group(val key: String, val count: Int, val latest: File)
    fun grouped(ctx: Context): List<Group> = group(list(ctx).map { it to it.readText() })
    fun group(items: List<Pair<File, String>>): List<Group> = items
        .groupBy { (_, t) -> t.substringAfter("\n\n").lineSequence().firstOrNull()?.trim().orEmpty() }
        .map { (k, v) -> Group(k, v.size, v.first().first) }
        .sortedByDescending { it.count }

    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }

    /** Everything to paste into a bug report: app and device first, then each kind of error with its count. */
    fun report(ctx: android.content.Context): String {
        val v = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
        val head = "M3E TV Launcher $v / Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) / ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}" +
            "\n最適化: ${FullCompile.lastStatus ?: "不明"}"
        return head + "\n\n" + grouped(ctx).joinToString("\n\n---\n\n") { "【${it.count} 回】\n" + it.latest.readText() }
    }

    /** The newest crash since the user last looked, for the prompt at the next start. */
    fun unseen(ctx: Context): File? {
        val newest = list(ctx).firstOrNull() ?: return null
        val seen = ctx.getSharedPreferences("crash_log", Context.MODE_PRIVATE).getString("seen", "") ?: ""
        return newest.takeIf { it.name > seen }
    }
    fun markSeen(ctx: Context) {
        list(ctx).firstOrNull()?.let { ctx.getSharedPreferences("crash_log", Context.MODE_PRIVATE).edit().putString("seen", it.name).apply() }
    }
}
