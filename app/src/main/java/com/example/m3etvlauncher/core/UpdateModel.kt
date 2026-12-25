package com.example.m3etvlauncher.core

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Knows whether a newer release is out on GitHub. */
class UpdateModel(private val app: Application, private val scope: CoroutineScope, private val say: (String) -> Unit) {
    private val _release = MutableStateFlow<UpdateCheck.Release?>(null)
    val release = _release.asStateFlow()

    private val mine get() = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"

    /** Quiet check: only remembers a newer release. */
    suspend fun check(): UpdateCheck.Release? {
        val r = UpdateCheck.latest()
        val newer = r?.takeIf { UpdateCheck.isNewer(it.version, mine) }
        if (newer != null && _release.value?.version != newer.version) notify(newer)
        _release.value = newer
        return r
    }

    /** Tells about a new version once, with a tap that opens its download page. */
    private fun notify(r: UpdateCheck.Release) = runCatching {
        val nm = app.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("updates", "更新", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val pi = android.app.PendingIntent.getActivity(app, 0,
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(r.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE)
        nm.notify(4100, android.app.Notification.Builder(app, "updates")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(tr("新しいバージョン ${r.version}"))
            .setContentText(tr("タップしてダウンロードページを開く"))
            .setContentIntent(pi).setAutoCancel(true).build())
    }

    /** From the settings button: opens a known newer release, else checks and says the result. */
    fun checkNow(open: (String) -> Unit) = scope.launch {
        _release.value?.let { open(it.url); return@launch }
        val r = check()
        say(if (r == null) "更新を確認できませんでした" else if (_release.value != null) "新しいバージョン ${r.version} があります" else "最新です（$mine）")
    }
}
