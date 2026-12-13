package com.example.m3etvlauncher.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Puts the TV to sleep when the timer fires (KEYCODE_SLEEP via Shizuku). */
class SleepTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        App.instance.scope.launch {
            try { sleepGently(context, intent.getBooleanExtra(EXTRA_WAIT_MEDIA, false)) } finally { pending.finish() }
        }
    }

    companion object {
        const val EXTRA_WAIT_MEDIA = "wait_media"
        /** Option for [set]: sleep when the playing video or music ends (checked from now on). */
        const val WHEN_MEDIA_ENDS = -1

        /** Optionally waits for playback to end (up to 4 h), lowers the volume over 30 s, sleeps, then restores the volume. */
        suspend fun sleepGently(ctx: Context, waitMedia: Boolean) {
            val am = ctx.getSystemService(android.media.AudioManager::class.java)
            if (waitMedia) {
                var quiet = 0
                val until = SystemClock.elapsedRealtime() + 4 * 3_600_000L
                while (SystemClock.elapsedRealtime() < until && quiet < 3) {   // 3 checks in a row without playback
                    quiet = if (am.isMusicActive) 0 else quiet + 1
                    kotlinx.coroutines.delay(20_000)
                }
            }
            val stream = android.media.AudioManager.STREAM_MUSIC
            val start = am.getStreamVolume(stream)
            for (i in 1..10) {
                runCatching { am.setStreamVolume(stream, (start * (10 - i) / 10), 0) }
                kotlinx.coroutines.delay(3_000)
            }
            ShizukuManager.tryExec("input keyevent 223")
            kotlinx.coroutines.delay(2_000)
            runCatching { am.setStreamVolume(stream, start, 0) }
            endsAt.value = 0L
        }

        /** elapsedRealtime when the timer fires; 0 = off. */
        val endsAt = MutableStateFlow(0L)

        private fun pi(ctx: Context, waitMedia: Boolean = false) = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, SleepTimerReceiver::class.java).putExtra(EXTRA_WAIT_MEDIA, waitMedia), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun set(ctx: Context, minutes: Int) {
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (minutes == 0) { am.cancel(pi(ctx)); endsAt.value = 0; return }
            val wait = minutes == WHEN_MEDIA_ENDS
            val at = SystemClock.elapsedRealtime() + (if (wait) 60_000L else minutes * 60_000L)
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi(ctx, wait))
            endsAt.value = at
        }
    }
}
