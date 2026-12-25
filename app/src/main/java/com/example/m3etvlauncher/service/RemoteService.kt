package com.example.m3etvlauncher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.m3etvlauncher.R
import com.example.m3etvlauncher.core.remote.RemoteServer
import com.example.m3etvlauncher.core.remote.RemoteStore

/** Keeps the phone remote working while another app is on screen. Runs only when the user turned it on. */
class RemoteService : Service() {
    private var server: RemoteServer? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ch = "remote"
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(ch, "スマホリモコン", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, ch).setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle(com.example.m3etvlauncher.core.tr("スマホリモコン")).setContentText(com.example.m3etvlauncher.core.tr("スマホからの操作を受け付けています")).setOngoing(true).build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(41, n)
        }.onFailure { stopSelf(); return START_NOT_STICKY }
        if (!RemoteStore.get(this).enabled) { stopSelf(); return START_NOT_STICKY }
        if (server == null) server = RemoteServer(applicationContext).also { s -> runCatching { s.start() }.onFailure { stopSelf() } }
        return START_STICKY
    }

    override fun onDestroy() { server?.stop(); server = null; super.onDestroy() }

    companion object {
        /** Starts or stops it to match the setting. Call while the app is on screen. */
        fun sync(ctx: Context) {
            val i = Intent(ctx, RemoteService::class.java)
            runCatching { if (RemoteStore.get(ctx).enabled) ctx.startForegroundService(i) else ctx.stopService(i) }
        }
    }
}
