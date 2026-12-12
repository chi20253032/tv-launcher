package com.example.m3etvlauncher.service

import android.app.Notification
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    override fun onListenerConnected() { instance = this; _connected.value = true; refresh() }
    override fun onListenerDisconnected() { instance = null; _connected.value = false; _items.value = emptyList() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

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
