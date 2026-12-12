package com.example.m3etvlauncher.core

import android.content.Context
import android.os.Build
import com.example.m3etvlauncher.shizuku.ShizukuManager

/** Grants every permission/role our features need, using Shizuku. */
object Privileges {
    private fun c(ctx: Context, cls: String) = "${ctx.packageName}/$cls"

    suspend fun grantAll(ctx: Context): List<Pair<String, Boolean>> {
        val pkg = ctx.packageName
        val results = mutableListOf<Pair<String, Boolean>>()
        suspend fun run(label: String, cmd: String) {
            results += label to (ShizukuManager.tryExec(cmd)?.ok == true)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            run("Bluetooth 接続", "pm grant $pkg android.permission.BLUETOOTH_CONNECT")
            run("Bluetooth スキャン", "pm grant $pkg android.permission.BLUETOOTH_SCAN")
        }
        run("マイク", "pm grant $pkg android.permission.RECORD_AUDIO")
        if (Build.VERSION.SDK_INT >= 33) run("写真", "pm grant $pkg android.permission.READ_MEDIA_IMAGES")
        else run("写真", "pm grant $pkg android.permission.READ_EXTERNAL_STORAGE")
        run("番組情報", "pm grant $pkg com.android.providers.tv.permission.READ_EPG_DATA")
        run("使用状況", "appops set $pkg GET_USAGE_STATS allow")
        run("通知の読み取り", "cmd notification allow_listener ${c(ctx, "com.example.m3etvlauncher.service.NotificationService")}")
        run("設定の書き込み", "appops set $pkg WRITE_SETTINGS allow")
        return results
    }

    suspend fun enableVolumeOverlay(ctx: Context, enable: Boolean): Boolean {
        val comp = c(ctx, "com.example.m3etvlauncher.service.VolumeAccessibilityService")
        val cur = ShizukuManager.tryExec("settings get secure enabled_accessibility_services")?.out?.trim()
            ?.takeIf { it != "null" }.orEmpty()
        val set = cur.split(':').filter { it.isNotBlank() }.toMutableSet()
        if (enable) set += comp else set -= comp
        val r1 = ShizukuManager.tryExec("settings put secure enabled_accessibility_services '${set.joinToString(":")}'")
        val r2 = ShizukuManager.tryExec("settings put secure accessibility_enabled ${if (set.isEmpty()) 0 else 1}")
        return r1?.ok == true && r2?.ok == true
    }

    suspend fun enableKeyboard(ctx: Context): Boolean {
        val comp = c(ctx, "com.example.m3etvlauncher.service.LauncherIme")
        return ShizukuManager.tryExec("ime enable $comp && ime set $comp")?.ok == true
    }

    suspend fun enableScreensaver(ctx: Context): Boolean {
        val comp = c(ctx, "com.example.m3etvlauncher.service.LauncherDream")
        return ShizukuManager.tryExec(
            "settings put secure screensaver_components $comp && settings put secure screensaver_enabled 1"
        )?.ok == true
    }
}
