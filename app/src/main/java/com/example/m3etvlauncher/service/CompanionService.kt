package com.example.m3etvlauncher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.example.m3etvlauncher.CompanionActivity
import com.example.m3etvlauncher.R
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.DeviceKind
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteClient
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.RemoteLayoutStore
import com.example.m3etvlauncher.core.remote.RemoteOnce
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.core.remote.remoteJson
import com.example.m3etvlauncher.core.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The TV remote in the notification area and on the lock screen. Runs only when the user turned it on. */
class CompanionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private var client: RemoteClient? = null
    private var info: TvInfo? = null; private var track: NowPlaying.Track? = null; private var asked = 0L
    override fun onBind(intent: Intent?): IBinder? = null

    private fun current(): Peer? = RemoteStore.get(this).let { d -> d.tvs.firstOrNull { it.id == d.current } ?: d.tvs.firstOrNull() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(NotificationChannel("companion", tr("テレビのリモコン"), NotificationManager.IMPORTANCE_LOW))
            createNotificationChannel(NotificationChannel("family", tr("家族からのお願い"), NotificationManager.IMPORTANCE_HIGH))
        }
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(NOTE, note()) }.onFailure { stopSelf(); return START_NOT_STICKY }
        if (!RemoteLayoutStore.get(this).notification || current() == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        if (session == null) { begin(); scope.launch { watch() } }
        return START_STICKY
    }

    private fun begin() {
        session = MediaSession(this, "tv").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = key(RemoteKey.PlayPause); override fun onPause() = key(RemoteKey.PlayPause)
                override fun onSkipToNext() = media(NowPlaying.Command.Next); override fun onSkipToPrevious() = media(NowPlaying.Command.Previous)
            }); isActive = true
        }
        client = RemoteClient(applicationContext, scope)
    }
    private fun send(r: Request) { val t = current() ?: return; client?.send(t, r) }
    private fun key(k: RemoteKey) = send(Request("key", k.name)); private fun media(c: NowPlaying.Command) = send(Request("media", c.name))

    private suspend fun watch() {
        val watcher = RemoteClient(applicationContext, scope); var misses = 0
        try { while (true) {
            val t = current() ?: break
            val r = watcher.query(t, Request("state", info?.seq?.toString().orEmpty()), 40_000).getOrNull()
            if (r == null || !r.ok) {
                misses++; if (info != null && misses > 1) { info = null; track = null; show() }
                // Away from home there is nothing to find: ask less and less often.
                delay(minOf(5 * 60_000L, 5_000L shl minOf(misses, 6))); continue
            }
            misses = 0; info = runCatching { remoteJson.decodeFromString(TvInfo.serializer(), r.message) }.getOrNull()
            track = client?.nowPlaying(t, track); show(); info?.ask?.let(::ask)
        } } finally { watcher.close() }
    }

    private fun show() {
        val s = session ?: return; val t = track; val i = info
        s.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t?.title?.ifBlank { null } ?: i?.appName?.ifBlank { null } ?: current()?.name.orEmpty())
            .putString(MediaMetadata.METADATA_KEY_ARTIST, t?.artist?.ifBlank { null } ?: current()?.name.orEmpty()).putLong(MediaMetadata.METADATA_KEY_DURATION, t?.duration?.takeIf { it > 0 } ?: -1).apply { t?.art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }.build())
        s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (t?.playing == true) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, t?.positionNow() ?: 0, t?.speed ?: 1f).build())
        // With this the phone's volume buttons turn the TV up and down, also while the screen is locked.
        if (i != null && i.maxVolume > 0) s.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_ABSOLUTE, i.maxVolume, i.volume) {
            override fun onAdjustVolume(d: Int) { if (d != 0) { currentVolume = (currentVolume + d).coerceIn(0, maxVolume); key(if (d > 0) RemoteKey.VolumeUp else RemoteKey.VolumeDown) } }
            override fun onSetVolumeTo(v: Int) { currentVolume = v; send(Request("volume", v.toString())) }
        }) else s.setPlaybackToLocal(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
        getSystemService(NotificationManager::class.java).notify(NOTE, note())
    }

    private fun note(): Notification {
        val t = track; val i = info; val name = current()?.name.orEmpty()
        fun act(icon: Int, label: String, r: Request, n: Int) = Notification.Action.Builder(Icon.createWithResource(this, icon), tr(label), RemoteCommand.intent(this, r, n)).build()
        return Notification.Builder(this, "companion").setSmallIcon(R.drawable.ic_remote).setContentTitle(t?.title?.ifBlank { null } ?: name.ifBlank { tr("テレビのリモコン") })
            .setContentText(if (i == null) tr("テレビにつながっていません") else i.appName.ifBlank { name }).setOngoing(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(this, 81, Intent(this, CompanionActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(act(R.drawable.ic_vol_down, "音量を下げる", Request("key", "VolumeDown"), 1)).addAction(act(R.drawable.ic_play_pause, "再生・一時停止", Request("key", "PlayPause"), 2)).addAction(act(R.drawable.ic_vol_up, "音量を上げる", Request("key", "VolumeUp"), 3))
            .addAction(act(R.drawable.ic_home, "ホーム", Request("key", "Home"), 4)).addAction(act(R.drawable.ic_power, "画面オフ", Request("key", "Sleep"), 5))
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2).also { st -> session?.let { st.setMediaSession(it.sessionToken) } }).build()
    }

    private fun ask(a: com.example.m3etvlauncher.core.remote.Ask) {
        if (a.id == asked) return; asked = a.id
        fun act(label: String, m: Int, n: Int) = Notification.Action.Builder(null as Icon?, tr(label), RemoteCommand.intent(this, Request("grant", "$m"), n, cancel = ASK)).build()
        getSystemService(NotificationManager::class.java).notify(ASK, Notification.Builder(this, "family").setSmallIcon(R.drawable.ic_remote).setContentTitle(tr("${a.profile} さんが「あと ${a.minutes} 分」とお願いしています")).setContentText(current()?.name.orEmpty())
            .addAction(act("${a.minutes} 分のばす", a.minutes, 11)).addAction(act("今日はおしまい", 0, 12)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this, 81, Intent(this, CompanionActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
    }

    override fun onDestroy() { scope.cancel(); client?.close(); session?.release(); session = null; super.onDestroy() }

    companion object {
        const val NOTE = 82; const val ASK = 83
        fun sync(ctx: Context) {
            if (DeviceKind.isTv(ctx)) return
            val i = Intent(ctx, CompanionService::class.java)
            runCatching { if (RemoteLayoutStore.get(ctx).notification && RemoteStore.get(ctx).tvs.isNotEmpty()) ctx.startForegroundService(i) else ctx.stopService(i) }
        }
    }
}

/** A press on the notification or the widget. Not exported: only this app can send one. */
class RemoteCommand : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val r = Request(i.getStringExtra("op") ?: return, i.getStringExtra("value").orEmpty())
        i.getIntExtra("cancel", 0).takeIf { it != 0 }?.let { ctx.getSystemService(NotificationManager::class.java).cancel(it) }
        val done = goAsync(); val d = RemoteStore.get(ctx); val tv = d.tvs.firstOrNull { it.id == d.current } ?: d.tvs.firstOrNull()
        App.instance.scope.launch { try {
            val a = tv?.let { kotlinx.coroutines.withTimeoutOrNull(8_500) { RemoteOnce.with(ctx.applicationContext, it, search = r.op == "grant" ) { l -> l.ask(r) }.getOrNull() } }
            if (a?.ok != true) kotlinx.coroutines.withContext(Dispatchers.Main) { android.widget.Toast.makeText(ctx, tr(a?.message?.ifBlank { null } ?: "テレビにつながりません"), android.widget.Toast.LENGTH_SHORT).show() }
        } finally { done.finish() } }
    }
    companion object {
        fun intent(ctx: Context, r: Request, n: Int, cancel: Int = 0): PendingIntent = PendingIntent.getBroadcast(ctx, 900 + n, Intent(ctx, RemoteCommand::class.java).putExtra("op", r.op).putExtra("value", r.value).putExtra("cancel", cancel), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
