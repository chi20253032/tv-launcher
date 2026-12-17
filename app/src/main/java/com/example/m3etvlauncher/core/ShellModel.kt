package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Runs shell-backed actions one line of result at a time: a busy flag while running, the result in [log]. */
class ShellModel(private val scope: CoroutineScope, private val after: () -> Unit) {
    val logState = MutableStateFlow<String?>(null)
    val log = logState.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    fun run(block: suspend () -> String) = scope.launch {
        _busy.value = true
        logState.value = runCatching { block() }.getOrElse { "エラー: ${it.message}" }
        after()
        _busy.value = false
    }

    fun shell(cmd: String, label: String = cmd) = run {
        val r = ShizukuManager.exec(cmd)
        "$label: ${if (r.ok) "OK" else "失敗 ${r.err.ifBlank { r.out }}"}"
    }

    fun clear() { logState.value = null }
}
