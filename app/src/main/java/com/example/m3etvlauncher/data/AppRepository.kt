package com.example.m3etvlauncher.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

data class AppEntry(
    val packageName: String,
    val label: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap,
    val isTvApp: Boolean,
    /** Monochrome layer of the adaptive icon (Android 13+), for themed icons. */
    val mono: ImageBitmap? = null,
    /** Foreground layer of the adaptive icon (the logo without its background), for color extraction. */
    val fg: ImageBitmap? = null,
)

class AppRepository(private val context: Context) {
    private val pm = context.packageManager

    suspend fun loadApps(iconPack: String = "", themed: Boolean = true): List<AppEntry> = withContext(Dispatchers.IO) { kotlinx.coroutines.coroutineScope {
        val builtin = iconPack.takeIf { it.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX) }
        val pack = iconPack.takeIf { it.isNotBlank() && builtin == null }?.let { com.example.m3etvlauncher.core.IconPacks.load(context, it) }
        val leanback = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0
        )
        val normal = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val tvPkgs = leanback.map { it.activityInfo.packageName }.toSet()
        // Apps load in parallel (icons are the slow part), and each icon is loaded once.
        (leanback + normal)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri -> async {
                val ai = ri.activityInfo
                val raw = ri.loadIcon(pm)
                val adaptive = raw as? android.graphics.drawable.AdaptiveIconDrawable
                val banner: Drawable? = ai.loadBanner(pm) ?: ai.applicationInfo.loadBanner(pm)
                AppEntry(
                    packageName = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    // With an icon pack the pack's icons are shown, also where the TV home would show the banner.
                    banner = if (iconPack.isBlank()) banner?.toImage(320, 180) else null,
                    icon = run {
                        val packed = pack?.icon(android.content.ComponentName(ai.packageName, ai.name))
                        when {
                            packed != null -> packed.toImage(192, 192)
                            builtin != null -> com.example.m3etvlauncher.core.IconShapes.render(builtin, raw)?.asImageBitmap() ?: raw.toImage(192, 192)
                            pack != null -> pack.fallback(raw)?.asImageBitmap() ?: raw.toImage(192, 192)
                            else -> raw.toImage(192, 192)
                        }
                    },
                    isTvApp = ai.packageName in tvPkgs,
                    fg = runCatching { adaptive?.foreground?.toImage(64, 64) }.getOrNull(),
                    mono = if (themed && iconPack.isBlank() && android.os.Build.VERSION.SDK_INT >= 33)
                        runCatching { adaptive?.monochrome?.toImage(192, 192) }.getOrNull() else null,
                )
            } }
            .awaitAll()
            .sortedBy { it.label.lowercase() }
    } }

    fun launchIntent(pkg: String): Intent? =
        pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)

    /** Emits whenever a package is added/removed/changed. */
    fun packageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { trySend(Unit) }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun Drawable.toImage(w: Int, h: Int): ImageBitmap {
        val iw = intrinsicWidth.takeIf { it > 0 } ?: w
        val ih = intrinsicHeight.takeIf { it > 0 } ?: h
        val scale = minOf(w.toFloat() / iw, h.toFloat() / ih, 1f).let { if (it <= 0f) 1f else it }
        return toBitmap((iw * scale).toInt().coerceAtLeast(1), (ih * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
}

