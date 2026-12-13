package com.example.m3etvlauncher.core

import android.content.Context
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow

/** Watches HDMI inputs and offers to switch when a device is plugged in or turned on. */
object HdmiWatcher {
    data class Connected(val id: String, val label: String)
    val prompt = MutableStateFlow<Connected?>(null)
    private var cb: TvInputManager.TvInputCallback? = null

    fun start(ctx: Context) {
        if (cb != null) return
        val tim = ctx.getSystemService(TvInputManager::class.java) ?: return
        val c = object : TvInputManager.TvInputCallback() {
            override fun onInputStateChanged(inputId: String, state: Int) {
                if (state != TvInputManager.INPUT_STATE_CONNECTED) return
                val info = runCatching { tim.getTvInputInfo(inputId) }.getOrNull() ?: return
                if (info.type != TvInputInfo.TYPE_HDMI || info.isHidden(ctx)) return
                val label = info.loadCustomLabel(ctx)?.toString() ?: info.loadLabel(ctx).toString()
                prompt.value = Connected(inputId, label)
            }
        }
        runCatching { tim.registerCallback(c, Handler(Looper.getMainLooper())); cb = c }
    }

    fun stop(ctx: Context) {
        val c = cb ?: return
        runCatching { ctx.getSystemService(TvInputManager::class.java)?.unregisterCallback(c) }
        cb = null
    }
}
