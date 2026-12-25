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

    private var lastStamp = 0L
    private var since = 0L
    private var reports = 0

    /**
     * The clipboard says it changed. False when it says so far more often than anyone copies: the keyboard then stops
     * listening and looks only when the list is opened. (Android 12's emulator can report an empty copy without end.)
     */
    @Synchronized fun reported(): Boolean {
        val t = now()
        if (t - since > 1_000) { since = t; reports = 0 }
        return ++reports <= MAX_A_SECOND
    }

    /** True once for each copy, by the time Android gave it. */
    @Synchronized fun isNew(stamp: Long): Boolean = (stamp != lastStamp).also { lastStamp = stamp }

    /** Takes what is on the clipboard now. [inSecretField]: a password is being typed, so it may be one. */
    fun take(ctx: Context, inSecretField: Boolean) {
        runCatching {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            val d: ClipDescription = cm.primaryClipDescription ?: return
            if (!isNew(d.timestamp)) return
            val secret = inSecretField || d.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
            if (!secret && d.hasMimeType("text/*")) cm.primaryClip?.getItemAt(0)?.text?.let { add(it.toString(), false) }
        }
    }

    companion object { const val MAX = 20; const val MAX_A_SECOND = 20; const val KEEP_MS = 3_600_000L }
}
