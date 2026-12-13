package com.example.m3etvlauncher.core

import android.view.KeyEvent

/** Remote buttons that can be bound to actions (see data.KeyBinding). */
object Keys {
    fun name(code: Int): String? = when (code) {
        KeyEvent.KEYCODE_PROG_RED -> "RED"
        KeyEvent.KEYCODE_PROG_GREEN -> "GREEN"
        KeyEvent.KEYCODE_PROG_YELLOW -> "YELLOW"
        KeyEvent.KEYCODE_PROG_BLUE -> "BLUE"
        in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> "${code - KeyEvent.KEYCODE_0}"
        in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 -> "${code - KeyEvent.KEYCODE_NUMPAD_0}"
        else -> null
    }
}
