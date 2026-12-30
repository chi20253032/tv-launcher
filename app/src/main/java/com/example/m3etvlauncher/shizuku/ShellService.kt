package com.example.m3etvlauncher.shizuku

import android.os.IBinder
import android.os.LocaleList
import androidx.annotation.Keep
import com.example.m3etvlauncher.IShellService
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku-spawned process (uid shell or root), so it holds shell permissions
 * such as CHANGE_CONFIGURATION and SET_TIME_ZONE. Hidden APIs are reached via reflection.
 */
@Keep
class ShellService : IShellService.Stub() {

    private companion object { const val TIMEOUT_SEC = 60L }

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        val process = ProcessBuilder("sh", "-c", command).start()
        var err = ""
        var out = ""
        val errThread = thread { err = process.errorStream.bufferedReader().readText() }
        val outThread = thread { out = process.inputStream.bufferedReader().readText() }
        if (!process.waitFor(TIMEOUT_SEC, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return "124\u0000\u0000timed out after ${TIMEOUT_SEC}s"
        }
        outThread.join(2000); errThread.join(2000)
        return "${process.exitValue()}\u0000${out.trimEnd()}\u0000${err.trimEnd()}"
    }

    override fun setLocales(tags: String): String = runCatching {
        val list = LocaleList.forLanguageTags(tags)
        val picker = Class.forName("com.android.internal.app.LocalePicker")
        picker.getMethod("updateLocales", LocaleList::class.java).invoke(null, list)
        ""
    }.getOrElse { it.cause?.message ?: it.message ?: it.toString() }

    override fun startDream(): String = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "dreams") as IBinder
        val stub = Class.forName("android.service.dreams.IDreamManager\$Stub")
        val dm = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        dm.javaClass.getMethod("dream").invoke(dm)
        ""
    }.getOrElse { it.cause?.message ?: it.message ?: it.toString() }

    private val inject: (android.view.InputEvent) -> Boolean by lazy {
        val cls = runCatching { Class.forName("android.hardware.input.InputManagerGlobal") }.getOrElse { Class.forName("android.hardware.input.InputManager") }
        val im = cls.getMethod("getInstance").invoke(null)!!
        val m = cls.getMethod("injectInputEvent", android.view.InputEvent::class.java, Int::class.javaPrimitiveType);
        { e -> m.invoke(im, e, 0) == true }
    }

    override fun injectKey(code: Int): Boolean = runCatching {
        val t = android.os.SystemClock.uptimeMillis()
        fun ev(action: Int) = android.view.KeyEvent(t, android.os.SystemClock.uptimeMillis(), action, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, android.view.InputDevice.SOURCE_KEYBOARD)
        inject(ev(android.view.KeyEvent.ACTION_DOWN)) && inject(ev(android.view.KeyEvent.ACTION_UP))
    }.getOrDefault(false)

    override fun injectText(text: String): Boolean = runCatching {
        val events = android.view.KeyCharacterMap.load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray()) ?: return false
        events.all { inject(android.view.KeyEvent.changeTimeRepeat(it, android.os.SystemClock.uptimeMillis(), 0)) }
    }.getOrDefault(false)

    private var touchDown = 0L
    override fun injectTouch(action: Int, x: Float, y: Float): Boolean = runCatching {
        if (action !in 0..2) return false
        val now = android.os.SystemClock.uptimeMillis()
        if (action == 0) touchDown = now
        val e = android.view.MotionEvent.obtain(touchDown, now, action, x, y, if (action == 1) 0f else 1f, 1f, 0, 1f, 1f, 0, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        inject(e).also { e.recycle() }
    }.getOrDefault(false)

    private val padDown = HashMap<Int, Long>()
    override fun injectPad(code: Int, down: Boolean): Boolean = runCatching {
        val now = android.os.SystemClock.uptimeMillis()
        val since = if (down) now.also { padDown[code] = it } else padDown.remove(code) ?: now
        inject(android.view.KeyEvent(since, now, if (down) 0 else 1, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, android.view.InputDevice.SOURCE_GAMEPAD))
    }.getOrDefault(false)

    override fun capture(width: Int, quality: Int): ByteArray? = runCatching {
        val p = ProcessBuilder("screencap").redirectErrorStream(false).start()
        // Raw pixels: far quicker than having screencap make a PNG first.
        val all = p.inputStream.use { it.readBytes() }; p.waitFor()
        val head = java.nio.ByteBuffer.wrap(all).order(java.nio.ByteOrder.nativeOrder())
        val w = head.getInt(0); val h = head.getInt(4); val format = head.getInt(8)
        if (format != 1 || w !in 1..8192 || h !in 1..8192) return null
        // Newer versions put the colour space after the format.
        val at = all.size - w * h * 4
        if (at !in 12..64) return null
        val full = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(all, at, w * h * 4).slice())
        val b = if (w <= width) full else android.graphics.Bitmap.createScaledBitmap(full, width, h * width / w, true)
        // A binder reply holds less than 1 MB.
        var q = quality; var out: ByteArray
        do { out = java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, it) }.toByteArray(); q -= 15 } while (out.size > 700_000 && q > 20)
        out.takeIf { it.size <= 700_000 }
    }.getOrNull()

    override fun setTimeZone(id: String): String = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "alarm") as IBinder
        val stub = Class.forName("android.app.IAlarmManager\$Stub")
        val am = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        am.javaClass.getMethod("setTimeZone", String::class.java).invoke(am, id)
        ""
    }.getOrElse { it.cause?.message ?: it.message ?: it.toString() }
}
