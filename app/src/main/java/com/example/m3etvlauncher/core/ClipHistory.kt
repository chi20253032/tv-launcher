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

    /** Takes what is on the clipboard now. [inSecretField]: a password is being typed, so it may be one. */
    fun take(ctx: Context, inSecretField: Boolean) = runCatching {
        val c = ctx.getSystemService(ClipboardManager::class.java).primaryClip ?: return@runCatching
        val d: ClipDescription = c.description
        val secret = inSecretField || d.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
        if (d.hasMimeType("text/*")) c.getItemAt(0)?.text?.let { add(it.toString(), secret) }
    }

    companion object { const val MAX = 20; const val KEEP_MS = 3_600_000L }
}
