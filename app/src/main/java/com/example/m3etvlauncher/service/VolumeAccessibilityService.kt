package com.example.m3etvlauncher.service

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import android.accessibilityservice.AccessibilityService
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
 * Intercepts volume keys, changes the volume WITHOUT the system UI (flags = 0)
 * and shows our own M3E overlay instead.
 */
class VolumeAccessibilityService : AccessibilityService() {
    private val owners = ComposeOwners()
    private var view: ComposeView? = null
    private var notes: ComposeView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var visible by mutableStateOf(false)
    private var level by mutableIntStateOf(0)
    private var max by mutableIntStateOf(15)
    private var muted by mutableStateOf(false)
    private val hide = Runnable { visible = false }

    override fun onServiceConnected() {
        owners.create(); owners.resume()
        val wm = getSystemService(WindowManager::class.java)
        val cv = ComposeView(this).apply {
            owners.attach(this)
            setContent {
                LauncherTheme(ThemeSeed.Dynamic) {
                    AnimatedVisibility(visible, enter = fadeIn() + slideInHorizontally { it }, exit = fadeOut() + slideOutHorizontally { it }) {
                        if (phone) PhoneVolume(level, max, muted) { v -> applyLevel(v) } else VolumePill(level, max, muted)
                    }
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // On a phone the slider can be dragged, so it takes touches; on a TV nothing is touched.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or (if (phone) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Phones: up by the volume keys on the right edge, like the system panel. TVs: centred on the right.
            gravity = if (phone) Gravity.END or Gravity.TOP else Gravity.END or Gravity.CENTER_VERTICAL
            if (phone) y = (resources.displayMetrics.heightPixels * 0.18f).toInt()
        }
        runCatching { wm.addView(cv, lp) }
        view = cv
        // Messages from the phone, over whatever app is open.
        val nv = ComposeView(this).apply {
            owners.attach(this)
            setContent { LauncherTheme(ThemeSeed.Dynamic) { com.example.m3etvlauncher.ui.components.NoteBubble() } }
        }
        val nlp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.END or Gravity.TOP }
        if (runCatching { wm.addView(nv, nlp) }.isSuccess) { notes = nv; com.example.m3etvlauncher.core.remote.OnScreen.overlay = true }
    }

    private val phone by lazy { !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) }
    private var stream = AudioManager.STREAM_MUSIC

    /** On a phone with nothing playing the keys change the ringer, as the system does; otherwise media. */
    private fun stream(): Int {
        val am = getSystemService(AudioManager::class.java)
        return if (phone && !am.isMusicActive && am.mode == AudioManager.MODE_NORMAL) AudioManager.STREAM_RING else AudioManager.STREAM_MUSIC
    }

    private fun read(am: AudioManager) {
        level = am.getStreamVolume(stream); max = am.getStreamMaxVolume(stream); muted = am.isStreamMute(stream)
    }

    private fun applyLevel(v: Int) {
        val am = getSystemService(AudioManager::class.java)
        runCatching { am.setStreamVolume(stream, v.coerceIn(0, max), 0) }
        read(am)
        handler.removeCallbacks(hide); handler.postDelayed(hide, 2000)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val dir = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> AudioManager.ADJUST_RAISE
            KeyEvent.KEYCODE_VOLUME_DOWN -> AudioManager.ADJUST_LOWER
            KeyEvent.KEYCODE_VOLUME_MUTE -> AudioManager.ADJUST_TOGGLE_MUTE
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val am = getSystemService(AudioManager::class.java)
            stream = stream()
            am.adjustStreamVolume(stream, dir, 0)
            read(am)
            visible = true
            handler.removeCallbacks(hide); handler.postDelayed(hide, 2000)
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        com.example.m3etvlauncher.core.remote.OnScreen.overlay = false
        listOfNotNull(view, notes).forEach { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        owners.destroy()
        super.onDestroy()
    }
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

/** Phone volume: a tall narrow slider by the volume keys; drag or tap it to set the level. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@androidx.compose.runtime.Composable
internal fun PhoneVolume(level: Int, max: Int, muted: Boolean, onSet: (Int) -> Unit) {
    val frac = if (muted || max == 0) 0f else level / max.toFloat()
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp, shadowElevation = 4.dp, modifier = Modifier.padding(end = 12.dp).testTag("volume")) {
        Column(Modifier.padding(8.dp).width(48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.width(44.dp).height(180.dp)
                .roundClip()) {
                val h = constraints.maxHeight.toFloat()
                fun at(y: Float) = onSet(kotlin.math.round((1f - (y / h).coerceIn(0f, 1f)) * max).toInt())
                androidx.compose.foundation.layout.Box(Modifier.matchParentSize().testTag("volume_slider").background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .pointerInput(max) { detectTapGestures { at(it.y) } }
                    .pointerInput(max) { detectVerticalDragGestures { ch, _ -> ch.consume(); at(ch.position.y) } })
                androidx.compose.foundation.layout.Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(frac)
                    .background(MaterialTheme.colorScheme.primary))
            }
            Icon(if (muted || level == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.padding(bottom = 4.dp))
        }
    }
}

private fun Modifier.roundClip() = this.then(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)))
