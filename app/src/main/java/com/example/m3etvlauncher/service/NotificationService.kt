package com.example.m3etvlauncher.service

import android.app.Notification
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TvNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val time: Long,
    val clearable: Boolean,
    val contentIntent: PendingIntent?,
    val icon: Icon?,
)

class NotificationService : NotificationListenerService() {
    override fun onListenerConnected() { instance = this; _connected.value = true; refresh(); com.example.m3etvlauncher.core.NowPlaying.start(this) }
    override fun onListenerDisconnected() { instance = null; _connected.value = false; _items.value = emptyList(); com.example.m3etvlauncher.core.NowPlaying.stop() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { refresh(); sbn?.let(::forward) }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private val sent = LinkedHashMap<String, String>()

    /** Sends a new notification of an app the user picked to the TV they picked. */
    private fun forward(sbn: StatusBarNotification) {
        val d = com.example.m3etvlauncher.core.remote.RemoteStore.get(this)
        if (sbn.packageName !in d.noteApps) return
        val tv = d.tvs.firstOrNull { it.id == d.noteTv } ?: d.tvs.singleOrNull() ?: return
        val n = sbn.notification
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || n.visibility == Notification.VISIBILITY_SECRET) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        // Apps update a notification many times: only new words are sent.
        val words = "$title\n$text"
        if (sent.put(sbn.key, words) == words) return
        while (sent.size > 100) sent.remove(sent.keys.first())
        val app = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault("")
        com.example.m3etvlauncher.core.App.instance.scope.launch {
            com.example.m3etvlauncher.core.remote.RemoteOnce.note(applicationContext, tv, com.example.m3etvlauncher.core.remote.RemoteNote(app, title, text))
        }
    }

    private fun refresh() {
        _items.value = runCatching { activeNotifications.orEmpty() }.getOrDefault(emptyArray())
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .map { sbn ->
                val e = sbn.notification.extras
                TvNotification(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                    text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                    time = sbn.postTime,
                    clearable = sbn.isClearable,
                    contentIntent = sbn.notification.contentIntent,
                    icon = sbn.notification.smallIcon,
                )
            }
            .filter { it.title.isNotBlank() || it.text.isNotBlank() }
            .sortedByDescending { it.time }
    }

    companion object {
        private var instance: NotificationService? = null
        private val _items = MutableStateFlow<List<TvNotification>>(emptyList())
        val items: StateFlow<List<TvNotification>> = _items.asStateFlow()
        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()
        fun dismiss(key: String) { instance?.cancelNotification(key) }
        fun dismissAll() { instance?.cancelAllNotifications() }
    }
}
