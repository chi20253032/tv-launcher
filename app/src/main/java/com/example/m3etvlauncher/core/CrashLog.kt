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
}
