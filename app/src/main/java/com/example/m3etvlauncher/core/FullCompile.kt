package com.example.m3etvlauncher.core

import android.content.Context
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Whole-app ahead-of-time compile: through Shizuku, the launcher has ART compile all of its code to machine code
 * ("speed"), not only the parts in the baseline profile. Checked at start-up and after updates; if the system's
 * background optimizer later turns it back into a partial compile, it is done again.
 */
object FullCompile {
    private val lock = Mutex()
    @Volatile var lastStatus: String? = null

    /** ART compile status of this app (e.g. "speed", "speed-profile", "verify"), or null if it can't be read. */
    suspend fun status(ctx: Context): String? {
        val out = ShizukuManager.tryExec("dumpsys package ${ctx.packageName} | grep -i 'status='")?.out ?: return null
        return parse(out).also { lastStatus = it }
    }

    fun parse(dump: String): String? = Regex("""status=([A-Za-z-]+)""").find(dump)?.groupValues?.get(1)

    /** Compiles the whole app if it isn't already. Returns the status afterwards. */
    suspend fun ensure(ctx: Context, enabled: Boolean): String? = lock.withLock {
        val st = status(ctx) ?: return@withLock null
        val pkg = ctx.packageName
        when {
            enabled && st != "speed" && st != "everything" -> ShizukuManager.tryExec("cmd package compile -m speed -f $pkg")
            !enabled && (st == "speed" || st == "everything") -> ShizukuManager.tryExec("cmd package compile -m speed-profile -f $pkg")
        }
        status(ctx)
    }

    /** Runs once Shizuku is ready, a little after start-up so it never slows the first screen. */
    suspend fun watch(ctx: Context, enabled: suspend () -> Boolean) {
        ShizukuManager.state.first { it == ShizukuState.Ready }
        delay(15_000)
        ensure(ctx, enabled())
    }
}
