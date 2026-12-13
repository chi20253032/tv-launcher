package com.example.m3etvlauncher.core

import android.annotation.SuppressLint
import android.content.Context

/** Phone gestures that need system help. */
object PhoneActions {
    /** Pull down the notification shade (EXPAND_STATUS_BAR is a normal permission). */
    @SuppressLint("WrongConstant")
    fun expandNotifications(ctx: Context) {
        runCatching {
            val sb = ctx.getSystemService("statusbar")
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        }
    }
}
