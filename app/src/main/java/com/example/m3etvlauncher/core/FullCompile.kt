package com.example.m3etvlauncher.core

import android.content.Context
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Whole-app ahead-of-time compile: through Shizuku, the launcher has ART compile all of its code to machine code
 * ("speed"), not only the parts in the baseline profile. Whenever the launcher starts and it isn't all machine code
 * (after an update, or after the system's background optimizer made it partial again), a loading screen with a
 * percentage covers the screen while it is compiled, then the launcher restarts on the new code.
 */
object FullCompile {
    private val lock = Mutex()
    @Volatile var lastStatus: String? = null
    /** What the last compile command printed, for the settings screen when it didn't work. */
    @Volatile var lastError: String? = null

    /** 0..1 while the compile runs (the loading screen shows it), null otherwise. */
    val progress = MutableStateFlow<Float?>(null)

    private val FULL = setOf("speed", "everything")
    private val ORDER = listOf("everything", "speed", "speed-profile", "space-profile", "space", "verify", "quicken", "extract", "assume-verified", "run-from-apk", "error")

    /** The status lines that were read, for the settings screen. */
    @Volatile var lastRaw: String? = null

    /** ART compile status of this app (e.g. "speed", "speed-profile", "verify"), or null if it can't be read. */
    suspend fun status(ctx: Context): String? {
        val pkg = ctx.packageName
        // Android 14+: ART's own dump, for this package only.
        val art = ShizukuManager.tryExec("pm art dump $pkg")?.out?.takeIf { "status=" in it }
        val text = art ?: section(ShizukuManager.tryExec("dumpsys package dexopt")?.out.orEmpty(), pkg)
            ?: section(ShizukuManager.tryExec("dumpsys package $pkg")?.out.orEmpty(), pkg) ?: return null
        lastRaw = text.lines().filter { "status=" in it }.joinToString("\n") { it.trim() }.take(300)
        return parse(text).also { lastStatus = it }
    }

    /** The lines that belong to [pkg] in a dump that lists many packages: its "[pkg]" line and what is indented under it. */
    fun section(dump: String, pkg: String): String? {
        val lines = dump.lines()
        val i = lines.indexOfFirst { it.trim() == "[$pkg]" }
        if (i < 0) return null
        val indent = lines[i].takeWhile { it == ' ' }.length
        val body = lines.drop(i + 1).takeWhile { it.isBlank() || it.takeWhile { c -> c == ' ' }.length > indent }
        return body.joinToString("\n").takeIf { "status=" in it }
    }

    /** The weakest status listed (every ABI and file must be full for the app to count as full). */
    fun parse(dump: String): String? =
        Regex("""status=([A-Za-z-]+)""").findAll(dump).map { it.groupValues[1] }.toList().ifEmpty { return null }
            .maxByOrNull { s -> ORDER.indexOf(s).let { if (it < 0) ORDER.size else it } }

    fun isFull(st: String?) = st in FULL

    /** Compiles the whole app (or undoes it) if needed. Returns the status afterwards. */
    suspend fun ensure(ctx: Context, enabled: Boolean): String? = lock.withLock {
        val st = status(ctx) ?: return@withLock null
        val pkg = ctx.packageName
        val r = when {
            enabled && !isFull(st) -> compileAsNonHome(ctx)
            !enabled && isFull(st) -> ShizukuManager.tryExec("cmd package compile -m speed-profile -f $pkg")
            else -> null
        }
        lastError = r?.let { if (it.ok && "Failure" !in it.out) null else (it.err.ifBlank { it.out }).take(200) }
        status(ctx)
    }

    /**
     * Android caps the home app at a partial compile (it compiles launchers like the system UI), so for the
     * compile another home activity is set for a moment and this one is set back right after.
     */
    private suspend fun compileAsNonHome(ctx: Context): com.example.m3etvlauncher.shizuku.ShellResult? {
        val pkg = ctx.packageName
        val sp = ctx.getSharedPreferences("full_compile", Context.MODE_PRIVATE)
        val other = ShizukuManager.tryExec("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
            ?.out?.lines()?.map { it.trim() }?.filter { "/" in it && !it.startsWith(pkg) }
            ?.sortedBy { if ("FallbackHome" in it) 1 else 0 }?.firstOrNull()
        // Only the current home app is capped. When the user hasn't made us home, compile directly and never touch their home.
        if (other == null || !isHome(ctx)) return ShizukuManager.tryExec(script(pkg, null))
        sp.edit().putLong(RESTORE, System.currentTimeMillis()).commit()
        // One shell line: compiling with -f stops our process, so putting the home back must not depend on us still running.
        val r = ShizukuManager.tryExec(script(pkg, other))
        sp.edit().remove(RESTORE).commit()
        return r
    }

    /**
     * The compile command. [otherHome]: set only when we are the user's home now; that home stands in while compiling
     * and we are put back. Otherwise the command must never mention the home or its role.
     */
    internal fun script(pkg: String, otherHome: String?): String =
        if (otherHome == null) "cmd package compile -m speed -f $pkg"
        else "cmd package set-home-activity --user 0 $otherHome; cmd package compile -m speed -f $pkg; rc=\$?; " +
            "cmd role add-role-holder --user 0 android.app.role.HOME $pkg; cmd package set-home-activity --user 0 $pkg/$pkg.MainActivity; exit \$rc"

    private const val RESTORE = "restoreHomeAt"

    private fun isHome(ctx: Context) = ctx.packageManager.resolveActivity(
        android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME),
        android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName

    /**
     * A compile that was cut off (power loss) left the stand-in as home: put us back. Only right after it, so a home the
     * user chose later is never replaced; marks left by older versions, which had no time, are dropped.
     */
    private suspend fun restoreHomeIfNeeded(ctx: Context) {
        val sp = ctx.getSharedPreferences("full_compile", Context.MODE_PRIVATE)
        val at = sp.getLong(RESTORE, 0)
        if (at > 0 && !isHome(ctx) && System.currentTimeMillis() - at in 0..10 * 60_000L) com.example.m3etvlauncher.shizuku.LauncherSwitcher.setAsDefaultHome(ctx)
        sp.edit().remove(RESTORE).remove("restoreHome").commit()
    }

    /** True while the launcher is on screen. */
    val visible = MutableStateFlow(false)

    private fun underTest() = runCatching { Class.forName("androidx.test.runner.AndroidJUnitRunner") }.isSuccess

    /** At start-up: once Shizuku is ready, compile behind the loading screen if the app isn't all machine code. */
    suspend fun onStart(ctx: Context, enabled: suspend () -> Boolean) {
        if (underTest()) return
        ShizukuManager.state.first { it == ShizukuState.Ready }
        restoreHomeIfNeeded(ctx)
        if (!enabled()) { ensure(ctx, false); return }
        // Tried already for this install and it didn't take: don't loop; the settings screen says why.
        if (ctx.getSharedPreferences("full_compile", Context.MODE_PRIVATE).getString("tried", null) == installId(ctx)) return
        // The process also starts for the keyboard or a notification: wait until the launcher itself is opened.
        visible.first { it }
        if (!isFull(status(ctx))) optimizeWithScreen(ctx)
    }

    private fun installId(ctx: Context) = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.longVersionCode}:${it.lastUpdateTime}" }
    }.getOrDefault("")

    /**
     * Compiles with the loading screen up. ART gives no progress, so the percentage follows the time the last
     * compile took (it stops at 99 % until the compile really ends). Restarts on success so the new code runs.
     */
    suspend fun optimizeWithScreen(ctx: Context): String? {
        if (progress.value != null) return lastStatus
        val sp = ctx.getSharedPreferences("full_compile", Context.MODE_PRIVATE)
        progress.value = 0f
        val expected = sp.getLong("ms", 25_000L).coerceAtLeast(3_000L)
        val t0 = System.currentTimeMillis()
        val done = coroutineScope {
            val ticker = launch {
                while (true) { progress.value = ((System.currentTimeMillis() - t0).toFloat() / expected).coerceAtMost(0.99f); delay(100) }
            }
            val st = withTimeoutOrNull(10 * 60_000L) { ensure(ctx, true) }
            ticker.cancel(); st
        }
        sp.edit().putLong("ms", System.currentTimeMillis() - t0).putString("tried", installId(ctx)).apply()
        if (done != null && !isFull(done) && lastError == null) lastError = "命令は成功しましたが状態が変わりません（${lastRaw ?: done}）"
        progress.value = 1f
        delay(400)
        if (isFull(done) && visible.value) {
            val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: android.content.Intent(ctx, com.example.m3etvlauncher.MainActivity::class.java)
            ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        progress.value = null
        return done
    }
}
