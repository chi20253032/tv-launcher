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

    /** ART compile status of this app (e.g. "speed", "speed-profile", "verify"), or null if it can't be read. */
    suspend fun status(ctx: Context): String? {
        val out = ShizukuManager.tryExec("dumpsys package dexopt ${ctx.packageName}")?.out?.takeIf { "status=" in it }
            ?: ShizukuManager.tryExec("dumpsys package ${ctx.packageName}")?.out ?: return null
        return parse(out).also { lastStatus = it }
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
            enabled && !isFull(st) -> ShizukuManager.tryExec("cmd package compile -m speed -f $pkg")
            !enabled && isFull(st) -> ShizukuManager.tryExec("cmd package compile -m speed-profile -f $pkg")
            else -> null
        }
        lastError = r?.let { if (it.ok && "Failure" !in it.out) null else (it.err.ifBlank { it.out }).take(200) }
        status(ctx)
    }

    private fun underTest() = runCatching { Class.forName("androidx.test.runner.AndroidJUnitRunner") }.isSuccess

    /** At start-up: once Shizuku is ready, compile behind the loading screen if the app isn't all machine code. */
    suspend fun onStart(ctx: Context, enabled: suspend () -> Boolean) {
        if (underTest()) return
        ShizukuManager.state.first { it == ShizukuState.Ready }
        if (!enabled()) { ensure(ctx, false); return }
        if (!isFull(status(ctx))) optimizeWithScreen(ctx)
    }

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
        sp.edit().putLong("ms", System.currentTimeMillis() - t0).apply()
        progress.value = 1f
        delay(400)
        if (isFull(done)) {
            val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: android.content.Intent(ctx, com.example.m3etvlauncher.MainActivity::class.java)
            ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        progress.value = null
        return done
    }
}
