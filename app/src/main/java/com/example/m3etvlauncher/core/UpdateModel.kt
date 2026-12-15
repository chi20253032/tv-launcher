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
        _release.value = r?.takeIf { UpdateCheck.isNewer(it.version, mine) }
        return r
    }

    /** From the settings button: opens a known newer release, else checks and says the result. */
    fun checkNow(open: (String) -> Unit) = scope.launch {
        _release.value?.let { open(it.url); return@launch }
        val r = check()
        say(if (r == null) "更新を確認できませんでした" else if (_release.value != null) "新しいバージョン ${r.version} があります" else "最新です（$mine）")
    }
}
