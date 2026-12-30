package com.example.m3etvlauncher.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.data.Macro
import com.example.m3etvlauncher.data.MacroStep
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.StepKind
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Does what a button, macro, spoken command or phone asks for, whatever app is on screen. */
object Actions {
    /** Screens of ours another app's button may open. */
    private val SCREENS = mapOf(KeyAction.Search to "search", KeyAction.Notifications to "notifications", KeyAction.QuickSettings to "quick", KeyAction.Settings to "settings",
        KeyAction.AllApps to "apps", KeyAction.Inputs to "inputs", KeyAction.Guide to "guide", KeyAction.Remote to "remote", KeyAction.Home to "home")

    fun route(name: String?): Route? = when (name) {
        "search" -> Route.Search; "notifications" -> Route.Notifications; "quick" -> Route.QuickSettings; "settings" -> Route.Settings; "apps" -> Route.AllApps
        "inputs" -> Route.Inputs; "guide" -> Route.Guide; "remote" -> Route.Remote; "macros" -> Route.Macros; "buttons" -> Route.Learned; else -> null
    }

    /** Null when it worked, otherwise why not. */
    suspend fun run(ctx: Context, b: KeyBinding, keyCode: Int = 0): String? {
        val p = App.instance.prefs.current(); val kids = p.profile.kids
        SCREENS[b.action]?.let { s ->
            if (kids && b.action in setOf(KeyAction.Settings, KeyAction.Remote, KeyAction.QuickSettings, KeyAction.Notifications, KeyAction.Inputs)) return KIDS
            return if (open(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, s))) null else CANT
        }
        when (b.action) {
            KeyAction.None -> Unit
            KeyAction.App -> return app(ctx, p, b.pkg)
            KeyAction.Screensaver -> Privileges.startScreensaver(ctx)
            KeyAction.NotificationShade -> StatusBar.expandNotifications(ctx)
            KeyAction.Sleep -> return key(223)
            KeyAction.Pip -> return key(171)
            KeyAction.Mute -> ctx.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            KeyAction.PlayPause -> if (!withContext(Dispatchers.Main) { NowPlaying.send(NowPlaying.Command.PlayPause) }) return key(85)
            KeyAction.SidePanel -> if (!SidePanel.available) return "サイドパネルには「ボタンの割り当て」画面の連携サービスが必要です" else SidePanel.open.value = !SidePanel.open.value
            KeyAction.Macro -> return if (kids) KIDS else p.macros.firstOrNull { it.id == b.pkg }?.let { macro(ctx, it) } ?: "マクロが見つかりません"
            KeyAction.Smart -> return if (kids) KIDS else SmartHome.toggle(ctx, b.pkg)
            KeyAction.Original -> { if (keyCode == 0) return "このボタンは元の動作を呼び出せません"; passThrough = keyCode; return key(keyCode) }
            else -> Unit
        }
        return null
    }

    private const val KIDS = "キッズプロフィールでは使えません"
    const val CANT = "他のアプリの上から開くには Shizuku が必要です"
    /** The next press of this key goes to the app instead of our own binding. */
    @Volatile var passThrough = 0

    suspend fun key(code: Int): String? = when {
        !ShizukuManager.ready -> "Shizuku が必要です"
        ShizukuManager.injectKey(code) || ShizukuManager.tryExec("input keyevent $code")?.ok == true -> null
        else -> "ボタンを送れませんでした"
    }

    suspend fun app(ctx: Context, p: Prefs, pkg: String): String? {
        if (p.profile.let { it.kids && pkg !in it.allowed }) return "キッズプロフィールでは使えないアプリです"
        val i = App.instance.apps.launchIntent(pkg) ?: return "アプリが見つかりません"
        return if (open(ctx, i)) null else CANT
    }

    /** Starts [i] from the background: allowed while we are on screen or the overlay service runs, else only through Shizuku. */
    suspend fun open(ctx: Context, i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if ((FullCompile.visible.value || SidePanel.available) && withContext(Dispatchers.Main) { runCatching { ctx.startActivity(i) }.isSuccess }) return true
        val c = i.component?.flattenToShortString() ?: return false
        val extra = listOf(MainActivity.EXTRA_OPEN, MainActivity.EXTRA_QUERY).mapNotNull { k -> i.getStringExtra(k)?.let { " --es $k ${Parsers.shQuote(it)}" } }.joinToString("")
        return ShizukuManager.quietExec("am start -n ${Parsers.shQuote(c)}$extra")?.let { it.ok && "Error" !in it.out + it.err } == true
    }

    // ---- macros ----
    const val MAX_STEPS = 60
    /** Set while the user's button presses are being recorded. */
    val recording = MutableStateFlow<List<MacroStep>?>(null)
    private var lastKey = 0L

    fun record(code: Int) {
        val l = recording.value ?: return; val now = android.os.SystemClock.uptimeMillis()
        if (l.size >= MAX_STEPS) return
        recording.value = l + listOfNotNull(if (l.isEmpty()) null else MacroStep(StepKind.Wait, (now - lastKey).coerceIn(100, 8_000).toString()), MacroStep(StepKind.Key, code.toString()))
        lastKey = now
    }

    @Volatile private var running = false
    suspend fun macro(ctx: Context, m: Macro): String? {
        if (running) return "別のマクロを実行中です"
        running = true
        try {
            for (s in m.steps.take(MAX_STEPS)) {
                val bad = when (s.kind) {
                    StepKind.Key -> s.value.toIntOrNull()?.let { key(it) }
                    StepKind.Wait -> { delay((s.value.toLongOrNull() ?: 0).coerceIn(0, 60_000)); null }
                    // A macro never starts a macro: two could call each other for ever.
                    StepKind.Action -> KeyAction.entries.firstOrNull { it.name == s.value && it != KeyAction.Macro }?.let { run(ctx, KeyBinding(it)) }
                    StepKind.App -> app(ctx, App.instance.prefs.current(), s.value)
                    StepKind.Smart -> SmartHome.toggle(ctx, s.value)
                }
                if (bad != null) return bad
            }
        } finally { running = false }
        return null
    }
}

/** The panel over other apps, drawn by the overlay service. */
object SidePanel {
    val open = MutableStateFlow(false)
    @Volatile var available = false
}
