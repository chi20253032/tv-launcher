package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.data.HistoryEntry
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.shizuku.ShizukuManager

/** Reads/writes android.provider.Settings through Shizuku and records undo history. */
class SystemSettings(private val prefs: PrefsRepository) {

    suspend fun get(ns: String, key: String): String? =
        ShizukuManager.tryExec("settings get $ns $key")?.out?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    suspend fun put(ns: String, key: String, value: String, label: String): Boolean {
        val old = get(ns, key)
        val r = ShizukuManager.tryExec("settings put $ns $key ${q(value)}") ?: return false
        if (r.ok && old != value) prefs.addHistory(HistoryEntry(label, ns, key, old, value))
        return r.ok
    }

    suspend fun revert(e: HistoryEntry): Boolean {
        val cmd = if (e.oldValue == null) "settings delete ${e.namespace} ${e.key}"
        else "settings put ${e.namespace} ${e.key} ${q(e.oldValue)}"
        val ok = ShizukuManager.tryExec(cmd)?.ok == true
        if (ok) prefs.update { p -> p.copy(history = p.history - e) }
        return ok
    }

    companion object {
        /** Single-quote for sh. */
        fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
    }
}
