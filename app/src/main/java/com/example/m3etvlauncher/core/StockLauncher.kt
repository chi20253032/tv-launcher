package com.example.m3etvlauncher.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState

/**
 * Opens the device's own launcher as a normal app, without making it the default home.
 * If it was disabled (by "replace launcher"), it is enabled just for this visit and
 * disabled again when the user comes back to us.
 */
object StockLauncher {
    private const val PREFS = "stock_launcher"
    private const val KEY = "redisable"

    /** Explicit intent for [pkg]'s home activity (or its TV launch activity). */
    fun intentFor(ctx: Context, pkg: String): Intent? {
        val pm = ctx.packageManager
        val flags = LauncherSwitcher.ANY_STATE
        val home = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg), flags).firstOrNull()
            ?: pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(pkg), flags).firstOrNull()
            ?: pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), flags).firstOrNull()
            ?: return null
        return Intent(Intent.ACTION_MAIN)
            .setClassName(pkg, home.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }

    suspend fun open(ctx: Context, pkg: String, label: String): String {
        val intent = intentFor(ctx, pkg) ?: return "$label を開けませんでした（起動できる画面がありません）"
        if (!LauncherSwitcher.isEnabled(ctx, pkg)) {
            ShizukuManager.refresh()
            if (ShizukuManager.state.value != ShizukuState.Ready) return "$label は無効化されています。開くには Shizuku が必要です"
            val r = LauncherSwitcher.enable(pkg)
            if (!r.ok) return "$label を一時的に有効にできませんでした: ${r.err.ifBlank { r.out }}"
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, pkg).apply()
        }
        return runCatching { ctx.startActivity(intent); "$label を開きました（ホームボタンでこのランチャーに戻ります）" }
            .getOrElse { "$label を開けませんでした: ${it.message}" }
    }

    /** Called when we are shown again: put back a launcher we enabled only for a visit. */
    suspend fun restoreDisabled(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pkg = sp.getString(KEY, null) ?: return
        if (ShizukuManager.state.value != ShizukuState.Ready) return
        ShizukuManager.exec("am force-stop $pkg")
        if (LauncherSwitcher.disable(pkg).ok) sp.edit().remove(KEY).apply()
    }

    fun pendingRedisable(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
}
