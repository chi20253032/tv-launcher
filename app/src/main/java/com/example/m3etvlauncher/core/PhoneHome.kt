package com.example.m3etvlauncher.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager
import com.example.m3etvlauncher.CompanionActivity
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.R
import com.example.m3etvlauncher.service.LauncherDream
import com.example.m3etvlauncher.service.LauncherIme
import com.example.m3etvlauncher.service.VolumeAccessibilityService
import com.example.m3etvlauncher.shizuku.LauncherSwitcher
import com.example.m3etvlauncher.shizuku.ShizukuManager
import java.io.File

/**
 * Since 8.0 a phone is a companion of the TV, not a home screen. The home, keyboard and screensaver parts are switched
 * off there, so Android goes back to the home the phone had. Never while that would leave the phone without a home.
 */
object PhoneHome {
    enum class State { Tv, Released, Stuck }

    private fun state(ctx: Context, c: Class<*>) = ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx, c))
    private fun set(ctx: Context, c: Class<*>, on: Boolean) = ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, c),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)

    /** Homes Android could show right now instead of ours. */
    private fun otherHomes(ctx: Context): List<String> = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        // The settings app has an empty stand-in that is no use as a home.
        .map { it.activityInfo.packageName }.filter { it != ctx.packageName && !it.endsWith(".settings") }

    fun isOurs(ctx: Context) = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName

    fun backupFile(ctx: Context) = File(ctx.filesDir, "phone_home_before_8.json")

    suspend fun release(ctx: Context): State {
        if (DeviceKind.isTv(ctx)) return State.Tv
        // The other parts first: they matter even when the home has to stay.
        set(ctx, LauncherDream::class.java, false); set(ctx, VolumeAccessibilityService::class.java, false)
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        if (imm?.enabledInputMethodList.orEmpty().any { it.packageName != ctx.packageName }) set(ctx, LauncherIme::class.java, false)
        if (state(ctx, MainActivity::class.java) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) return State.Released

        val prefs = App.instance.prefs
        // The old home's layout, for people who want to keep it.
        if (!backupFile(ctx).exists()) runCatching { prefs.raw()?.takeIf { prefs.current().onboardingDone }?.let { backupFile(ctx).writeText(it) } }
        if (otherHomes(ctx).isEmpty() && ShizukuManager.ready) {
            // Homes this app once switched off come back.
            val back = prefs.current().disabledLaunchers + LauncherSwitcher.findOtherHomes(ctx).map { it.packageName }
            val on = back.filter { LauncherSwitcher.enable(it).ok }.toSet()
            prefs.update { it.copy(disabledLaunchers = it.disabledLaunchers - on) }
        }
        if (otherHomes(ctx).isEmpty()) return State.Stuck
        val was = isOurs(ctx)
        set(ctx, MainActivity::class.java, false)
        if (was) tell(ctx)
        return State.Released
    }

    /** A box that does not say it is a TV becomes one, or stops being one. */
    suspend fun useAsTv(ctx: Context, on: Boolean) {
        DeviceKind.setTv(ctx, on)
        if (on) listOf(MainActivity::class.java, LauncherIme::class.java, LauncherDream::class.java, VolumeAccessibilityService::class.java).forEach { set(ctx, it, true) } else release(ctx)
    }

    private fun tell(ctx: Context) = runCatching {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("news", tr("お知らせ"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(80, Notification.Builder(ctx, "news").setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle(tr("ホーム画面を元に戻しました"))
            .setStyle(Notification.BigTextStyle().bigText(tr("8.0 から、スマホでは「テレビと連携するアプリ」になりました。ホームは前に使っていたものに戻っています。")))
            .setContentIntent(PendingIntent.getActivity(ctx, 80, Intent(ctx, CompanionActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build())
    }
}
