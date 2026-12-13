package com.example.m3etvlauncher.core

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context

/** Hosts home-screen widgets (phone UI). One host for the app; ids are stored in Prefs.phoneWidgets. */
object Widgets {
    private const val HOST_ID = 1024
    @Volatile private var hostRef: AppWidgetHost? = null

    fun host(ctx: Context): AppWidgetHost = hostRef ?: synchronized(this) {
        hostRef ?: AppWidgetHost(ctx.applicationContext, HOST_ID).also { hostRef = it }
    }

    fun manager(ctx: Context): AppWidgetManager = AppWidgetManager.getInstance(ctx)

    fun info(ctx: Context, id: Int): AppWidgetProviderInfo? = runCatching { manager(ctx).getAppWidgetInfo(id) }.getOrNull()

    /** Every installed widget, sorted by app then widget name. */
    fun providers(ctx: Context): List<AppWidgetProviderInfo> = runCatching {
        manager(ctx).installedProviders.sortedWith(compareBy({ appLabel(ctx, it) }, { it.loadLabel(ctx.packageManager) }))
    }.getOrDefault(emptyList())

    fun appLabel(ctx: Context, info: AppWidgetProviderInfo): String = runCatching {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(info.provider.packageName, 0)).toString()
    }.getOrDefault(info.provider.packageName)

    /** Default height in rows of ~100dp from the widget's minimum height. */
    fun defaultRows(ctx: Context, info: AppWidgetProviderInfo): Int {
        val dp = info.minHeight / ctx.resources.displayMetrics.density
        return (dp / 100f).toInt().coerceIn(1, 4) + if (dp % 100f > 40f) 1 else 0
    }

    fun start(ctx: Context) = runCatching { host(ctx).startListening() }
    fun stop(ctx: Context) = runCatching { host(ctx).stopListening() }
    fun delete(ctx: Context, id: Int) = runCatching { host(ctx).deleteAppWidgetId(id) }
}
