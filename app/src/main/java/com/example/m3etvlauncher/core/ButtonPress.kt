package com.example.m3etvlauncher.core

import android.view.KeyEvent
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.data.LearnedButton

/** Which key it is, also for buttons Android has no name for. */
fun buttonId(code: Int, scan: Int): String? = when { code != KeyEvent.KEYCODE_UNKNOWN -> "k$code"; scan != 0 -> "s$scan"; else -> null }

/** Keys the TV can't be used without; teaching them is refused so nobody locks themselves out. */
fun isProtected(id: String): Boolean = id in PROTECTED
private val PROTECTED = listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP,
    KeyEvent.KEYCODE_TV_POWER, KeyEvent.KEYCODE_STB_POWER).map { "k$it" }.toSet()

/**
 * Tells short, long and double presses of one button apart. [later] runs something after a delay and returns a way to cancel it.
 * A button without a binding for a kind of press waits for nothing, so it stays as quick as possible.
 */
class ButtonPress(private val later: (Long, () -> Unit) -> (() -> Unit), private val run: (KeyBinding) -> Unit) {
    private var cancelLong: (() -> Unit)? = null
    private var cancelShort: (() -> Unit)? = null
    private var longDone = false
    private var second = false

    private fun KeyBinding.set() = action != KeyAction.None
    /** An unbound short press still does what the button always did. */
    private fun short(b: LearnedButton, app: String?) = run(b.pressIn(app).let { if (it.set()) it else KeyBinding(KeyAction.Original) })

    fun down(b: LearnedButton) {
        longDone = false
        second = cancelShort != null; cancelShort?.invoke(); cancelShort = null
        cancelLong?.invoke(); cancelLong = null
        if (b.long.set()) cancelLong = later(LONG_MS) { cancelLong = null; longDone = true; run(b.long) }
    }

    fun up(b: LearnedButton, app: String?) {
        cancelLong?.invoke(); cancelLong = null
        when {
            longDone -> Unit
            second -> run(b.double)
            b.double.set() -> cancelShort = later(DOUBLE_MS) { cancelShort = null; short(b, app) }
            else -> short(b, app)
        }
        second = false
    }

    companion object { const val LONG_MS = 550L; const val DOUBLE_MS = 320L }
}
