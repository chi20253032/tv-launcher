package com.example.m3etvlauncher.service

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import com.example.m3etvlauncher.core.Actions
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.ButtonPress
import com.example.m3etvlauncher.core.SidePanel
import com.example.m3etvlauncher.core.buttonId
import com.example.m3etvlauncher.core.isProtected
import com.example.m3etvlauncher.core.remote.OnScreen
import com.example.m3etvlauncher.core.remote.Pointer
import com.example.m3etvlauncher.core.remote.TvNow
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.ui.components.PointerDot
import com.example.m3etvlauncher.ui.components.SidePanelContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import android.graphics.PixelFormat
import android.media.AudioManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme
import android.os.Handler
import android.os.Looper

/**
 * Everything the launcher does over other apps: its own volume display (changing the volume WITHOUT the system UI),
 * buttons the user taught it, the side panel, messages, and the pointer a phone moves.
 */
class VolumeAccessibilityService : AccessibilityService() {
    private val owners = ComposeOwners()
    private val views = mutableListOf<View>()
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var visible by mutableStateOf(false)
    private var level by mutableIntStateOf(0)
    private var max by mutableIntStateOf(15)
    private var muted by mutableStateOf(false)
    private val hide = Runnable { visible = false }
    @Volatile private var prefs: Prefs? = null
    private var panel: View? = null
    private var cursor: View? = null
    private val wm get() = getSystemService(WindowManager::class.java)

    private fun compose(content: @androidx.compose.runtime.Composable () -> Unit) = ComposeView(this).apply { owners.attach(this); setContent { LauncherTheme(ThemeSeed.Dynamic, content = content) } }
    private fun window(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT)

    override fun onServiceConnected() {
        owners.create(); owners.resume()
        val wrap = WindowManager.LayoutParams.WRAP_CONTENT
        val still = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val volume = compose {
            AnimatedVisibility(visible, enter = fadeIn() + slideInHorizontally { it }, exit = fadeOut() + slideOutHorizontally { it }) { VolumePill(level, max, muted) }
        }
        if (runCatching { wm.addView(volume, window(wrap, wrap, still).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }) }.isSuccess) views += volume
        // Messages from the phone, over whatever app is open.
        val notes = compose { com.example.m3etvlauncher.ui.components.NoteBubble() }
        if (runCatching { wm.addView(notes, window(wrap, wrap, still).apply { gravity = Gravity.END or Gravity.TOP }) }.isSuccess) { views += notes; OnScreen.overlay = true }
        val big = compose { com.example.m3etvlauncher.ui.components.BigMessage(false) }
        if (runCatching { wm.addView(big, window(wrap, wrap, still).apply { gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP }) }.isSuccess) views += big
        SidePanel.available = true
        scope.launch { App.instance.prefs.prefs.collect { prefs = it } }
        scope.launch { SidePanel.open.collect { if (it) showPanel() else hidePanel() } }
        scope.launch { Pointer.spot.collect { if (it != null) showCursor() else hideCursor() } }
    }

    // ---- side panel ----
    private fun showPanel() {
        if (panel != null) return
        val inner = compose { SidePanelContent { SidePanel.open.value = false } }
        // Back arrives at the window, not at a screen of ours.
        val v = object : FrameLayout(this) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) SidePanel.open.value = false; return true }
                return super.dispatchKeyEvent(e)
            }
            override fun onTouchEvent(e: android.view.MotionEvent): Boolean { if (e.action == android.view.MotionEvent.ACTION_OUTSIDE) SidePanel.open.value = false; return super.onTouchEvent(e) }
        }.apply { owners.attach(this); addView(inner) }
        val lp = window((380 * resources.displayMetrics.density).toInt(), WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED).apply { gravity = Gravity.END }
        if (runCatching { wm.addView(v, lp) }.isSuccess) panel = v else SidePanel.open.value = false
    }
    private fun hidePanel() { panel?.let { runCatching { wm.removeView(it) } }; panel = null }

    // ---- pointer ----
    private fun showCursor() {
        if (cursor != null) return
        val v = compose { PointerDot() }
        val lp = window(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (runCatching { wm.addView(v, lp) }.isSuccess) cursor = v
    }
    private fun hideCursor() { cursor?.let { runCatching { wm.removeView(it) } }; cursor = null }

    // ---- keys ----
    private val held = HashSet<String>()
    private val presses = HashMap<String, ButtonPress>()
    private fun press(id: String, code: Int) = presses.getOrPut(id) {
        ButtonPress(later = { ms, f -> val r = Runnable(f); handler.postDelayed(r, ms); { handler.removeCallbacks(r) } }) { b ->
            scope.launch {
                val bad = Actions.run(this@VolumeAccessibilityService, b, code) ?: return@launch
                if (b.action != KeyAction.Original) OnScreen.show(this@VolumeAccessibilityService, OnScreen.Note("リモコンのボタン", "", bad))
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN; val first = down && event.repeatCount == 0
        if (event.keyCode != 0 && event.keyCode == Actions.passThrough) { if (!down) Actions.passThrough = 0; return false }
        val id = buttonId(event.keyCode, event.scanCode)
        // Teaching a button: the next press is only looked at.
        if (Teach.waiting.value && id != null && !isProtected(id)) { if (!down) Teach.taught(id, event.keyCode); return true }
        if (first && Actions.recording.value != null) Actions.record(event.keyCode)
        val b = id?.let { i -> prefs?.buttons?.firstOrNull { it.key == i } }
        if (b != null && Actions.recording.value == null && !isProtected(b.key)) {
            if (first) { held += b.key; press(b.key, event.keyCode).down(b) }
            else if (!down) { if (held.remove(b.key)) press(b.key, event.keyCode).up(b, TvNow.now.value.app) else return false }
            return true
        }
        return volumeKey(event)
    }

    private fun volumeKey(event: KeyEvent): Boolean {
        // The service may be on for its other jobs only.
        if (prefs?.volumeOverlay != true) return false
        val dir = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> AudioManager.ADJUST_RAISE
            KeyEvent.KEYCODE_VOLUME_DOWN -> AudioManager.ADJUST_LOWER
            KeyEvent.KEYCODE_VOLUME_MUTE -> AudioManager.ADJUST_TOGGLE_MUTE
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val am = getSystemService(AudioManager::class.java); val s = AudioManager.STREAM_MUSIC
            am.adjustStreamVolume(s, dir, 0)
            level = am.getStreamVolume(s); max = am.getStreamMaxVolume(s); muted = am.isStreamMute(s)
            visible = true
            handler.removeCallbacks(hide); handler.postDelayed(hide, 2000)
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        // Keyboards, dialogs of the system and our own overlays are not "the app on screen".
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || pkg == "com.android.systemui" || pkg == "android" || event.className?.startsWith("android.inputmethodservice") == true) return
        if (pkg == packageName && !com.example.m3etvlauncher.core.FullCompile.visible.value) return
        TvNow.app(pkg)
    }
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        OnScreen.overlay = false; SidePanel.available = false; SidePanel.open.value = false; Pointer.spot.value = null
        scope.cancel(); hidePanel(); hideCursor()
        views.forEach { runCatching { wm.removeView(it) } }
        owners.destroy()
        super.onDestroy()
    }
}

/** Waits for the button the user wants to teach. */
object Teach {
    val waiting = MutableStateFlow(false)
    val got = MutableStateFlow<Pair<String, Int>?>(null)
    fun start() { got.value = null; waiting.value = true }
    fun taught(id: String, code: Int) { waiting.value = false; got.value = id to code }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@androidx.compose.runtime.Composable
private fun VolumePill(level: Int, max: Int, muted: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        modifier = Modifier.padding(32.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 24.dp).width(64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (muted || level == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, null)
            Text("${if (muted) 0 else level}", style = MaterialTheme.typography.titleLarge)
            LinearWavyProgressIndicator(
                progress = { if (muted || max == 0) 0f else level / max.toFloat() },
                modifier = Modifier.width(56.dp).height(10.dp),
            )
        }
    }
}
