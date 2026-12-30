package com.example.m3etvlauncher.core

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.example.m3etvlauncher.BuildConfig
import com.example.m3etvlauncher.core.remote.RemoteServer
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.data.Guide
import com.example.m3etvlauncher.service.NotificationService
import com.example.m3etvlauncher.service.RemoteService
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import java.io.File

/** Looks at what the launcher depends on. [Item.fix] repairs it and returns what went wrong, or null. */
object SelfCheck {
    class Item(val name: String, val ok: Boolean, val state: String, val open: Route? = null, val fix: (suspend () -> String?)? = null)

    suspend fun run(ctx: Context): List<Item> {
        val p = App.instance.prefs.current(); ShizukuManager.refresh()
        val ready = ShizukuManager.ready
        val lines = Privileges.diagnose(ctx).toMap()
        val needs = "Shizuku を起動してから、もう一度押してください"
        fun keep(k: String) = ctx.getSharedPreferences("keep", Context.MODE_PRIVATE).getBoolean(k, false)
        suspend fun grant(name: String): String? = if (!ready) needs else if (Privileges.grantAll(ctx).firstOrNull { it.first == name }?.second == true) null else "許可できませんでした"
        return buildList {
            val st = ShizukuManager.state.value
            add(Item("Shizuku", ready, when (st) { ShizukuState.Ready -> "使えます"; ShizukuState.NoPermission -> "許可が必要です"; else -> "起動していません。Shizuku アプリを開いて開始してください" }, Route.ShizukuDiag,
                if (st == ShizukuState.NoPermission) ({ if (ShizukuManager.requestPermission()) null else "Shizuku アプリ側で許可してください" }) else null))
            // Only told, never changed by itself: using another home is the user's choice.
            val home = lines["デフォルトのホーム"].orEmpty()
            add(Item("標準のホーム", true, home, Route.LauncherSettings))
            add(Item("通知の読み取り", NotificationService.connected.value, if (NotificationService.connected.value) "使えます" else "許可がないため、通知と再生中カードが出ません", fix = { grant("通知の読み取り") }))
            add(Item("使用状況", lines["使用状況へのアクセス"] == "許可済み", lines["使用状況へのアクセス"].orEmpty(), Route.Usage, fix = { grant("使用状況") }))
            if (Privileges.overlayNeeded(p)) Privileges.overlayEnabled(ctx).let { on -> add(Item("連携サービス（ボタン・音量）", on && SidePanel.available, if (on && SidePanel.available) "動いています" else if (on) "オンですが止まっています" else "オフになっています", Route.Learned, fix = {
                if (!ready) needs else { if (on) { Privileges.enableVolumeOverlay(ctx, false); kotlinx.coroutines.delay(500) }; if (Privileges.enableVolumeOverlay(ctx, true)) { kotlinx.coroutines.delay(1_500); null } else "オンにできませんでした" } })) }
            if (keep("keyboard")) Privileges.isKeyboardSelected(ctx).let { on -> add(Item("M3E キーボード", on, if (on) "使用中" else "別のキーボードに変わっています", Route.Keyboard, fix = { Privileges.enableKeyboard(ctx) })) }
            if (keep("screensaver")) (lines["スクリーンセーバー"] == "M3E を使用中").let { on -> add(Item("スクリーンセーバー", on, lines["スクリーンセーバー"].orEmpty(), fix = { if (!ready) needs else if (Privileges.enableScreensaver(ctx)) null else "変えられませんでした" })) }
            if (RemoteStore.get(ctx).enabled) (RemoteServer.port > 0).let { on -> add(Item("スマホとの連携", on, if (on) "待ち受けています" else "止まっています", Route.Remote, fix = { RemoteService.sync(ctx); kotlinx.coroutines.delay(1_500); if (RemoteServer.port > 0) null else "始められませんでした" })) }
            if (ctx.packageManager.hasSystemFeature("android.software.live_tv")) Guide.diagnose(ctx).let { g -> add(Item("番組表", g.trouble == Guide.Trouble.None, g.trouble.title, Route.Guide, if (g.trouble == Guide.Trouble.Permission) ({ grant("番組情報") }) else null)) }
            val free = StatFs(Environment.getDataDirectory().path).availableBytes / 1024 / 1024
            add(Item("空き容量", free > 500, "$free MB", Route.Storage, if (free <= 500) ({ File(ctx.cacheDir, "incoming").deleteRecursively(); null }) else null))
        }
    }
}

/** The settings as they were just before the last update, so a bad update can be undone. */
object SettingsUndo {
    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "settings_before_update.json")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("settings_undo", Context.MODE_PRIVATE)

    /** Call at start-up: keeps a copy when the version changed since the last start. */
    suspend fun onStart(ctx: Context) {
        val s = sp(ctx); val last = s.getString("version", null)
        if (last == BuildConfig.VERSION_NAME) return
        val p = App.instance.prefs
        if (p.current().onboardingDone) runCatching { p.raw()?.let { file(ctx).writeText(it); s.edit().putString("from", last ?: "前のバージョン").apply() } }
        s.edit().putString("version", BuildConfig.VERSION_NAME).apply()
    }
    /** The version it was saved in, or null when there is nothing to go back to. */
    fun available(ctx: Context): String? = if (file(ctx).exists()) sp(ctx).getString("from", null) else null
    suspend fun restore(ctx: Context): Boolean = runCatching { App.instance.prefs.putRaw(file(ctx).readText()) }.getOrDefault(false)
}
