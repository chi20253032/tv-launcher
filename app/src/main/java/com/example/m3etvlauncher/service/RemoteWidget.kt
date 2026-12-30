package com.example.m3etvlauncher.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.m3etvlauncher.CompanionActivity
import com.example.m3etvlauncher.R
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.Request

/** A small remote on the phone's home screen. */
class RemoteWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { m.updateAppWidget(it, views(ctx)) }

    companion object {
        private val KEYS = listOf(R.id.w_up to RemoteKey.Up, R.id.w_down to RemoteKey.Down, R.id.w_left to RemoteKey.Left, R.id.w_right to RemoteKey.Right, R.id.w_ok to RemoteKey.Ok, R.id.w_back to RemoteKey.Back, R.id.w_home to RemoteKey.Home,
            R.id.w_play to RemoteKey.PlayPause, R.id.w_volup to RemoteKey.VolumeUp, R.id.w_voldown to RemoteKey.VolumeDown, R.id.w_power to RemoteKey.Sleep)
        fun views(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_remote).apply {
            KEYS.forEachIndexed { i, (id, k) -> setOnClickPendingIntent(id, RemoteCommand.intent(ctx, Request("key", k.name), 30 + i)) }
            setOnClickPendingIntent(R.id.w_open, PendingIntent.getActivity(ctx, 84, Intent(ctx, CompanionActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        }
        /** Asks the home screen to add it; false where that isn't possible. */
        fun pin(ctx: Context): Boolean = AppWidgetManager.getInstance(ctx).let { m -> m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(ctx, RemoteWidget::class.java), null, null) }
    }
}
