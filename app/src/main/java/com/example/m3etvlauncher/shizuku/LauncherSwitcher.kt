package com.example.m3etvlauncher.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** A launcher (HOME handler) other than ours. */
data class HomeApp(val packageName: String, val label: String, val known: Boolean)

object LauncherSwitcher {

    /** Stock launchers we know of. */
    val KNOWN_STOCK = setOf(
        "com.google.android.apps.tv.launcherx",   // Google TV
        "com.google.android.tvlauncher",          // Android TV home
        "com.google.android.leanbacklauncher",    // Legacy leanback
        "com.amazon.tv.launcher",                 // Fire TV
        "com.android.tv.launcher",
        "com.mitv.tvhome",                        // Xiaomi
        "com.tcl.tvhome",
        "com.sony.dtv.tvlauncher",
    )

    /** Packages that must never be disabled (setup / fallback). */
    private val NEVER = setOf("com.android.settings", "com.android.tv.settings")

    fun findOtherHomes(context: Context): List<HomeApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val handlers = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        val installedKnown = KNOWN_STOCK.mapNotNull { pkg ->
            runCatching { pm.getApplicationInfo(pkg, ANY_STATE) }.getOrNull()
                ?.let { pkg to pm.getApplicationLabel(it).toString() }
        }
        return (handlers + installedKnown)
            .distinctBy { it.first }
            .filter { it.first != context.packageName && it.first !in NEVER }
            .map { (pkg, label) -> HomeApp(pkg, label, pkg in KNOWN_STOCK) }
            .sortedByDescending { it.known }
    }

    /** Include disabled packages in lookups. */
    const val ANY_STATE = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS

    fun isEnabled(context: Context, pkg: String): Boolean = runCatching {
        val pm = context.packageManager
        pm.getApplicationInfo(pkg, ANY_STATE).enabled &&
            pm.getApplicationEnabledSetting(pkg).let {
                it == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || it == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
    }.getOrDefault(false)

    suspend fun setAsDefaultHome(context: Context): ShellResult {
        val component = "${context.packageName}/${com.example.m3etvlauncher.MainActivity::class.java.name}"
        // Android 10+: role based. Fallback to set-home-activity.
        val role = ShizukuManager.exec(
            "cmd role add-role-holder --user 0 android.app.role.HOME ${context.packageName}"
        )
        val home = ShizukuManager.exec("cmd package set-home-activity --user 0 $component")
        return if (role.ok || home.ok) home.copy(code = 0) else home
    }

    suspend fun disable(pkg: String): ShellResult =
        ShizukuManager.exec("pm disable-user --user 0 $pkg")

    suspend fun enable(pkg: String): ShellResult =
        ShizukuManager.exec("pm enable --user 0 $pkg")
}
