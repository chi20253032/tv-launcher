package com.example.m3etvlauncher.core

import android.content.Context
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

    /** 0..1 while the post-update compile runs (the loading screen shows it), null otherwise. */
    val progress = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)

    /**
     * After an install or update: if the app isn't all machine code yet, compile it now behind a loading screen
     * with a percentage, then restart so the new code runs. ART gives no progress, so the percentage follows the
     * time the last compile took (it stops at 99 % until the compile really ends).
     */
    suspend fun afterUpdate(ctx: Context, enabled: Boolean): Boolean {
        val sp = ctx.getSharedPreferences("full_compile", Context.MODE_PRIVATE)
        val ver = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode }.getOrDefault(0L)
        if (!enabled || sp.getLong("version", -1) == ver) return false
        // Not under instrumented tests: the restart would end the test run.
        if (runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry") }.isSuccess) return false
        progress.value = 0f
        val ready = kotlinx.coroutines.withTimeoutOrNull(5_000) { ShizukuManager.state.first { it == ShizukuState.Ready } } != null
        val st = if (ready) status(ctx) else null
        if (st == null || st == "speed" || st == "everything") {
            if (st != null) sp.edit().putLong("version", ver).apply()
            progress.value = null; return false
        }
        val expected = sp.getLong("ms", 25_000L).coerceAtLeast(3_000L)
        val t0 = System.currentTimeMillis()
        val done = kotlinx.coroutines.coroutineScope {
            val ticker = launch {
                while (true) { progress.value = ((System.currentTimeMillis() - t0).toFloat() / expected).coerceAtMost(0.99f); delay(100) }
            }
            val st2 = ensure(ctx, true)
            ticker.cancel(); st2
        }
        sp.edit().putLong("version", ver).putLong("ms", System.currentTimeMillis() - t0).apply()
        progress.value = 1f
        delay(400)
        if (done == "speed" || done == "everything") {
            // Start again so the freshly compiled code is what runs.
            val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: android.content.Intent(ctx, com.example.m3etvlauncher.MainActivity::class.java)
            ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        progress.value = null
        return true
    }

    /** Runs once Shizuku is ready, a little after start-up so it never slows the first screen. */
    suspend fun watch(ctx: Context, enabled: suspend () -> Boolean) {
        ShizukuManager.state.first { it == ShizukuState.Ready }
        delay(15_000)
        ensure(ctx, enabled())
    }
}
