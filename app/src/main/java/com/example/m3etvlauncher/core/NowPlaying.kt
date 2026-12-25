package com.example.m3etvlauncher.core

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.m3etvlauncher.service.NotificationService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What is playing on this device, from the media sessions apps publish. Needs the notification access we already use. */
object NowPlaying {
    data class Track(
        val pkg: String, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean,
        val position: Long, val duration: Long, val speed: Float, val at: Long,
        val canPrev: Boolean, val canNext: Boolean, val canSeek: Boolean,
    ) {
        /** Where playback is now: the session only reports changes, so time since then is added. */
        fun positionNow(now: Long = SystemClock.elapsedRealtime()): Long {
            val p = if (playing) position + ((now - at) * speed).toLong() else position
            return if (duration > 0) p.coerceIn(0, duration) else p.coerceAtLeast(0)
        }
    }

    enum class Command { PlayPause, Next, Previous, Back10, Forward10, Stop }

    private val _track = MutableStateFlow<Track?>(null)
    val track = _track.asStateFlow()
    private val main = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = publish()
    }

    fun start(ctx: Context) = main.post {
        if (manager != null) return@post
        val m = ctx.applicationContext.getSystemService(MediaSessionManager::class.java) ?: return@post
        val me = ComponentName(ctx, NotificationService::class.java)
        runCatching {
            m.addOnActiveSessionsChangedListener(sessions, me, main); manager = m
            follow(m.getActiveSessions(me))
        }
    }

    fun stop() = main.post {
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessions) }
        manager = null; follow(emptyList())
    }

    private fun follow(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list
        controllers.forEach { it.registerCallback(callback, main) }
        publish()
    }

    /** The playing session; else the one shown last while it is only paused; else any paused one with a title. */
    private fun publish() {
        val live = controllers.filter { it.metadata != null }
        val c = live.firstOrNull { it.playbackState.isPlaying() }
            ?: live.firstOrNull { it.sessionToken == current?.sessionToken && it.playbackState?.state == PlaybackState.STATE_PAUSED }
            ?: live.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
        current = c
        _track.value = c?.let(::read)
    }

    private fun PlaybackState?.isPlaying() = this != null && state in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING)

    private fun read(c: MediaController): Track? {
        val m = c.metadata ?: return null; val s = c.playbackState
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { k -> m.getText(k)?.toString()?.takeIf { it.isNotBlank() } }.orEmpty()
        val title = text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE)
        if (title.isEmpty()) return null
        val can = s?.actions ?: 0
        val art = runCatching { m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) }.getOrNull()
        return Track(c.packageName, title, text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM_ARTIST), art, s.isPlaying(),
            s?.position ?: 0, m.getLong(MediaMetadata.METADATA_KEY_DURATION), s?.playbackSpeed ?: 1f, s?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            can and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L, can and PlaybackState.ACTION_SKIP_TO_NEXT != 0L, can and PlaybackState.ACTION_SEEK_TO != 0L)
    }

    /** False when nothing is playing. */
    fun send(cmd: Command): Boolean {
        val c = current ?: return false; val t = track.value ?: return false
        val ctl = c.transportControls
        when (cmd) {
            Command.PlayPause -> if (t.playing) ctl.pause() else ctl.play()
            Command.Next -> ctl.skipToNext()
            Command.Previous -> ctl.skipToPrevious()
            Command.Back10 -> ctl.seekTo((t.positionNow() - 10_000).coerceAtLeast(0))
            Command.Forward10 -> ctl.seekTo(t.positionNow() + 10_000)
            Command.Stop -> ctl.stop()
        }
        return true
    }

    /** Opens the app that is playing at its own player screen. */
    fun open(ctx: Context): Boolean = runCatching { current?.sessionActivity?.send() != null }.getOrDefault(false)
}
