package com.example.m3etvlauncher.service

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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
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
                        VolumePill(level, max, muted)
                    }
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        runCatching { wm.addView(cv, lp) }
        view = cv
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
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
            level = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            muted = am.isStreamMute(AudioManager.STREAM_MUSIC)
            visible = true
            handler.removeCallbacks(hide); handler.postDelayed(hide, 2000)
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        view?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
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
