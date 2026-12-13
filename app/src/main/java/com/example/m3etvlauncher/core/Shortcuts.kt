package com.example.m3etvlauncher.core

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process

/** App shortcuts (the long-press actions apps publish). Only the default launcher may read them. */
object Shortcuts {
    fun forApp(ctx: Context, pkg: String): List<ShortcutInfo> = runCatching {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
        if (!la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        (la.getShortcuts(q, Process.myUserHandle()) ?: emptyList()).filter { it.isEnabled }.sortedBy { it.rank }.take(5)
    }.getOrDefault(emptyList())

    fun start(ctx: Context, s: ShortcutInfo) = runCatching {
        ctx.getSystemService(LauncherApps::class.java)?.startShortcut(s.`package`, s.id, null, null, s.userHandle)
    }.isSuccess
}
