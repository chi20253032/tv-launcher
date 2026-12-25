package com.example.m3etvlauncher.service

import android.content.ContentUris
import android.provider.MediaStore
import android.service.dreams.DreamService
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Our own screensaver: big clock + photo slideshow (local photos and/or URLs). */
class LauncherDream : DreamService() {
    private val owners = ComposeOwners()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        owners.create(); owners.resume()
        val cv = ComposeView(this)
        owners.attach(cv)
        window.decorView.let(owners::attach)
        cv.setContent { LauncherTheme(ThemeSeed.Dynamic) { com.example.m3etvlauncher.ui.screensaver.ScreensaverContent() } }
        setContentView(cv)
    }

    override fun onDetachedFromWindow() {
        owners.destroy()
        super.onDetachedFromWindow()
    }
}
