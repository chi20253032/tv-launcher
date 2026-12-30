package com.example.m3etvlauncher.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import com.example.m3etvlauncher.core.remote.OnScreen
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.ThemeMode
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

enum class TriggerKind(val label: String) { Time("時刻になったら"), App("アプリを開いたら"), Hdmi("HDMI がつながったら") }
enum class DoKind(val label: String) { OpenApp("アプリを開く"), Volume("音量を変える"), Brightness("画面の明るさを変える"), Theme("明るさのテーマを変える"), Eco("省エネモードを切り替える"), ScreenOff("画面を消す") }

/** [value]: a package, a percentage, a ThemeMode name, or on/off, depending on [kind]. */
@Serializable data class RuleAction(val kind: DoKind, val value: String = "")

/** "When this happens, do these." Made by the user; the app never adds one by itself. */
@Serializable data class Rule(
    val id: String = java.util.UUID.randomUUID().toString(), val name: String = "", val enabled: Boolean = true,
    val on: TriggerKind = TriggerKind.Time,
    /** Minutes after midnight. */
    val minute: Int = 22 * 60,
    /** Calendar days (1 = Sunday); empty = every day. */
    val days: Set<Int> = emptySet(),
    /** App package or HDMI input id ("" = any HDMI). */
    val target: String = "",
    val actions: List<RuleAction> = emptyList(),
) {
    fun runsOn(day: Int) = days.isEmpty() || day in days
}

@Serializable data class RuleLog(val time: Long, val name: String, val result: String)

/** A programme the user wants to be told about. */
@Serializable data class Reminder(val channelId: Long, val channel: String, val title: String, val start: Long)

object Automation {
    /** The next moment after [now] at which a time rule is due. */
    fun nextTime(rules: List<Rule>, now: Calendar): Long? = rules.filter { it.enabled && it.on == TriggerKind.Time }.mapNotNull { r ->
        (0..7).firstNotNullOfOrNull { d ->
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, d); set(Calendar.HOUR_OF_DAY, r.minute / 60); set(Calendar.MINUTE, r.minute % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            c.timeInMillis.takeIf { it > now.timeInMillis && r.runsOn(c.get(Calendar.DAY_OF_WEEK)) }
        }
    }.minOrNull()

    /** Time rules due after [from] up to and including [to]. */
    fun due(rules: List<Rule>, from: Long, to: Long): List<Rule> = rules.filter { r ->
        val c = Calendar.getInstance().apply { timeInMillis = from }
        nextTime(listOf(r), c)?.let { it <= to } == true
    }

    private val json = Json { ignoreUnknownKeys = true }
    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "rule_log.json")
    val log = MutableStateFlow<List<RuleLog>>(emptyList())
    private val lock = Mutex()
    /** A time rule later than this is skipped: a TV switched on in the morning must not run last night's rule. */
    private const val LATE_MS = 10 * 60_000L

    private fun sp(ctx: Context) = ctx.getSharedPreferences("automation", Context.MODE_PRIVATE)

    /** Keeps alarms and watchers in step with the saved rules. */
    fun start(app: App) {
        log.value = runCatching { json.decodeFromString(ListSerializer(RuleLog.serializer()), file(app).readText()) }.getOrDefault(emptyList())
        app.scope.launch { app.prefs.prefs.map { p -> p.rules to p.reminders }.distinctUntilChanged().collectLatest { (rules, reminders) ->
            schedule(app, rules, reminders)
            watchHdmi(app, rules.any { it.enabled && it.on == TriggerKind.Hdmi })
            if (rules.any { it.enabled && it.on == TriggerKind.App }) watchApps(app, rules)
        } }
    }

    private fun alarm(ctx: Context) = PendingIntent.getBroadcast(ctx, 3, Intent(ctx, AutomationReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    const val ACTION = "com.example.m3etvlauncher.AUTOMATION"

    private fun schedule(ctx: Context, rules: List<Rule>, reminders: List<Reminder>) {
        val now = System.currentTimeMillis()
        val next = listOfNotNull(nextTime(rules, Calendar.getInstance()), reminders.map { it.start - REMIND_MS }.filter { it > now }.minOrNull()).minOrNull()
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(alarm(ctx))
        if (sp(ctx).getLong("last", 0) == 0L) sp(ctx).edit().putLong("last", now).apply()
        if (next != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm(ctx))
    }
    const val REMIND_MS = 60_000L

    /** The alarm went off (or the clock changed): run what is due and set the next one. */
    suspend fun tick(app: App) {
        val p = app.prefs.current(); val now = System.currentTimeMillis()
        val due = lock.withLock {
            val last = sp(app).getLong("last", now).coerceIn(now - LATE_MS, now)
            sp(app).edit().putLong("last", now).commit()
            due(p.rules, last, now)
        }
        due.forEach { run(app, it) }
        val soon = p.reminders.filter { now >= it.start - REMIND_MS - 5_000 }
        soon.filter { now < it.start + LATE_MS }.forEach { r -> remind(app, r) }
        if (soon.isNotEmpty()) app.prefs.update { it.copy(reminders = it.reminders - soon.toSet()) }
        else schedule(app, p.rules, p.reminders)
    }

    private suspend fun remind(ctx: Context, r: Reminder) = OnScreen.show(ctx, OnScreen.Note("まもなく始まります", r.title, r.channel))

    suspend fun run(ctx: Context, rule: Rule) {
        val results = rule.actions.map { a -> a.kind.label + ": " + (runCatching { act(ctx, a) }.getOrElse { it.message ?: "失敗" }) }
        lock.withLock {
            log.value = (listOf(RuleLog(System.currentTimeMillis(), rule.name, results.joinToString("、").ifBlank { "動作がありません" })) + log.value).take(50)
            runCatching { file(ctx).writeText(json.encodeToString(ListSerializer(RuleLog.serializer()), log.value)) }
        }
    }

    private suspend fun act(ctx: Context, a: RuleAction): String {
        val prefs = App.instance.prefs
        when (a.kind) {
            DoKind.OpenApp -> {
                val i = App.instance.apps.launchIntent(a.value) ?: return "アプリが見つかりません"
                if (prefs.current().profile.let { it.kids && a.value !in it.allowed }) return "キッズプロフィールでは使えないアプリです"
                if (FullCompile.visible.value) { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return "OK" }
                val c = i.component?.flattenToShortString() ?: return "アプリが見つかりません"
                return if (ShizukuManager.tryExec("am start -n ${Parsers.shQuote(c)}")?.ok == true) "OK" else "Shizuku が必要です"
            }
            DoKind.Volume -> {
                val am = ctx.getSystemService(AudioManager::class.java); val s = AudioManager.STREAM_MUSIC
                am.setStreamVolume(s, (am.getStreamMaxVolume(s) * a.value.toInt().coerceIn(0, 100) + 50) / 100, 0)
            }
            DoKind.Brightness -> {
                val v = (a.value.toInt().coerceIn(1, 100) * 255 / 100).coerceAtLeast(1)
                if (android.provider.Settings.System.canWrite(ctx)) {
                    android.provider.Settings.System.putInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                    android.provider.Settings.System.putInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, v)
                } else return if (ShizukuManager.tryExec("settings put system screen_brightness_mode 0; settings put system screen_brightness $v")?.ok == true) "OK" else "Shizuku が必要です"
            }
            DoKind.Theme -> { val m = ThemeMode.valueOf(a.value); prefs.update { it.copy(themeMode = m) } }
            DoKind.Eco -> prefs.update { it.copy(ecoMode = a.value == "on") }
            DoKind.ScreenOff -> return if (ShizukuManager.tryExec("input keyevent 223")?.ok == true) "OK" else "Shizuku が必要です"
        }
        return "OK"
    }

    /** Looks at which app came to the front, only while such a rule exists and the screen is on. */
    private suspend fun watchApps(ctx: Context, rules: List<Rule>) {
        val usm = ctx.getSystemService(UsageStatsManager::class.java); val pm = ctx.getSystemService(PowerManager::class.java)
        var from = System.currentTimeMillis(); var front: String? = null
        while (true) {
            delay(3_000)
            val now = System.currentTimeMillis()
            if (!pm.isInteractive) { from = now; continue }
            val ev = runCatching { usm.queryEvents(from, now) }.getOrNull(); from = now
            val e = UsageEvents.Event()
            while (ev?.hasNextEvent() == true) {
                ev.getNextEvent(e)
                @Suppress("DEPRECATION")
                if (e.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND || e.packageName == front) continue
                front = e.packageName
                val day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK); val pkg = e.packageName
                rules.filter { it.enabled && it.on == TriggerKind.App && it.target == pkg && it.runsOn(day) }.forEach { run(ctx, it) }
            }
        }
    }

    private var hdmi: TvInputManager.TvInputCallback? = null
    private fun watchHdmi(app: App, on: Boolean) {
        val tim = app.getSystemService(TvInputManager::class.java) ?: return
        if (!on) { hdmi?.let { runCatching { tim.unregisterCallback(it) } }; hdmi = null; return }
        if (hdmi != null) return
        val c = object : TvInputManager.TvInputCallback() {
            override fun onInputStateChanged(inputId: String, state: Int) {
                if (state != TvInputManager.INPUT_STATE_CONNECTED || runCatching { tim.getTvInputInfo(inputId)?.type }.getOrNull() != TvInputInfo.TYPE_HDMI) return
                app.scope.launch {
                    val day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                    app.prefs.current().rules.filter { it.enabled && it.on == TriggerKind.Hdmi && (it.target.isBlank() || it.target == inputId) && it.runsOn(day) }.forEach { run(app, it) }
                }
            }
        }
        if (runCatching { tim.registerCallback(c, Handler(Looper.getMainLooper())) }.isSuccess) hdmi = c
    }
}

/** Alarms, start-up and clock changes. */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val done = goAsync()
        App.instance.scope.launch { try {
            // On a phone the home, keyboard and the like are handed back right after the update.
            if (!DeviceKind.isTv(ctx)) { if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED || i.action == Intent.ACTION_BOOT_COMPLETED) PhoneHome.release(ctx.applicationContext) } else Automation.tick(App.instance)
        } finally { done.finish() } }
    }
}
