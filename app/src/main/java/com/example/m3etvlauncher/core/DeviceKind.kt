package com.example.m3etvlauncher.core

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.example.m3etvlauncher.data.UiMode
import kotlinx.coroutines.runBlocking

/** TV or phone/tablet: a TV gets the home screen, anything with touch gets the companion app. */
object DeviceKind {
    /** What the device says about itself. */
    fun saysTv(ctx: Context): Boolean {
        val pm = ctx.packageManager
        return ctx.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || pm.hasSystemFeature("android.hardware.type.television")
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("device", Context.MODE_PRIVATE)

    /** Some boxes don't say that they are TVs; there the user's choice counts. */
    fun isTv(ctx: Context): Boolean {
        if (saysTv(ctx)) return true
        val s = sp(ctx)
        // Chosen as "テレビ" in a version before 8.0: read once, then remembered.
        if (!s.contains("tv")) s.edit().putBoolean("tv", runCatching { runBlocking { App.instance.prefs.current() }.uiMode == UiMode.Tv }.getOrDefault(false)).apply()
        return s.getBoolean("tv", false)
    }

    fun setTv(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("tv", on).commit() }
}
