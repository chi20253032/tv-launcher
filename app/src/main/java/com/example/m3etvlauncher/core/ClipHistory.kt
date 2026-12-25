package com.example.m3etvlauncher.core

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock

/** What was copied lately, for the keyboard. Only in memory, for an hour; anything marked secret is never taken. */
class ClipHistory(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private data class Item(val text: String, val at: Long)
    private val items = ArrayDeque<Item>()

    @Synchronized fun add(text: String, secret: Boolean) {
        val t = text.trim()
        if (secret || t.isEmpty() || t.length > 5_000) return
        items.removeAll { it.text == t }
        items.addFirst(Item(t, now()))
        while (items.size > MAX) items.removeLast()
    }
    @Synchronized fun list(): List<String> { items.removeAll { now() - it.at > KEEP_MS }; return items.map { it.text } }
    @Synchronized fun clear() = items.clear()

    private var readAt = -QUIET_MS
    private var lastStamp = 0L
    private var secretPending = false

    /**
     * The clipboard says it changed: true when it should be read. On Android 12 reading it makes it say so again,
     * so what comes right after our own reading is ignored; a real copy in that moment is taken when the list is opened.
     */
    @Synchronized fun changed(inSecretField: Boolean): Boolean {
        if (inSecretField) secretPending = true
        return now() - readAt >= QUIET_MS
    }

    /** True once for each copy, by the time Android gave it. */
    @Synchronized fun isNew(stamp: Long): Boolean = (stamp != lastStamp).also { lastStamp = stamp }

    /** Takes what is on the clipboard now. [inSecretField]: a password is being typed, so it may be one. */
    fun take(ctx: Context, inSecretField: Boolean) {
        synchronized(this) { readAt = now(); if (inSecretField) secretPending = true }
        runCatching {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            val d: ClipDescription = cm.primaryClipDescription ?: return
            if (!isNew(d.timestamp)) return
            val secret = synchronized(this) { secretPending.also { secretPending = false } } || d.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
            if (!secret && d.hasMimeType("text/*")) cm.primaryClip?.getItemAt(0)?.text?.let { add(it.toString(), false) }
        }
        synchronized(this) { readAt = now() }
    }

    companion object { const val MAX = 20; const val QUIET_MS = 1_500L; const val KEEP_MS = 3_600_000L }
}
