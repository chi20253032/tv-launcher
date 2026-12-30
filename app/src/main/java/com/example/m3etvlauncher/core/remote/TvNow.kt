package com.example.m3etvlauncher.core.remote

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import com.example.m3etvlauncher.BuildConfig
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.SidePanel
import com.example.m3etvlauncher.core.Usage
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** The text field open on the TV. A password field says so and never tells its text. */
@Serializable data class TvField(val open: Boolean = false, val text: String = "", val hint: String = "", val secret: Boolean = false)
@Serializable data class Named(val id: String, val name: String)
@Serializable data class KidsInfo(val profile: String, val used: Long, val limit: Int)
/** Time a child asked for on the TV. */
@Serializable data class Ask(val id: Long, val profile: String, val minutes: Int)

@Serializable data class UsageLine(val name: String, val minutes: Long)
@Serializable data class UsageReport(val today: List<UsageLine>, val week: List<UsageLine>)

/** What a phone needs to know about the TV now. [seq] goes up with each change. */
@Serializable data class TvInfo(
    val seq: Long = 0, val version: String = "", val app: String = "", val appName: String = "", val field: TvField = TvField(),
    val volume: Int = 0, val maxVolume: Int = 0, val muted: Boolean = false, val shizuku: Boolean = false, val overlay: Boolean = false,
    val kids: KidsInfo? = null, val ask: Ask? = null, val macros: List<Named> = emptyList(), val parent: Boolean = false, val profileKids: Boolean = false,
)

/** The state phones wait on: a waiting phone hears of a change at once and nothing is sent in between. */
object TvNow {
    data class State(val seq: Long = 1, val app: String = "", val field: TvField = TvField(), val ask: Ask? = null)
    private val _now = MutableStateFlow(State(seq = System.currentTimeMillis()))
    val now = _now.asStateFlow()
    private fun change(f: (State) -> State) = _now.update { s -> f(s).let { if (it == s) s else it.copy(seq = s.seq + 1) } }

    fun app(pkg: String) = change { it.copy(app = pkg) }
    fun field(f: TvField) = change { it.copy(field = if (f.secret) f.copy(text = "") else f) }
    fun ask(profile: String, minutes: Int) = change { it.copy(ask = Ask(System.currentTimeMillis(), profile, minutes)) }
    fun answered() = change { it.copy(ask = null) }

    suspend fun wait(after: Long, ms: Long) { withTimeoutOrNull(ms) { now.first { it.seq != after } } }

    suspend fun info(ctx: Context, parent: Boolean): TvInfo {
        val s = now.value; val p = App.instance.prefs.current(); val am = ctx.getSystemService(AudioManager::class.java); val st = AudioManager.STREAM_MUSIC
        val name = if (s.app.isBlank()) "" else runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(s.app, 0)).toString() }.getOrDefault(s.app)
        val kids = if (!parent || !p.profile.kids) null else Usage.todayMinutes(ctx).let { t -> KidsInfo(p.profile.name, p.profile.allowed.sumOf { t[it] ?: 0L }, p.profile.limitToday()) }
        return TvInfo(s.seq, BuildConfig.VERSION_NAME, s.app, name, s.field, am.getStreamVolume(st), am.getStreamMaxVolume(st), am.isStreamMute(st), ShizukuManager.ready, SidePanel.available,
            kids, s.ask.takeIf { parent }, p.macros.map { Named(it.id, it.name) }, parent, p.profile.kids)
    }
}

/** A dot over everything that a phone moves and clicks. Shown while it is used. */
object Pointer {
    data class Spot(val x: Float, val y: Float, val press: Boolean = false)
    val spot = MutableStateFlow<Spot?>(null)
    @Volatile private var used = 0L

    private fun screen(ctx: Context): Pair<Int, Int> {
        @Suppress("DEPRECATION") val p = android.graphics.Point().also { ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0).getRealSize(it) }
        return p.x to p.y
    }

    /** Moves by a share of the screen's width. */
    fun move(ctx: Context, dx: Float, dy: Float) {
        val (w, h) = screen(ctx); val s = spot.value ?: Spot(w / 2f, h / 2f)
        spot.value = Spot((s.x + dx * w).coerceIn(0f, w - 1f), (s.y + dy * w).coerceIn(0f, h - 1f)); touch()
    }

    suspend fun click(): Boolean {
        val s = spot.value ?: return false; touch()
        spot.value = s.copy(press = true)
        val ok = tap(s.x, s.y)
        delay(120); spot.update { it?.copy(press = false) }
        return ok
    }

    suspend fun tap(x: Float, y: Float): Boolean = ShizukuManager.injectTouch(0, x, y).also { delay(40) } and ShizukuManager.injectTouch(1, x, y)

    /** Drags the page under the pointer; [dy] in shares of the height. */
    suspend fun scroll(ctx: Context, dy: Float): Boolean {
        val (w, h) = screen(ctx); val s = spot.value ?: Spot(w / 2f, h / 2f).also { spot.value = it }; touch()
        return swipe(s.x, s.y, s.x, (s.y + dy * h).coerceIn(1f, h - 1f), 160)
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Int): Boolean {
        val n = (ms / 16).coerceIn(4, 40)
        if (!ShizukuManager.injectTouch(0, x1, y1)) return false
        for (i in 1..n) { delay(16); ShizukuManager.injectTouch(2, x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n) }
        return ShizukuManager.injectTouch(1, x2, y2)
    }

    fun size(ctx: Context) = screen(ctx)

    @Volatile private var hiding = false
    private fun touch() {
        used = SystemClock.elapsedRealtime()
        if (hiding) return
        hiding = true
        App.instance.scope.launch { while (SystemClock.elapsedRealtime() - used < 6_000) delay(1_000); hiding = false; spot.value = null }
    }
}
