package com.example.m3etvlauncher.core

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.example.m3etvlauncher.data.UiMode

/** TV or phone/tablet. TVs report the television UI mode or the leanback feature. */
object DeviceKind {
    fun isTvDevice(ctx: Context): Boolean {
        val ui = ctx.getSystemService(UiModeManager::class.java)?.currentModeType
        return ui == Configuration.UI_MODE_TYPE_TELEVISION || ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    fun isPhoneUi(ctx: Context, mode: UiMode): Boolean = when (mode) {
        UiMode.Tv -> false
        UiMode.Phone -> true
        UiMode.Auto -> !isTvDevice(ctx)
    }
}
