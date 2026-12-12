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
        endsAt.value = 0L
        App.instance.scope.launch {
            try { ShizukuManager.tryExec("input keyevent 223") } finally { pending.finish() }
        }
    }

    companion object {
        /** elapsedRealtime when the timer fires; 0 = off. */
        val endsAt = MutableStateFlow(0L)

        private fun pi(ctx: Context) = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, SleepTimerReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun set(ctx: Context, minutes: Int) {
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (minutes <= 0) { am.cancel(pi(ctx)); endsAt.value = 0; return }
            val at = SystemClock.elapsedRealtime() + minutes * 60_000L
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi(ctx))
            endsAt.value = at
        }
    }
}
